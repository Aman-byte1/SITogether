package com.sitogether.dao;

import com.sitogether.enums.EventPriority;
import com.sitogether.enums.EventScope;
import com.sitogether.enums.EventStatus;
import com.sitogether.enums.ParticipationType;
import com.sitogether.enums.StaffRole;
import com.sitogether.model.ClubGathering;
import com.sitogether.model.Event;
import com.sitogether.model.GuestSpeaker;
import com.sitogether.model.Room;
import com.sitogether.model.Seminar;
import com.sitogether.model.Workshop;
import com.sitogether.util.EventIdComparator;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Loads and saves events in the {@code events} table.
 *
 * <p>One table stores all three event types; the {@code event_type}
 * column remembers which subclass to rebuild. The guest speaker is
 * stored in four columns of the event row itself, because every
 * speaker belongs to exactly one event. The main room is stored as the
 * {@code room_name} column; additional rooms of multi-room events are
 * stored in the {@code event_rooms} table, and the scheduling priority
 * in the {@code priority} column (added by the migration, defaulting
 * to {@code NORMAL}).
 */
public class EventDAO {
    private final DatabaseConnection database;

    /**
     * Creates an event DAO for the given database connection holder.
     *
     * @param db the shared SQLite connection of the application
     */
    public EventDAO(DatabaseConnection db) {
        this.database = db;
    }

    /**
     * Loads all events using the shared connection.
     *
     * <p>The rooms list must be the SAME list the whole application
     * uses, so each event gets the shared {@link Room} object of its
     * room name. That keeps the room conflict checks working after a
     * restart. Events whose room has vanished from the table are
     * skipped, and the result is sorted in natural ID order.
     *
     * @param rooms the shared room list of the application
     * @return all events, sorted by event ID
     * @throws com.sitogether.exception.DatabaseException when the read fails
     */
    public List<Event> loadAll(List<Room> rooms) {
        return database.withReadLock("Could not load the events from the database",
                connection -> loadAll(connection, rooms));
    }

    /**
     * Loads all events using the given connection, so the read runs
     * inside the caller's transaction and sees a consistent snapshot.
     * Also loads the additional rooms of the multi-room events and
     * attaches them to their events.
     *
     * @param connection the connection of the caller's transaction
     * @param rooms the shared room list of the application
     * @return all events, sorted by event ID
     * @throws SQLException when the read fails
     */
    public List<Event> loadAll(Connection connection, List<Room> rooms) throws SQLException {
        ArrayList<Event> events = new ArrayList<>();
        String sql = "SELECT event_id, event_type, title, description, date, start_time, end_time, "
                + "capacity, participation, scope, target_department, target_year, target_staff_roles, "
                + "room_name, speaker_name, speaker_org, speaker_topic, speaker_contact, status, priority "
                + "FROM events ORDER BY event_id";
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                Room room = findRoom(rooms, result.getString("room_name"));
                if (room == null) continue; // room vanished from the table: skip this event

                List<StaffRole> staffRoles = readStaffRoles(result.getString("target_staff_roles"));
                GuestSpeaker speaker = readSpeaker(result);
                LocalDate date = LocalDate.parse(result.getString("date"));
                LocalTime start = LocalTime.parse(result.getString("start_time"));
                LocalTime end = LocalTime.parse(result.getString("end_time"));

                Event event = createEvent(result.getString("event_type"),
                        result.getString("event_id"), result.getString("title"),
                        result.getString("description"), date, start, end,
                        result.getInt("capacity"), ParticipationType.valueOf(result.getString("participation")),
                        EventScope.valueOf(result.getString("scope")),
                        result.getString("target_department"), result.getInt("target_year"),
                        staffRoles, room, speaker);
                event.setStatus(EventStatus.valueOf(result.getString("status")));
                // Events from an older database (or an unreadable value)
                // fall back to NORMAL, the default priority.
                event.setPriority(parsePriority(result.getString("priority")));
                events.add(event);
            }
        }
        events.sort(new EventIdComparator());
        loadAdditionalRooms(connection, events, rooms);
        return events;
    }

    /**
     * Inserts a new event in its own write transaction.
     *
     * @param event the event to save (including its additional rooms)
     * @throws com.sitogether.exception.DatabaseException when the write fails
     */
    public void insert(Event event) {
        database.runInWriteTransaction(
                "Could not save the event " + event.getEventId() + " in the database",
                connection -> insert(connection, event));
    }

    /**
     * Inserts a new event using the given connection, so the write runs
     * inside the caller's transaction; the additional rooms of a
     * multi-room event are saved in the same transaction.
     *
     * @param connection the connection of the caller's transaction
     * @param event the event to save
     * @throws SQLException when the write fails
     */
    public void insert(Connection connection, Event event) throws SQLException {
        String sql = "INSERT OR REPLACE INTO events (event_id, event_type, title, description, date, "
                + "start_time, end_time, capacity, participation, scope, target_department, target_year, "
                + "target_staff_roles, room_name, speaker_name, speaker_org, speaker_topic, speaker_contact, "
                + "status, priority) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            fillEventStatement(statement, event);
            statement.executeUpdate();
        }
        saveAdditionalRooms(connection, event);
    }

    /**
     * Updates every editable column of an event (title, description,
     * schedule, rooms, capacity, speaker, status, priority) in its own
     * write transaction.
     *
     * @param event the event with the new values
     * @throws com.sitogether.exception.DatabaseException when the write fails
     */
    public void update(Event event) {
        database.runInWriteTransaction(
                "Could not update the event " + event.getEventId() + " in the database",
                connection -> update(connection, event));
    }

    /**
     * Updates every editable column of an event using the given
     * connection, so the write runs inside the caller's transaction;
     * the additional rooms of a multi-room event are saved in the same
     * transaction.
     *
     * @param connection the connection of the caller's transaction
     * @param event the event with the new values
     * @throws SQLException when the write fails
     */
    public void update(Connection connection, Event event) throws SQLException {
        String sql = "UPDATE events SET event_type = ?, title = ?, description = ?, date = ?, "
                + "start_time = ?, end_time = ?, capacity = ?, participation = ?, scope = ?, "
                + "target_department = ?, target_year = ?, target_staff_roles = ?, room_name = ?, "
                + "speaker_name = ?, speaker_org = ?, speaker_topic = ?, speaker_contact = ?, status = ?, "
                + "priority = ? WHERE event_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            int index = 1;
            statement.setString(index++, event.getEventType());
            statement.setString(index++, event.getTitle());
            statement.setString(index++, event.getDescription());
            statement.setString(index++, event.getDate().toString());
            statement.setString(index++, event.getStartTime().toString());
            statement.setString(index++, event.getEndTime().toString());
            statement.setInt(index++, event.getCapacity());
            statement.setString(index++, event.getParticipationType().name());
            statement.setString(index++, event.getEventScope().name());
            statement.setString(index++, event.getTargetDepartment());
            statement.setInt(index++, event.getTargetYear());
            statement.setString(index++, writeStaffRoles(event.getTargetStaffRoles()));
            statement.setString(index++, event.getRoom().getRoomName());
            GuestSpeaker speaker = event.getGuestSpeaker();
            statement.setString(index++, speaker == null ? null : speaker.getName());
            statement.setString(index++, speaker == null ? null : speaker.getOrganization());
            statement.setString(index++, speaker == null ? null : speaker.getTopic());
            statement.setString(index++, speaker == null ? null : speaker.getContact());
            statement.setString(index++, event.getStatus().name());
            statement.setString(index++, event.getPriority().name());
            statement.setString(index++, event.getEventId());
            statement.executeUpdate();
        }
        saveAdditionalRooms(connection, event);
    }

    // ---------- helpers ----------

    /**
     * Reads the priority text from the database; a missing column value
     * (old database before the migration) or an unknown name falls
     * back to {@link com.sitogether.enums.EventPriority#NORMAL}.
     *
     * @param storedPriority the raw priority text from the row, may be null
     * @return the parsed priority, never {@code null}
     */
    private EventPriority parsePriority(String storedPriority) {
        if (storedPriority == null || storedPriority.isEmpty()) {
            return EventPriority.NORMAL;
        }
        try {
            return EventPriority.valueOf(storedPriority);
        } catch (IllegalArgumentException unknownName) {
            return EventPriority.NORMAL;
        }
    }

    /**
     * Loads the additional rooms of the multi-room events and attaches
     * them to their events. The main room is NOT in this table - it
     * stays in the {@code events.room_name} column, which keeps older
     * databases valid.
     *
     * @param connection the connection of the caller's transaction
     * @param events the events the additional rooms are attached to
     * @param rooms the shared room list used for the lookups
     * @throws SQLException when the read fails
     */
    private void loadAdditionalRooms(Connection connection, List<Event> events,
                                     List<Room> rooms) throws SQLException {
        String sql = "SELECT event_id, room_name FROM event_rooms ORDER BY rowid";
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                Event event = findEventById(events, result.getString("event_id"));
                Room room = findRoom(rooms, result.getString("room_name"));
                if (event == null || room == null) continue; // incomplete row: skip it
                event.addAdditionalRoom(room);
            }
        }
    }

    /**
     * Saves the additional rooms of one event (called from insert and
     * update, inside the caller's transaction). Rewriting the few rows
     * is simpler than comparing, and keeps the table in sync with the
     * event object.
     *
     * @param connection the connection of the caller's transaction
     * @param event the event whose additional rooms are saved
     * @throws SQLException when the write fails
     */
    private void saveAdditionalRooms(Connection connection, Event event) throws SQLException {
        try (PreparedStatement delete = connection.prepareStatement(
                "DELETE FROM event_rooms WHERE event_id = ?")) {
            delete.setString(1, event.getEventId());
            delete.executeUpdate();
        }
        String insert = "INSERT INTO event_rooms (event_id, room_name) VALUES (?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(insert)) {
            for (Room additional : event.getAdditionalRooms()) {
                statement.setString(1, event.getEventId());
                statement.setString(2, additional.getRoomName());
                statement.executeUpdate();
            }
        }
    }

    private Event findEventById(List<Event> events, String eventId) {
        for (Event event : events) {
            if (event.getEventId().equals(eventId)) return event;
        }
        return null;
    }

    // Creates the correct event subclass from the stored event_type text.
    private Event createEvent(String type, String eventId, String title, String description,
                              LocalDate date, LocalTime start, LocalTime end, int capacity,
                              ParticipationType participation, EventScope scope,
                              String department, int year, List<StaffRole> staffRoles,
                              Room room, GuestSpeaker speaker) {
        if (type.equals("Workshop")) {
            return new Workshop(eventId, title, description, date, start, end, capacity,
                    participation, scope, department, year, staffRoles, room, speaker);
        }
        if (type.equals("Club Gathering")) {
            return new ClubGathering(eventId, title, description, date, start, end, capacity,
                    participation, scope, department, year, staffRoles, room, speaker);
        }
        return new Seminar(eventId, title, description, date, start, end, capacity,
                participation, scope, department, year, staffRoles, room, speaker);
    }

    // Finds the shared Room object with the given name (or null if unknown).
    private Room findRoom(List<Room> rooms, String roomName) {
        for (Room room : rooms) {
            if (room.getRoomName().equals(roomName)) return room;
        }
        return null;
    }

    // Turns "LIBRARIAN,CHEF" back into a list of StaffRole values.
    // An empty text means "no special roles selected".
    private List<StaffRole> readStaffRoles(String storedRoles) {
        ArrayList<StaffRole> roles = new ArrayList<>();
        if (storedRoles != null && !storedRoles.isEmpty()) {
            for (String name : storedRoles.split(",")) {
                roles.add(StaffRole.valueOf(name.trim()));
            }
        }
        return roles;
    }

    // Turns the list of staff roles into one text column, for example "LIBRARIAN,CHEF".
    private String writeStaffRoles(List<StaffRole> roles) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < roles.size(); i++) {
            if (i > 0) text.append(",");
            text.append(roles.get(i).name());
        }
        return text.toString();
    }

    // Builds the GuestSpeaker from the four speaker columns (or null).
    private GuestSpeaker readSpeaker(ResultSet result) throws SQLException {
        String name = result.getString("speaker_name");
        if (name == null) return null;
        return new GuestSpeaker(name, result.getString("speaker_org"),
                result.getString("speaker_topic"), result.getString("speaker_contact"));
    }

    // Fills the 20 columns used by insert (same order as the INSERT statement).
    private void fillEventStatement(PreparedStatement statement, Event event) throws SQLException {
        int index = 1;
        statement.setString(index++, event.getEventId());
        statement.setString(index++, event.getEventType());
        statement.setString(index++, event.getTitle());
        statement.setString(index++, event.getDescription());
        statement.setString(index++, event.getDate().toString());
        statement.setString(index++, event.getStartTime().toString());
        statement.setString(index++, event.getEndTime().toString());
        statement.setInt(index++, event.getCapacity());
        statement.setString(index++, event.getParticipationType().name());
        statement.setString(index++, event.getEventScope().name());
        statement.setString(index++, event.getTargetDepartment());
        statement.setInt(index++, event.getTargetYear());
        statement.setString(index++, writeStaffRoles(event.getTargetStaffRoles()));
        statement.setString(index++, event.getRoom().getRoomName());
        GuestSpeaker speaker = event.getGuestSpeaker();
        statement.setString(index++, speaker == null ? null : speaker.getName());
        statement.setString(index++, speaker == null ? null : speaker.getOrganization());
        statement.setString(index++, speaker == null ? null : speaker.getTopic());
        statement.setString(index++, speaker == null ? null : speaker.getContact());
        statement.setString(index++, event.getStatus().name());
        statement.setString(index++, event.getPriority().name());
    }
}

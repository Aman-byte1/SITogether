package com.sitogether.dao;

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

// EventDAO loads and saves events. One events table stores all three event
// types; the event_type column remembers which subclass to rebuild.
// The guest speaker is stored in four columns of the event row itself,
// because every speaker belongs to exactly one event.
public class EventDAO {
    private final DatabaseConnection database;

    public EventDAO(DatabaseConnection db) {
        this.database = db;
    }

    // Loads all events. The rooms list must be the SAME list the whole
    // application uses, so each event gets the shared Room object of its
    // room name. That keeps the room conflict checks working after a restart.
    public List<Event> loadAll(List<Room> rooms) {
        return database.withReadLock("Could not load the events from the database",
                connection -> loadAll(connection, rooms));
    }

    public List<Event> loadAll(Connection connection, List<Room> rooms) throws SQLException {
        ArrayList<Event> events = new ArrayList<>();
        String sql = "SELECT event_id, event_type, title, description, date, start_time, end_time, "
                + "capacity, participation, scope, target_department, target_year, target_staff_roles, "
                + "room_name, speaker_name, speaker_org, speaker_topic, speaker_contact, status "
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
                events.add(event);
            }
        }
        events.sort(new EventIdComparator());
        return events;
    }

    public void insert(Event event) {
        database.runInWriteTransaction(
                "Could not save the event " + event.getEventId() + " in the database",
                connection -> insert(connection, event));
    }

    public void insert(Connection connection, Event event) throws SQLException {
        String sql = "INSERT OR REPLACE INTO events (event_id, event_type, title, description, date, "
                + "start_time, end_time, capacity, participation, scope, target_department, target_year, "
                + "target_staff_roles, room_name, speaker_name, speaker_org, speaker_topic, speaker_contact, "
                + "status) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            fillEventStatement(statement, event);
            statement.executeUpdate();
        }
    }

    // Updates every editable column of an event (title, description, schedule,
    // room, capacity, speaker, status).
    public void update(Event event) {
        database.runInWriteTransaction(
                "Could not update the event " + event.getEventId() + " in the database",
                connection -> update(connection, event));
    }

    public void update(Connection connection, Event event) throws SQLException {
        String sql = "UPDATE events SET event_type = ?, title = ?, description = ?, date = ?, "
                + "start_time = ?, end_time = ?, capacity = ?, participation = ?, scope = ?, "
                + "target_department = ?, target_year = ?, target_staff_roles = ?, room_name = ?, "
                + "speaker_name = ?, speaker_org = ?, speaker_topic = ?, speaker_contact = ?, status = ? "
                + "WHERE event_id = ?";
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
            statement.setString(index++, event.getEventId());
            statement.executeUpdate();
        }
    }

    // ---------- helpers ----------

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

    // Fills the 19 columns used by insert (same order as the INSERT statement).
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
    }
}

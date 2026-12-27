package com.sitogether.app;

import com.sitogether.dao.DatabaseConnection;
import com.sitogether.dao.EventDAO;
import com.sitogether.dao.RegistrationDAO;
import com.sitogether.dao.RoomDAO;
import com.sitogether.dao.SampleDataSeeder;
import com.sitogether.dao.StaffDAO;
import com.sitogether.dao.StudentDAO;
import com.sitogether.enums.AttendanceStatus;
import com.sitogether.enums.EventStatus;
import com.sitogether.enums.ParticipationType;
import com.sitogether.enums.StaffRole;
import com.sitogether.exception.EventNotFoundException;
import com.sitogether.exception.RegistrationException;
import com.sitogether.model.Event;
import com.sitogether.model.Participant;
import com.sitogether.model.Registration;
import com.sitogether.model.Room;
import com.sitogether.model.Staff;
import com.sitogether.model.Student;
import com.sitogether.service.EventManager;
import com.sitogether.service.RegistrationManager;
import com.sitogether.service.RoomManager;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;

// AppContext holds everything the whole application shares:
// the lists of students, staff, rooms and events, the three manager
// classes with all the business rules, and the DAO classes that
// save everything in the SQLite database.
//
// For multi-instance synchronization:
// 1. Every mutating operation opens a SQLite BEGIN IMMEDIATE write
//    transaction, loads a fresh snapshot from SQLite, applies the business
//    rules through the service classes against that latest state, commits,
//    and refreshes the in-memory collections and HashMap index.
// 2. Auto-refresh checks PRAGMA data_version before performing a full reload
//    so idle instances avoid unnecessary table scans.
public class AppContext {

    // Immutable point-in-time snapshot loaded from SQLite inside a single
    // transaction. Screens can load a snapshot on a background thread and
    // apply it safely on the JavaFX Application Thread.
    public static final class DatabaseSnapshot {
        private final List<Student> students;
        private final List<Staff> staffMembers;
        private final List<Room> rooms;
        private final List<Event> events;
        private final long dataVersion;
        private final long observedLocalWriteVersion;

        DatabaseSnapshot(List<Student> students, List<Staff> staffMembers,
                         List<Room> rooms, List<Event> events,
                         long dataVersion, long observedLocalWriteVersion) {
            this.students = students;
            this.staffMembers = staffMembers;
            this.rooms = rooms;
            this.events = events;
            this.dataVersion = dataVersion;
            this.observedLocalWriteVersion = observedLocalWriteVersion;
        }
    }

    private final Object stateLock = new Object();

    private final ArrayList<Student> students = new ArrayList<>();
    private final ArrayList<Staff> staffMembers = new ArrayList<>();
    private final ArrayList<Event> events = new ArrayList<>();
    private final ArrayList<Room> rooms = new ArrayList<>();

    private final RegistrationManager registrationManager = new RegistrationManager();
    private final EventManager eventManager;
    private final RoomManager roomManager;

    private final DatabaseConnection database;
    private final StudentDAO studentDAO;
    private final StaffDAO staffDAO;
    private final RoomDAO roomDAO;
    private final EventDAO eventDAO;
    private final RegistrationDAO registrationDAO;

    // SQLite's PRAGMA data_version changes whenever ANOTHER connection commits.
    // localWriteVersion tracks commits performed by THIS connection.
    private volatile long lastDataVersion = -1L;
    private final AtomicLong localWriteVersion = new AtomicLong(0L);
    private volatile long lastAppliedLocalWriteVersion = -1L;

    public AppContext() {
        this(DatabaseConnection.getInstance(), true);
    }

    public AppContext(DatabaseConnection database) {
        this(database, true);
    }

    public AppContext(DatabaseConnection database, boolean seedSampleDataIfEmpty) {
        this.database = database;
        this.studentDAO = new StudentDAO(database);
        this.staffDAO = new StaffDAO(database);
        this.roomDAO = new RoomDAO(database);
        this.eventDAO = new EventDAO(database);
        this.registrationDAO = new RegistrationDAO(database);

        this.eventManager = new EventManager(events, students, staffMembers, registrationManager);
        this.roomManager = new RoomManager(rooms, events);

        DatabaseSnapshot initial = loadSnapshot();
        if (seedSampleDataIfEmpty && isSnapshotEmpty(initial)) {
            // Double-check inside a BEGIN IMMEDIATE transaction so two instances
            // launching simultaneously against a fresh DB never double-seed.
            initial = database.withWriteTransaction(
                    "Could not initialize sample data in the database",
                    connection -> {
                        DatabaseSnapshot current = readSnapshot(connection, localWriteVersion.get());
                        if (isSnapshotEmpty(current)) {
                            EventManager seedEventManager = new EventManager(
                                    current.events, current.students, current.staffMembers, registrationManager);
                            SampleDataSeeder.seed(
                                    current.students, current.staffMembers, current.rooms, seedEventManager);
                            for (Student student : current.students) {
                                studentDAO.insert(connection, student);
                            }
                            for (Staff staff : current.staffMembers) {
                                staffDAO.insert(connection, staff);
                            }
                            for (Room room : current.rooms) {
                                roomDAO.insert(connection, room);
                            }
                            for (Event event : current.events) {
                                eventDAO.insert(connection, event);
                                registrationDAO.saveAllForEvent(connection, event);
                            }
                            return readSnapshot(connection, localWriteVersion.incrementAndGet());
                        }
                        return current;
                    });
        }
        applySnapshot(initial);
    }

    // ---------- read access for the screens ----------

    public List<Student> getStudents() { return students; }
    public List<Staff> getStaffMembers() { return staffMembers; }
    public List<Event> getEvents() { return events; }
    public List<Room> getRooms() { return rooms; }
    public EventManager getEventManager() { return eventManager; }
    public RegistrationManager getRegistrationManager() { return registrationManager; }
    public RoomManager getRoomManager() { return roomManager; }
    public Path getDatabasePath() { return database.getDatabasePath(); }

    // Small search helpers, used by the screens (for example the logins).
    public Student findStudent(String studentId) { return eventManager.findStudent(studentId); }
    public Staff findStaff(String staffId) { return eventManager.findStaff(staffId); }
    public Event findEvent(String eventId) { return eventManager.findById(eventId); }

    // ---------- synchronization and reload ----------

    // Returns true if another instance committed changes (PRAGMA data_version)
    // or if this connection committed changes not yet applied to the UI lists.
    public boolean hasDatabaseChanges() {
        if (database.isClosed()) {
            return false;
        }
        long currentDataVersion = database.readDataVersion();
        return currentDataVersion != lastDataVersion
                || localWriteVersion.get() != lastAppliedLocalWriteVersion;
    }

    // Always loads a fresh consistent snapshot from SQLite and updates the
    // in-memory collections and EventManager index.
    public void reloadFromDatabase() {
        if (database.isClosed()) {
            return;
        }
        applySnapshot(loadSnapshot());
    }

    // Reloads only when SQLite reports a change. Returns true if data changed.
    public boolean reloadIfChanged() {
        if (!hasDatabaseChanges()) {
            return false;
        }
        applySnapshot(loadSnapshot());
        return true;
    }

    // Background-safe loader: checks PRAGMA data_version and only loads all
    // tables when changes occurred. Returns null when nothing changed.
    public DatabaseSnapshot loadSnapshotIfChanged() {
        if (!hasDatabaseChanges()) {
            return null;
        }
        return loadSnapshot();
    }

    // Replaces in-memory collections and rebuilds EventManager's ID index.
    // Called on the FX thread by AutoRefreshScheduler after background loading.
    public void applySnapshot(DatabaseSnapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        synchronized (stateLock) {
            students.clear();
            students.addAll(snapshot.students);

            staffMembers.clear();
            staffMembers.addAll(snapshot.staffMembers);

            rooms.clear();
            rooms.addAll(snapshot.rooms);

            events.clear();
            events.addAll(snapshot.events);

            eventManager.rebuildIndex();
            lastDataVersion = snapshot.dataVersion;
            lastAppliedLocalWriteVersion = snapshot.observedLocalWriteVersion;
        }
    }

    private DatabaseSnapshot loadSnapshot() {
        return database.withReadTransaction(
                "Could not reload data from the database",
                connection -> readSnapshot(connection, localWriteVersion.get()));
    }

    private DatabaseSnapshot readSnapshot(Connection connection, long observedLocalWrite) throws SQLException {
        long dataVersion = readDataVersion(connection);
        List<Student> loadedStudents = studentDAO.loadAll(connection);
        List<Staff> loadedStaff = staffDAO.loadAll(connection);
        List<Room> loadedRooms = roomDAO.loadAll(connection);
        List<Event> loadedEvents = eventDAO.loadAll(connection, loadedRooms);
        registrationDAO.loadAll(connection, loadedEvents, loadedStudents, loadedStaff);
        return new DatabaseSnapshot(
                loadedStudents, loadedStaff, loadedRooms, loadedEvents, dataVersion, observedLocalWrite);
    }

    private long readDataVersion(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("PRAGMA data_version")) {
            return result.next() ? result.getLong(1) : 0L;
        }
    }

    private boolean isSnapshotEmpty(DatabaseSnapshot snapshot) {
        return snapshot.students.isEmpty()
                && snapshot.staffMembers.isEmpty()
                && snapshot.rooms.isEmpty()
                && snapshot.events.isEmpty();
    }

    // ---------- changing data (each method reads latest DB state first) ----------

    // Adds a campus room if no room with the same name already exists.
    // Returns true if the room was newly inserted, false if it already existed.
    public boolean addRoomIfAbsent(Room room) {
        final boolean[] inserted = new boolean[1];
        DatabaseSnapshot updated = database.withWriteTransaction(
                "Could not save the room " + room.getRoomName() + " in the database",
                connection -> {
                    DatabaseSnapshot fresh = readSnapshot(connection, localWriteVersion.get());
                    if (findRoomByName(fresh.rooms, room.getRoomName()) != null) {
                        return fresh;
                    }
                    roomDAO.insert(connection, room);
                    inserted[0] = true;
                    return readSnapshot(connection, localWriteVersion.incrementAndGet());
                });
        applySnapshot(updated);
        return inserted[0];
    }

    // Creates a student profile and enrolls the student in all current
    // upcoming mandatory events loaded fresh from SQLite.
    public Student createStudentProfile(String studentId, String fullName,
                                        String department, int year) {
        Student student = new Student(studentId, fullName, department, year);
        DatabaseSnapshot updated = database.withWriteTransaction(
                "Could not save the student " + studentId + " in the database",
                connection -> {
                    DatabaseSnapshot fresh = readSnapshot(connection, localWriteVersion.get());
                    EventManager freshEventManager = new EventManager(
                            fresh.events, fresh.students, fresh.staffMembers, registrationManager);

                    fresh.students.add(student);
                    studentDAO.insert(connection, student);
                    for (Event event : freshEventManager.enrollNewParticipantInMandatoryEvents(student)) {
                        eventDAO.update(connection, event);
                        registrationDAO.saveAllForEvent(connection, event);
                    }
                    return readSnapshot(connection, localWriteVersion.incrementAndGet());
                });
        applySnapshot(updated);
        return student;
    }

    // Creates a staff profile and enrolls the staff member in all current
    // upcoming mandatory events loaded fresh from SQLite.
    public Staff createStaffProfile(String staffId, String fullName, StaffRole role) {
        Staff staff = new Staff(staffId, fullName, role);
        DatabaseSnapshot updated = database.withWriteTransaction(
                "Could not save the staff member " + staffId + " in the database",
                connection -> {
                    DatabaseSnapshot fresh = readSnapshot(connection, localWriteVersion.get());
                    EventManager freshEventManager = new EventManager(
                            fresh.events, fresh.students, fresh.staffMembers, registrationManager);

                    fresh.staffMembers.add(staff);
                    staffDAO.insert(connection, staff);
                    for (Event event : freshEventManager.enrollNewParticipantInMandatoryEvents(staff)) {
                        eventDAO.update(connection, event);
                        registrationDAO.saveAllForEvent(connection, event);
                    }
                    return readSnapshot(connection, localWriteVersion.incrementAndGet());
                });
        applySnapshot(updated);
        return staff;
    }

    // Publishes a new event after checking room availability against the
    // latest database state inside a BEGIN IMMEDIATE transaction.
    public void publishEvent(Event event) {
        publishEventInternal(freshEventManager -> event);
        syncEventReference(event, findEvent(event.getEventId()));
    }

    // Publishes a new event whose ID is generated inside the write transaction
    // so two instances publishing simultaneously never collide on the same ID.
    public Event publishNewEvent(Function<String, Event> eventFactory) {
        return publishEventInternal(freshEventManager -> eventFactory.apply(freshEventManager.nextEventId()));
    }

    private Event publishEventInternal(Function<EventManager, Event> eventSupplier) {
        final Event[] publishedHolder = new Event[1];
        DatabaseSnapshot updated = database.withWriteTransaction(
                "Could not publish the event in the database",
                connection -> {
                    DatabaseSnapshot fresh = readSnapshot(connection, localWriteVersion.get());
                    RoomManager freshRoomManager = new RoomManager(fresh.rooms, fresh.events);
                    EventManager freshEventManager = new EventManager(
                            fresh.events, fresh.students, fresh.staffMembers, registrationManager);

                    Event toPublish = eventSupplier.apply(freshEventManager);
                    Room freshRoom = findRoomByName(fresh.rooms, toPublish.getRoom().getRoomName());
                    if (freshRoom != null) {
                        toPublish.setRoom(freshRoom);
                    }

                    freshRoomManager.validateAvailable(toPublish.getRoom(), toPublish.getDate(),
                            toPublish.getStartTime(), toPublish.getEndTime(), toPublish);

                    // Clear any pre-existing registrations before mandatory enrollment
                    // so re-trying after a rollback cannot create duplicates.
                    toPublish.getRegistrations().clear();
                    freshEventManager.publish(toPublish);
                    eventDAO.insert(connection, toPublish);
                    registrationDAO.saveAllForEvent(connection, toPublish);
                    publishedHolder[0] = toPublish;
                    return readSnapshot(connection, localWriteVersion.incrementAndGet());
                });
        applySnapshot(updated);
        Event committed = findEvent(publishedHolder[0].getEventId());
        return committed != null ? committed : publishedHolder[0];
    }

    // Saves changes to an event's editable details after validating against
    // the latest database state (status, confirmed count, room capacity, and
    // room schedule conflicts).
    public void updateEventDetails(Event event) {
        DatabaseSnapshot updated = database.withWriteTransaction(
                "Could not update the event " + event.getEventId() + " in the database",
                connection -> {
                    DatabaseSnapshot fresh = readSnapshot(connection, localWriteVersion.get());
                    RoomManager freshRoomManager = new RoomManager(fresh.rooms, fresh.events);
                    EventManager freshEventManager = new EventManager(
                            fresh.events, fresh.students, fresh.staffMembers, registrationManager);

                    Event existing = freshEventManager.requireEvent(event.getEventId());
                    if (existing.getStatus() == EventStatus.CANCELLED) {
                        throw new RegistrationException(
                                "This event is cancelled. Cancelled events cannot be updated.");
                    }

                    Room targetRoom = findRoomByName(fresh.rooms, event.getRoom().getRoomName());
                    if (targetRoom == null) {
                        targetRoom = event.getRoom();
                    }

                    if (existing.getParticipationType() != ParticipationType.MANDATORY) {
                        if (event.getCapacity() > targetRoom.getCapacity()) {
                            throw new RegistrationException(targetRoom.getRoomName()
                                    + " only has " + targetRoom.getCapacity()
                                    + " seats. Enter a smaller capacity or choose another room.");
                        }
                        if (event.getCapacity() < existing.getConfirmedCount()) {
                            throw new RegistrationException("You already have "
                                    + existing.getConfirmedCount()
                                    + " confirmed participants. The capacity cannot be smaller than that.");
                        }
                    }

                    freshRoomManager.validateAvailable(targetRoom, event.getDate(),
                            event.getStartTime(), event.getEndTime(), existing);

                    existing.setTitle(event.getTitle());
                    existing.setDescription(event.getDescription());
                    existing.setDate(event.getDate());
                    existing.setStartTime(event.getStartTime());
                    existing.setEndTime(event.getEndTime());
                    if (existing.getParticipationType() != ParticipationType.MANDATORY) {
                        existing.setCapacity(event.getCapacity());
                    }
                    existing.setRoom(targetRoom);
                    existing.setGuestSpeaker(event.getGuestSpeaker());

                    eventDAO.update(connection, existing);
                    return readSnapshot(connection, localWriteVersion.incrementAndGet());
                });
        applySnapshot(updated);
        syncEventReference(event, findEvent(event.getEventId()));
    }

    // Saves a status change using the event's current status value.
    public void changeEventStatus(Event event) {
        changeEventStatus(event, event.getStatus());
    }

    // Saves a status change (upcoming / completed / cancelled) after
    // validating against the latest database state inside a write transaction.
    public void changeEventStatus(Event event, EventStatus newStatus) {
        DatabaseSnapshot updated = database.withWriteTransaction(
                "Could not update the status of event " + event.getEventId(),
                connection -> {
                    DatabaseSnapshot fresh = readSnapshot(connection, localWriteVersion.get());
                    RoomManager freshRoomManager = new RoomManager(fresh.rooms, fresh.events);
                    EventManager freshEventManager = new EventManager(
                            fresh.events, fresh.students, fresh.staffMembers, registrationManager);

                    Event existing = freshEventManager.requireEvent(event.getEventId());
                    if (newStatus == EventStatus.UPCOMING) {
                        freshRoomManager.validateAvailable(existing.getRoom(), existing.getDate(),
                                existing.getStartTime(), existing.getEndTime(), existing);
                    }
                    existing.setStatus(newStatus);
                    eventDAO.update(connection, existing);
                    return readSnapshot(connection, localWriteVersion.incrementAndGet());
                });
        applySnapshot(updated);
        syncEventReference(event, findEvent(event.getEventId()));
    }

    // Registers a participant for an optional event (confirmed or waitlisted)
    // using the latest committed state from SQLite inside a BEGIN IMMEDIATE
    // write transaction.
    public String registerForEvent(Event event, Participant participant) {
        final String[] messageHolder = new String[1];
        DatabaseSnapshot updated = database.withWriteTransaction(
                "Could not save the registration for event " + event.getEventId(),
                connection -> {
                    DatabaseSnapshot fresh = readSnapshot(connection, localWriteVersion.get());
                    EventManager freshEventManager = new EventManager(
                            fresh.events, fresh.students, fresh.staffMembers, registrationManager);

                    Event managedEvent = freshEventManager.requireEvent(event.getEventId());
                    Participant managedParticipant = findLatestParticipant(freshEventManager, participant);
                    messageHolder[0] = registrationManager.registerParticipant(
                            managedEvent, managedParticipant);
                    registrationDAO.saveAllForEvent(connection, managedEvent);
                    return readSnapshot(connection, localWriteVersion.incrementAndGet());
                });
        applySnapshot(updated);
        syncEventReference(event, findEvent(event.getEventId()));
        return messageHolder[0];
    }

    // Cancels a participant's place or waitlist position using the latest
    // committed state from SQLite inside a BEGIN IMMEDIATE write transaction.
    // If a confirmed participant cancels, the first waitlisted participant is
    // promoted atomically in the same transaction.
    public String cancelRegistration(Event event, Participant participant) {
        final String[] messageHolder = new String[1];
        DatabaseSnapshot updated = database.withWriteTransaction(
                "Could not cancel the registration for event " + event.getEventId(),
                connection -> {
                    DatabaseSnapshot fresh = readSnapshot(connection, localWriteVersion.get());
                    EventManager freshEventManager = new EventManager(
                            fresh.events, fresh.students, fresh.staffMembers, registrationManager);

                    Event managedEvent = freshEventManager.requireEvent(event.getEventId());
                    Participant managedParticipant = findLatestParticipant(freshEventManager, participant);
                    messageHolder[0] = registrationManager.cancelRegistration(
                            managedEvent, managedParticipant);
                    registrationDAO.saveAllForEvent(connection, managedEvent);
                    return readSnapshot(connection, localWriteVersion.incrementAndGet());
                });
        applySnapshot(updated);
        syncEventReference(event, findEvent(event.getEventId()));
        return messageHolder[0];
    }

    // Records attendance for one confirmed registration without overwriting
    // concurrent registration or waitlist changes from other instances.
    public void recordAttendance(Registration registration, Event event,
                                 AttendanceStatus status) {
        DatabaseSnapshot updated = database.withWriteTransaction(
                "Could not record attendance for event " + event.getEventId(),
                connection -> {
                    DatabaseSnapshot fresh = readSnapshot(connection, localWriteVersion.get());
                    EventManager freshEventManager = new EventManager(
                            fresh.events, fresh.students, fresh.staffMembers, registrationManager);

                    Event managedEvent = freshEventManager.requireEvent(event.getEventId());
                    if (managedEvent.getStatus() == EventStatus.CANCELLED) {
                        throw new RegistrationException(
                                "This event is cancelled. Attendance cannot be recorded.");
                    }
                    String participantId = registration.getParticipant().getParticipantId();
                    int rowsUpdated = registrationDAO.updateAttendance(
                            connection, managedEvent.getEventId(), participantId, status);
                    if (rowsUpdated == 0) {
                        throw new RegistrationException(
                                "This participant no longer has a confirmed place in this event.");
                    }
                    return readSnapshot(connection, localWriteVersion.incrementAndGet());
                });
        applySnapshot(updated);
    }

    // Called when the window closes.
    public void closeDatabase() {
        database.close();
    }

    // ---------- helpers ----------

    private Room findRoomByName(List<Room> roomList, String roomName) {
        for (Room room : roomList) {
            if (room.getRoomName().equals(roomName)) {
                return room;
            }
        }
        return null;
    }

    private Participant findLatestParticipant(EventManager freshEventManager, Participant fallback) {
        String id = fallback.getParticipantId();
        Student student = freshEventManager.findStudent(id);
        if (student != null) {
            return student;
        }
        Staff staff = freshEventManager.findStaff(id);
        if (staff != null) {
            return staff;
        }
        return fallback;
    }

    // Copies the freshly committed database state back onto a caller-held
    // Event reference (unless it is already the exact same instance).
    private void syncEventReference(Event target, Event committed) {
        if (target == null || committed == null || target == committed) {
            return;
        }
        target.setTitle(committed.getTitle());
        target.setDescription(committed.getDescription());
        target.setDate(committed.getDate());
        target.setStartTime(committed.getStartTime());
        target.setEndTime(committed.getEndTime());
        target.setCapacity(committed.getCapacity());
        target.setRoom(committed.getRoom());
        target.setGuestSpeaker(committed.getGuestSpeaker());
        target.setStatus(committed.getStatus());
        target.getRegistrations().clear();
        target.getRegistrations().addAll(committed.getRegistrations());
    }
}

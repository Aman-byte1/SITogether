package com.sitogether.app;

import com.sitogether.dao.DatabaseConnection;
import com.sitogether.dao.EventDAO;
import com.sitogether.dao.RegistrationDAO;
import com.sitogether.dao.ResourceAllocationDAO;
import com.sitogether.dao.ResourceDAO;
import com.sitogether.dao.RoomDAO;
import com.sitogether.dao.SampleDataSeeder;
import com.sitogether.dao.StaffDAO;
import com.sitogether.dao.StudentDAO;
import com.sitogether.enums.AttendanceStatus;
import com.sitogether.enums.EventStatus;
import com.sitogether.enums.ParticipationType;
import com.sitogether.enums.ResourceCategory;
import com.sitogether.enums.StaffRole;
import com.sitogether.exception.EventNotFoundException;
import com.sitogether.exception.RegistrationException;
import com.sitogether.model.Event;
import com.sitogether.model.Participant;
import com.sitogether.model.Registration;
import com.sitogether.model.Resource;
import com.sitogether.model.ResourceRequest;
import com.sitogether.model.Room;
import com.sitogether.model.Staff;
import com.sitogether.model.Student;
import com.sitogether.service.EventManager;
import com.sitogether.service.RegistrationManager;
import com.sitogether.service.ResourceManager;
import com.sitogether.service.RoomManager;
import com.sitogether.service.SchedulingManager;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;

/**
 * Holds everything the whole application shares: the lists of students,
 * staff, rooms, events and resources, the manager classes with all the
 * business rules, and the DAO classes that save everything in the
 * SQLite database.
 *
 * <p>For multi-instance synchronization:
 * <ol>
 *   <li>Every mutating operation opens a SQLite {@code BEGIN IMMEDIATE}
 *       write transaction, loads a fresh snapshot from SQLite, applies
 *       the business rules through the service classes against that
 *       latest state, commits, and refreshes the in-memory collections
 *       and the HashMap index.</li>
 *   <li>Auto-refresh checks {@code PRAGMA data_version} before
 *       performing a full reload, so idle instances avoid unnecessary
 *       table scans.</li>
 * </ol>
 *
 * <p>Because every change works on the latest committed state inside
 * one transaction, two running instances can never overwrite each
 * other's work or double-book a room.
 */
public class AppContext {

    /**
     * Immutable point-in-time snapshot of all data, loaded from SQLite
     * inside a single transaction.
     *
     * <p>Screens can load a snapshot on a background thread and apply
     * it safely on the JavaFX Application Thread via
     * {@link AppContext#applySnapshot(DatabaseSnapshot)}.
     */
    public static final class DatabaseSnapshot {
        private final List<Student> students;
        private final List<Staff> staffMembers;
        private final List<Room> rooms;
        private final List<Event> events;
        private final List<Resource> resources;
        private final long dataVersion;
        private final long observedLocalWriteVersion;

        /**
         * Creates a snapshot of the loaded data (built by
         * {@code AppContext} while reading the database).
         *
         * @param students the loaded students
         * @param staffMembers the loaded staff members
         * @param rooms the loaded campus rooms
         * @param events the loaded events (with registrations, rooms and resource requests)
         * @param resources the loaded resource inventory
         * @param dataVersion the SQLite {@code PRAGMA data_version} at load time
         * @param observedLocalWriteVersion the local write counter of this instance
         */
        DatabaseSnapshot(List<Student> students, List<Staff> staffMembers,
                         List<Room> rooms, List<Event> events, List<Resource> resources,
                         long dataVersion, long observedLocalWriteVersion) {
            this.students = students;
            this.staffMembers = staffMembers;
            this.rooms = rooms;
            this.events = events;
            this.resources = resources;
            this.dataVersion = dataVersion;
            this.observedLocalWriteVersion = observedLocalWriteVersion;
        }
    }

    private final Object stateLock = new Object();

    private final ArrayList<Student> students = new ArrayList<>();
    private final ArrayList<Staff> staffMembers = new ArrayList<>();
    private final ArrayList<Event> events = new ArrayList<>();
    private final ArrayList<Room> rooms = new ArrayList<>();
    private final ArrayList<Resource> resources = new ArrayList<>();

    private final RegistrationManager registrationManager = new RegistrationManager();
    private final EventManager eventManager;
    private final RoomManager roomManager;
    private final ResourceManager resourceManager;
    private final SchedulingManager schedulingManager;

    private final DatabaseConnection database;
    private final StudentDAO studentDAO;
    private final StaffDAO staffDAO;
    private final RoomDAO roomDAO;
    private final EventDAO eventDAO;
    private final RegistrationDAO registrationDAO;
    private final ResourceDAO resourceDAO;
    private final ResourceAllocationDAO resourceAllocationDAO;

    // SQLite's PRAGMA data_version changes whenever ANOTHER connection commits.
    // localWriteVersion tracks commits performed by THIS connection.
    private volatile long lastDataVersion = -1L;
    private final AtomicLong localWriteVersion = new AtomicLong(0L);
    private volatile long lastAppliedLocalWriteVersion = -1L;

    /**
     * Creates the application context on the shared singleton database
     * connection, seeding the sample data on a fresh file.
     *
     * @throws com.sitogether.exception.DatabaseException when the database cannot be opened
     */
    public AppContext() {
        this(DatabaseConnection.getInstance(), true);
    }

    /**
     * Creates the application context on the given database connection,
     * seeding the sample data on a fresh file. Used by tests that open
     * their own connection to a temporary file.
     *
     * @param database the connection used for every load and write
     */
    public AppContext(DatabaseConnection database) {
        this(database, true);
    }

    /**
     * Creates the application context on the given database connection
     * and loads the first snapshot.
     *
     * <p>When the database is completely empty and seeding is allowed,
     * the sample data is inserted inside a write transaction with a
     * double-check, so two instances launching simultaneously against a
     * fresh file never double-seed.
     *
     * @param database the connection used for every load and write
     * @param seedSampleDataIfEmpty {@code true} to fill an empty
     *                              database with the sample data
     */
    public AppContext(DatabaseConnection database, boolean seedSampleDataIfEmpty) {
        this.database = database;
        this.studentDAO = new StudentDAO(database);
        this.staffDAO = new StaffDAO(database);
        this.roomDAO = new RoomDAO(database);
        this.eventDAO = new EventDAO(database);
        this.registrationDAO = new RegistrationDAO(database);
        this.resourceDAO = new ResourceDAO(database);
        this.resourceAllocationDAO = new ResourceAllocationDAO(database);

        this.eventManager = new EventManager(events, students, staffMembers, registrationManager);
        this.roomManager = new RoomManager(rooms, events);
        this.resourceManager = new ResourceManager(resources);
        this.schedulingManager = new SchedulingManager(rooms, events);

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
                            SampleDataSeeder.seed(current.students, current.staffMembers,
                                    current.rooms, current.resources, seedEventManager);
                            for (Student student : current.students) {
                                studentDAO.insert(connection, student);
                            }
                            for (Staff staff : current.staffMembers) {
                                staffDAO.insert(connection, staff);
                            }
                            for (Room room : current.rooms) {
                                roomDAO.insert(connection, room);
                            }
                            for (Resource resource : current.resources) {
                                resourceDAO.insert(connection, resource);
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

    /**
     * Returns the students currently loaded from the database.
     *
     * @return the live list of students
     */
    public List<Student> getStudents() { return students; }

    /**
     * Returns the staff members currently loaded from the database.
     *
     * @return the live list of staff members
     */
    public List<Staff> getStaffMembers() { return staffMembers; }

    /**
     * Returns the events currently loaded from the database.
     *
     * @return the live list of events
     */
    public List<Event> getEvents() { return events; }

    /**
     * Returns the campus rooms currently loaded from the database.
     *
     * @return the live list of rooms
     */
    public List<Room> getRooms() { return rooms; }

    /**
     * Returns the resource inventory currently loaded from the database.
     *
     * @return the live list of resources
     */
    public List<Resource> getResources() { return resources; }

    /**
     * Returns the event manager with the ID index and publishing rules.
     *
     * @return the shared event manager
     */
    public EventManager getEventManager() { return eventManager; }

    /**
     * Returns the registration manager with the registration rules.
     *
     * @return the shared registration manager
     */
    public RegistrationManager getRegistrationManager() { return registrationManager; }

    /**
     * Returns the room manager with the availability rules.
     *
     * @return the shared room manager
     */
    public RoomManager getRoomManager() { return roomManager; }

    /**
     * Returns the resource manager with the allocation rules.
     *
     * @return the shared resource manager
     */
    public ResourceManager getResourceManager() { return resourceManager; }

    /**
     * Returns the scheduling manager with the schedule proposals.
     *
     * @return the shared scheduling manager
     */
    public SchedulingManager getSchedulingManager() { return schedulingManager; }

    /**
     * Returns the absolute path of the SQLite database file.
     *
     * @return the database path
     */
    public Path getDatabasePath() { return database.getDatabasePath(); }

    /**
     * Finds a student by their ID (small search helper for the screens,
     * for example the logins).
     *
     * @param studentId the student ID to look up
     * @return the matching student, or {@code null} when unknown
     */
    public Student findStudent(String studentId) { return eventManager.findStudent(studentId); }

    /**
     * Finds a staff member by their ID (small search helper for the
     * screens).
     *
     * @param staffId the staff ID to look up
     * @return the matching staff member, or {@code null} when unknown
     */
    public Staff findStaff(String staffId) { return eventManager.findStaff(staffId); }

    /**
     * Finds an event by its ID (small search helper for the screens).
     *
     * @param eventId the event ID to look up
     * @return the matching event, or {@code null} when unknown
     */
    public Event findEvent(String eventId) { return eventManager.findById(eventId); }

    // ---------- synchronization and reload ----------

    /**
     * Returns whether the database changed since the last snapshot.
     *
     * <p>{@code true} when another instance committed changes ({@code
     * PRAGMA data_version}) or when this connection committed changes
     * not yet applied to the UI lists.
     *
     * @return {@code true} when a reload would bring new data
     */
    public boolean hasDatabaseChanges() {
        if (database.isClosed()) {
            return false;
        }
        long currentDataVersion = database.readDataVersion();
        return currentDataVersion != lastDataVersion
                || localWriteVersion.get() != lastAppliedLocalWriteVersion;
    }

    /**
     * Reloads everything from SQLite.
     *
     * <p>Always loads a fresh consistent snapshot from SQLite and
     * updates the in-memory collections and the event manager index,
     * regardless of whether anything changed.
     */
    public void reloadFromDatabase() {
        if (database.isClosed()) {
            return;
        }
        applySnapshot(loadSnapshot());
    }

    /**
     * Reloads from SQLite only when the database reports a change.
     *
     * @return {@code true} when data was reloaded, {@code false} when
     *         nothing changed since the last snapshot
     */
    public boolean reloadIfChanged() {
        if (!hasDatabaseChanges()) {
            return false;
        }
        applySnapshot(loadSnapshot());
        return true;
    }

    /**
     * Background-safe loader for the auto-refresh scheduler.
     *
     * <p>Checks {@code PRAGMA data_version} and only loads all tables
     * when changes occurred.
     *
     * @return a fresh snapshot, or {@code null} when nothing changed
     */
    public DatabaseSnapshot loadSnapshotIfChanged() {
        if (!hasDatabaseChanges()) {
            return null;
        }
        return loadSnapshot();
    }

    /**
     * Replaces the in-memory collections with the given snapshot and
     * rebuilds the event manager's ID index.
     *
     * <p>Called on the JavaFX Application Thread by the
     * {@link com.sitogether.gui.AutoRefreshScheduler} after a snapshot
     * was loaded in the background.
     *
     * @param snapshot the snapshot to apply; {@code null} is ignored
     */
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

            resources.clear();
            resources.addAll(snapshot.resources);

            eventManager.rebuildIndex();
            lastDataVersion = snapshot.dataVersion;
            lastAppliedLocalWriteVersion = snapshot.observedLocalWriteVersion;
        }
    }

    /**
     * Loads a fresh snapshot inside a read transaction.
     *
     * @return the freshly loaded snapshot
     */
    private DatabaseSnapshot loadSnapshot() {
        return database.withReadTransaction(
                "Could not reload data from the database",
                connection -> readSnapshot(connection, localWriteVersion.get()));
    }

    /**
     * Reads every table into a snapshot using the given connection: the
     * students, staff, rooms and events are loaded first, then the
     * registrations are attached to their events, then the resources
     * are loaded and the resource requests are attached to their
     * events - all with shared objects, so quantity and conflict
     * checks work on the same instances.
     *
     * @param connection the connection of the caller's transaction
     * @param observedLocalWrite the local write counter at load time
     * @return the complete snapshot of the database content
     * @throws SQLException when any table read fails
     */
    private DatabaseSnapshot readSnapshot(Connection connection, long observedLocalWrite) throws SQLException {
        long dataVersion = readDataVersion(connection);
        List<Student> loadedStudents = studentDAO.loadAll(connection);
        List<Staff> loadedStaff = staffDAO.loadAll(connection);
        List<Room> loadedRooms = roomDAO.loadAll(connection);
        List<Event> loadedEvents = eventDAO.loadAll(connection, loadedRooms);
        registrationDAO.loadAll(connection, loadedEvents, loadedStudents, loadedStaff);
        List<Resource> loadedResources = resourceDAO.loadAll(connection);
        resourceAllocationDAO.loadAll(connection, loadedEvents, loadedResources);
        return new DatabaseSnapshot(
                loadedStudents, loadedStaff, loadedRooms, loadedEvents, loadedResources,
                dataVersion, observedLocalWrite);
    }

    /**
     * Reads SQLite's {@code PRAGMA data_version} using the given
     * connection.
     *
     * @param connection the connection to read from
     * @return the current data version
     * @throws SQLException when the pragma read fails
     */
    private long readDataVersion(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("PRAGMA data_version")) {
            return result.next() ? result.getLong(1) : 0L;
        }
    }

    /**
     * Returns whether the snapshot contains no data at all (fresh
     * database).
     *
     * @param snapshot the snapshot to inspect
     * @return {@code true} when no students, staff, rooms or events exist
     */
    private boolean isSnapshotEmpty(DatabaseSnapshot snapshot) {
        return snapshot.students.isEmpty()
                && snapshot.staffMembers.isEmpty()
                && snapshot.rooms.isEmpty()
                && snapshot.events.isEmpty();
    }

    // ---------- changing data (each method reads latest DB state first) ----------

    /**
     * Adds a campus room if no room with the same name already exists.
     *
     * <p>The duplicate check runs inside the write transaction against
     * the latest committed state, so two instances adding the same room
     * name at the same time never create a duplicate.
     *
     * @param room the room to add
     * @return {@code true} if the room was newly inserted, {@code
     *         false} if a room with this name already existed
     */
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

    // ---------- resource inventory (professor's comment 1) ----------

    /**
     * Adds a new resource to the inventory.
     *
     * <p>The resource is validated against the latest committed state
     * inside the write transaction (duplicate names are rejected like
     * duplicate room names) and persisted with its generated database ID.
     *
     * @param name the unique resource name
     * @param category whether the resource is reusable equipment or consumable material
     * @param description a short description, may be empty
     * @param quantity the initial number of units, must not be negative
     * @return the saved resource including its generated database ID
     * @throws com.sitogether.exception.RegistrationException when the
     *         input is invalid (see {@link
     *         com.sitogether.service.ResourceManager#addResource})
     */
    public Resource addResource(String name, ResourceCategory category,
                                String description, int quantity) {
        final Resource[] savedHolder = new Resource[1];
        DatabaseSnapshot updated = database.withWriteTransaction(
                "Could not save the resource in the database",
                connection -> {
                    DatabaseSnapshot fresh = readSnapshot(connection, localWriteVersion.get());
                    ResourceManager freshResourceManager = new ResourceManager(fresh.resources);
                    Resource saved = freshResourceManager.addResource(name, category, description, quantity);
                    resourceDAO.insert(connection, saved);
                    savedHolder[0] = saved;
                    return readSnapshot(connection, localWriteVersion.incrementAndGet());
                });
        applySnapshot(updated);
        return savedHolder[0];
    }

    /**
     * Adds new stock to an existing resource.
     *
     * <p>The update runs inside a write transaction on the latest
     * committed state, so two instances restocking at the same time
     * never lose an update.
     *
     * @param resource the resource that received new stock
     * @param additionalUnits the number of new units, at least 1
     * @throws com.sitogether.exception.RegistrationException when the
     *         amount is invalid or the resource no longer exists
     */
    public void restockResource(Resource resource, int additionalUnits) {
        DatabaseSnapshot updated = database.withWriteTransaction(
                "Could not add stock to the resource " + resource.getName(),
                connection -> {
                    DatabaseSnapshot fresh = readSnapshot(connection, localWriteVersion.get());
                    ResourceManager freshResourceManager = new ResourceManager(fresh.resources);
                    Resource freshResource = findFreshResource(fresh.resources, resource);
                    if (freshResource == null) {
                        throw new RegistrationException("This resource is not in the inventory anymore.");
                    }
                    freshResourceManager.restock(freshResource, additionalUnits);
                    resourceDAO.update(connection, freshResource);
                    return readSnapshot(connection, localWriteVersion.incrementAndGet());
                });
        applySnapshot(updated);
    }

    /**
     * Creates a student profile.
     *
     * <p>The student is saved and enrolled in all current upcoming
     * mandatory events that match the audience, loaded fresh from
     * SQLite inside the write transaction.
     *
     * @param studentId the validated SIT student ID
     * @param fullName the full name of the student
     * @param department the department of the student
     * @param year the academic year of the student
     * @return the created student
     */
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

    /**
     * Creates a staff profile.
     *
     * <p>The staff member is saved and enrolled in all current upcoming
     * mandatory events that match the audience, loaded fresh from
     * SQLite inside the write transaction.
     *
     * @param staffId the validated SIT staff ID
     * @param fullName the full name of the staff member
     * @param role the job category of the staff member
     * @return the created staff member
     */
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

    /**
     * Publishes a new event.
     *
     * <p>Room availability is checked against the latest committed
     * state inside a {@code BEGIN IMMEDIATE} transaction, mandatory
     * participants are enrolled and the resource requests are allocated
     * in the same transaction. The caller's event object is refreshed
     * with the committed state afterwards.
     *
     * @param event the event to publish
     * @throws com.sitogether.exception.RoomConflictException when any
     *         room of the event is already booked at that time
     */
    public void publishEvent(Event event) {
        publishEventInternal(freshEventManager -> event);
        syncEventReference(event, findEvent(event.getEventId()));
    }

    /**
     * Publishes a new event whose ID is generated inside the write
     * transaction, so two instances publishing simultaneously never
     * collide on the same ID.
     *
     * @param eventFactory a function that builds the event for a given
     *                     unused event ID
     * @return the committed event as loaded back from the database
     */
    public Event publishNewEvent(Function<String, Event> eventFactory) {
        return publishEventInternal(freshEventManager -> eventFactory.apply(freshEventManager.nextEventId()));
    }

    /**
     * Shared publishing flow: loads the fresh snapshot, resolves rooms
     * and resources, validates every room conflict, publishes (with
     * mandatory enrollment), saves the event and allocates the resource
     * requests - all inside one write transaction.
     *
     * @param eventSupplier a function that builds the event using the
     *                      fresh event manager (and its next ID)
     * @return the committed event as loaded back from the database
     */
    private Event publishEventInternal(Function<EventManager, Event> eventSupplier) {
        final Event[] publishedHolder = new Event[1];
        DatabaseSnapshot updated = database.withWriteTransaction(
                "Could not publish the event in the database",
                connection -> {
                    DatabaseSnapshot fresh = readSnapshot(connection, localWriteVersion.get());
                    RoomManager freshRoomManager = new RoomManager(fresh.rooms, fresh.events);
                    EventManager freshEventManager = new EventManager(
                            fresh.events, fresh.students, fresh.staffMembers, registrationManager);
                    ResourceManager freshResourceManager = new ResourceManager(fresh.resources);

                    Event toPublish = eventSupplier.apply(freshEventManager);
                    resolveEventRooms(fresh, toPublish);

                    // Every room of the event (main + additional) is checked
                    // for conflicts, so a multi-room event cannot double-book.
                    freshRoomManager.validateAvailable(toPublish.getRooms(), toPublish.getDate(),
                            toPublish.getStartTime(), toPublish.getEndTime(), toPublish);

                    // Clear any pre-existing registrations before mandatory enrollment
                    // so re-trying after a rollback cannot create duplicates.
                    toPublish.getRegistrations().clear();
                    freshEventManager.publish(toPublish);
                    eventDAO.insert(connection, toPublish);
                    registrationDAO.saveAllForEvent(connection, toPublish);

                    // Allocate the requested resources against the fresh
                    // inventory. Shortages stay visible on the event (the
                    // request rows are kept even when nothing could be
                    // allocated) and are reported by the form afterwards.
                    allocateEventResources(fresh, connection, freshResourceManager, toPublish);
                    publishedHolder[0] = toPublish;
                    return readSnapshot(connection, localWriteVersion.incrementAndGet());
                });
        applySnapshot(updated);
        Event committed = findEvent(publishedHolder[0].getEventId());
        return committed != null ? committed : publishedHolder[0];
    }

    /**
     * Saves changes to an event's editable details.
     *
     * <p>Everything is validated against the latest committed state:
     * the status (cancelled events cannot be updated), the confirmed
     * count, the combined capacity of all selected rooms and the room
     * schedule conflicts. The priority and the additional rooms of a
     * multi-room arrangement are saved with the event.
     *
     * <p>For the resources, the previous allocations are released and
     * the requests from the form are allocated again inside the same
     * transaction, so the inventory stays consistent even when the
     * resources change.
     *
     * @param event the event with the new values (matched by event ID)
     * @throws com.sitogether.exception.RegistrationException when a
     *         validation rule forbids the update
     * @throws com.sitogether.exception.RoomConflictException when a
     *         selected room is booked at an overlapping time
     */
    public void updateEventDetails(Event event) {
        DatabaseSnapshot updated = database.withWriteTransaction(
                "Could not update the event " + event.getEventId() + " in the database",
                connection -> {
                    DatabaseSnapshot fresh = readSnapshot(connection, localWriteVersion.get());
                    RoomManager freshRoomManager = new RoomManager(fresh.rooms, fresh.events);
                    EventManager freshEventManager = new EventManager(
                            fresh.events, fresh.students, fresh.staffMembers, registrationManager);
                    ResourceManager freshResourceManager = new ResourceManager(fresh.resources);

                    Event existing = freshEventManager.requireEvent(event.getEventId());
                    if (existing.getStatus() == EventStatus.CANCELLED) {
                        throw new RegistrationException(
                                "This event is cancelled. Cancelled events cannot be updated.");
                    }

                    // Remember the resources currently reserved by the event;
                    // their quantities change when the equipment is released.
                    List<Resource> touchedResources = collectTouchedResources(existing);

                    Room targetRoom = findRoomByName(fresh.rooms, event.getRoom().getRoomName());
                    if (targetRoom == null) {
                        targetRoom = event.getRoom();
                    }
                    // Resolve the additional rooms of the form against the
                    // fresh room list, then validate every room of the event.
                    List<Room> resolvedAdditional = resolveRooms(fresh, event.getAdditionalRooms());
                    List<Room> targetRooms = buildRoomList(targetRoom, resolvedAdditional);

                    int combinedCapacity = 0;
                    for (Room room : targetRooms) {
                        combinedCapacity += room.getCapacity();
                    }
                    if (existing.getParticipationType() != ParticipationType.MANDATORY) {
                        if (event.getCapacity() > combinedCapacity) {
                            throw new RegistrationException(
                                    (targetRooms.size() > 1
                                            ? "The selected rooms together only have "
                                            : targetRoom.getRoomName() + " only has ")
                                    + combinedCapacity + " seats. Enter a smaller capacity "
                                    + "or choose another room.");
                        }
                        if (event.getCapacity() < existing.getConfirmedCount()) {
                            throw new RegistrationException("You already have "
                                    + existing.getConfirmedCount()
                                    + " confirmed participants. The capacity cannot be smaller than that.");
                        }
                    }

                    freshRoomManager.validateAvailable(targetRooms, event.getDate(),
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
                    existing.setAdditionalRooms(resolvedAdditional);
                    existing.setGuestSpeaker(event.getGuestSpeaker());
                    existing.setPriority(event.getPriority());

                    // Resources: return the previously allocated equipment
                    // first, then allocate the new requests from the form.
                    freshResourceManager.releaseForEvent(existing);
                    List<ResourceRequest> resolvedRequests =
                            resolveResourceRequests(fresh, event.getResourceRequests());
                    existing.setResourceRequests(resolvedRequests);
                    freshResourceManager.allocateForEvent(existing);
                    touchedResources.addAll(collectTouchedResources(existing));

                    for (Resource resource : touchedResources) {
                        resourceDAO.update(connection, resource);
                    }
                    resourceAllocationDAO.saveAllForEvent(connection, existing);
                    eventDAO.update(connection, existing);
                    return readSnapshot(connection, localWriteVersion.incrementAndGet());
                });
        applySnapshot(updated);
        syncEventReference(event, findEvent(event.getEventId()));
    }

    /**
     * Saves a status change using the event's current status value.
     *
     * @param event the event whose status is saved
     */
    public void changeEventStatus(Event event) {
        changeEventStatus(event, event.getStatus());
    }

    /**
     * Saves a status change (upcoming, completed or cancelled) after
     * validating against the latest committed state inside a write
     * transaction.
     *
     * <p>Cancelling or completing an event releases its reusable
     * equipment back into the inventory (professor's comment 1);
     * consumable material stays deducted. Re-activating a cancelled
     * event re-checks every room of the event but never re-allocates
     * resources automatically - the coordinator can re-request them
     * through the event form.
     *
     * @param event the event whose status changes (matched by event ID)
     * @param newStatus the new status
     * @throws com.sitogether.exception.RoomConflictException when an
     *         event is re-activated but one of its rooms is meanwhile
     *         booked at an overlapping time
     */
    public void changeEventStatus(Event event, EventStatus newStatus) {
        DatabaseSnapshot updated = database.withWriteTransaction(
                "Could not update the status of event " + event.getEventId(),
                connection -> {
                    DatabaseSnapshot fresh = readSnapshot(connection, localWriteVersion.get());
                    RoomManager freshRoomManager = new RoomManager(fresh.rooms, fresh.events);
                    EventManager freshEventManager = new EventManager(
                            fresh.events, fresh.students, fresh.staffMembers, registrationManager);
                    ResourceManager freshResourceManager = new ResourceManager(fresh.resources);

                    Event existing = freshEventManager.requireEvent(event.getEventId());
                    if (newStatus == EventStatus.UPCOMING) {
                        // All rooms of the event (main + additional) must be free.
                        freshRoomManager.validateAvailable(existing.getRooms(), existing.getDate(),
                                existing.getStartTime(), existing.getEndTime(), existing);
                    }
                    boolean eventEnds = (newStatus == EventStatus.CANCELLED
                            || newStatus == EventStatus.COMPLETED)
                            && existing.getStatus() == EventStatus.UPCOMING;
                    existing.setStatus(newStatus);
                    if (eventEnds) {
                        // Return the reusable equipment and mark the
                        // consumable allocations as consumed.
                        freshResourceManager.releaseForEvent(existing);
                        for (Resource resource : collectTouchedResources(existing)) {
                            resourceDAO.update(connection, resource);
                        }
                        resourceAllocationDAO.saveAllForEvent(connection, existing);
                    }
                    eventDAO.update(connection, existing);
                    return readSnapshot(connection, localWriteVersion.incrementAndGet());
                });
        applySnapshot(updated);
        syncEventReference(event, findEvent(event.getEventId()));
    }

    /**
     * Registers a participant for an optional event.
     *
     * <p>The registration rules are applied against the latest
     * committed state inside a {@code BEGIN IMMEDIATE} write
     * transaction, so the participant gets the last free seat or a
     * waitlist position even when another instance registers at the
     * same moment.
     *
     * @param event the optional event to register for
     * @param participant the student or staff member that registers
     * @return a confirmation or waitlist message for the GUI
     * @throws com.sitogether.exception.RegistrationException when a
     *         registration rule forbids the registration
     * @throws com.sitogether.exception.EventNotFoundException when the
     *         event no longer exists
     */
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

    /**
     * Cancels a participant's place or waitlist position.
     *
     * <p>The cancellation runs against the latest committed state
     * inside a {@code BEGIN IMMEDIATE} write transaction. If a
     * confirmed participant cancels, the first waitlisted participant
     * is promoted atomically in the same transaction.
     *
     * @param event the optional event to cancel from
     * @param participant the student or staff member that cancels
     * @return a confirmation message for the GUI
     * @throws com.sitogether.exception.RegistrationException for a
     *         mandatory event or when there is no active place
     * @throws com.sitogether.exception.EventNotFoundException when the
     *         event no longer exists
     */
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

    /**
     * Records attendance for one confirmed registration.
     *
     * <p>Only the attendance column of that one registration is
     * updated, so concurrent registration or waitlist changes from
     * other instances are never overwritten.
     *
     * @param registration the confirmed registration of the participant
     * @param event the event the participant attended
     * @param status the attendance status to record
     * @throws com.sitogether.exception.RegistrationException when the
     *         event is cancelled or the participant no longer has a
     *         confirmed place
     */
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

    /**
     * Closes the shared database connection. Called when the
     * application window closes.
     */
    public void closeDatabase() {
        database.close();
    }

    // ---------- helpers ----------

    /**
     * Finds a room with the exact name inside the given list.
     *
     * @param roomList the rooms to search
     * @param roomName the exact room name to find
     * @return the matching room, or {@code null} when none matches
     */
    private Room findRoomByName(List<Room> roomList, String roomName) {
        for (Room room : roomList) {
            if (room.getRoomName().equals(roomName)) {
                return room;
            }
        }
        return null;
    }

    /**
     * Finds the participant object of the fresh snapshot matching the
     * given participant by ID (student first, then staff).
     *
     * @param freshEventManager the manager built on the fresh snapshot
     * @param fallback the participant object held by the caller
     * @return the fresh participant object, or the fallback when the
     *         profile no longer exists
     */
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

    /**
     * Copies the freshly committed database state back onto a
     * caller-held event reference (unless it is already the exact same
     * instance), so a screen that kept working with its own object sees
     * the saved values, rooms, priority, registrations and resources.
     *
     * @param target the caller's event object to refresh
     * @param committed the committed event from the fresh snapshot
     */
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
        target.setPriority(committed.getPriority());
        target.setAdditionalRooms(committed.getAdditionalRooms());
        target.getRegistrations().clear();
        target.getRegistrations().addAll(committed.getRegistrations());
        target.setResourceRequests(committed.getResourceRequests());
    }

    // ---------- helpers for rooms and resources in write transactions ----------

    /**
     * Replaces the room references of an event with the shared
     * {@link com.sitogether.model.Room} objects of the fresh snapshot,
     * so conflict checks work on the same objects the rest of the
     * transaction uses (same pattern as the rooms in
     * {@code readSnapshot}).
     *
     * @param fresh the fresh snapshot of the current transaction
     * @param event the event whose main and additional rooms are resolved
     */
    private void resolveEventRooms(DatabaseSnapshot fresh, Event event) {
        Room freshRoom = findRoomByName(fresh.rooms, event.getRoom().getRoomName());
        if (freshRoom != null) {
            event.setRoom(freshRoom);
        }
        List<Room> freshAdditional = resolveRooms(fresh, event.getAdditionalRooms());
        event.setAdditionalRooms(freshAdditional);
    }

    /**
     * Maps each requested room to the room with the same name in the
     * fresh snapshot list. Unknown rooms are skipped (the caller
     * validates every resolved room afterwards).
     *
     * @param fresh the fresh snapshot of the current transaction
     * @param requestedRooms the rooms selected in the form
     * @return the matching fresh room objects, in the same order
     */
    private List<Room> resolveRooms(DatabaseSnapshot fresh, List<Room> requestedRooms) {
        List<Room> resolved = new ArrayList<>();
        if (requestedRooms == null) return resolved;
        for (Room requested : requestedRooms) {
            if (requested == null) continue;
            Room freshRoom = findRoomByName(fresh.rooms, requested.getRoomName());
            if (freshRoom != null) {
                resolved.add(freshRoom);
            }
        }
        return resolved;
    }

    /**
     * Builds one room list with the main room first and the additional
     * rooms after it, skipping a duplicate of the main room.
     *
     * @param mainRoom the main room of the event
     * @param additionalRooms the additional rooms of the arrangement
     * @return the combined list used for the conflict checks
     */
    private List<Room> buildRoomList(Room mainRoom, List<Room> additionalRooms) {
        List<Room> all = new ArrayList<>();
        all.add(mainRoom);
        for (Room additional : additionalRooms) {
            if (!additional.getRoomName().equals(mainRoom.getRoomName())) {
                all.add(additional);
            }
        }
        return all;
    }

    /**
     * Finds the resource from the fresh snapshot matching the given
     * template by database ID (or by name for not-yet-saved resources).
     *
     * @param freshResources the inventory of the current transaction
     * @param template the resource selected in the form
     * @return the matching fresh resource, or {@code null} when it no
     *         longer exists
     */
    private Resource findFreshResource(List<Resource> freshResources, Resource template) {
        for (Resource freshResource : freshResources) {
            if (template.getResourceId() > 0
                    ? freshResource.getResourceId() == template.getResourceId()
                    : freshResource.getName().equalsIgnoreCase(template.getName())) {
                return freshResource;
            }
        }
        return null;
    }

    /**
     * Maps each resource request to the matching {@link
     * com.sitogether.model.Resource} object of the fresh snapshot
     * inventory.
     *
     * <p>A request whose resource is unknown (it was removed from the
     * database between form input and save) fails with a clear message
     * instead of allocating against stale data.
     *
     * @param fresh the fresh snapshot of the current transaction
     * @param requests the requests built by the form
     * @return the resolved requests in the same order
     * @throws com.sitogether.exception.RegistrationException when a
     *         requested resource no longer exists
     */
    private List<ResourceRequest> resolveResourceRequests(DatabaseSnapshot fresh,
                                                          List<ResourceRequest> requests) {
        List<ResourceRequest> resolved = new ArrayList<>();
        if (requests == null) return resolved;
        for (ResourceRequest request : requests) {
            Resource freshResource = findFreshResource(fresh.resources, request.getResource());
            if (freshResource == null) {
                throw new RegistrationException("The resource "
                        + request.getResource().getName()
                        + " is not in the inventory anymore. Please remove the request and try again.");
            }
            ResourceRequest resolvedRequest = new ResourceRequest(null, freshResource,
                    request.getRequestedQuantity());
            resolved.add(resolvedRequest);
        }
        return resolved;
    }

    /**
     * Allocates the resource requests of the event against the fresh
     * inventory and persists the changed quantities plus the requests
     * and allocations. Runs inside the caller's write transaction.
     *
     * @param fresh the fresh snapshot of the current transaction
     * @param connection the connection of the caller's transaction
     * @param freshResourceManager the resource manager built on the
     *                             fresh inventory
     * @param event the event whose requests are allocated
     * @throws SQLException when persisting the changed quantities fails
     */
    private void allocateEventResources(DatabaseSnapshot fresh, Connection connection,
                                        ResourceManager freshResourceManager, Event event)
            throws SQLException {
        if (event.getResourceRequests().isEmpty()) {
            return; // no resource requests, nothing to do
        }
        List<ResourceRequest> resolvedRequests =
                resolveResourceRequests(fresh, event.getResourceRequests());
        for (ResourceRequest request : resolvedRequests) {
            request.setEventId(event.getEventId());
        }
        event.setResourceRequests(resolvedRequests);
        freshResourceManager.allocateForEvent(event);
        for (Resource resource : collectTouchedResources(event)) {
            resourceDAO.update(connection, resource);
        }
        resourceAllocationDAO.saveAllForEvent(connection, event);
    }

    /**
     * Collects all resources referenced by the event's allocations (any
     * status), without duplicates.
     *
     * <p>These are exactly the resources whose available quantity can
     * change when the allocations are created, released or marked
     * consumed, and therefore the ones that must be persisted.
     *
     * @param event the event whose allocations are inspected
     * @return the resources touched by the allocations
     */
    private List<Resource> collectTouchedResources(Event event) {
        Set<Resource> touched = new LinkedHashSet<>();
        for (ResourceRequest request : event.getResourceRequests()) {
            if (request.getAllocation() != null) {
                touched.add(request.getAllocation().getResource());
            }
        }
        return new ArrayList<>(touched);
    }
}

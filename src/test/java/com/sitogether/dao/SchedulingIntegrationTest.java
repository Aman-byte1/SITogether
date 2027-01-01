package com.sitogether.dao;

import com.sitogether.app.AppContext;
import com.sitogether.enums.EventPriority;
import com.sitogether.enums.EventScope;
import com.sitogether.enums.EventStatus;
import com.sitogether.enums.ParticipationType;
import com.sitogether.enums.ResourceCategory;
import com.sitogether.exception.RoomConflictException;
import com.sitogether.model.Event;
import com.sitogether.model.Resource;
import com.sitogether.model.Room;
import com.sitogether.model.Workshop;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Integration test for the priority scheduling persistence and the
 * database migration (professor's comment 2). Uses a temporary test
 * database ({@code @TempDir}), NEVER the application's own {@code
 * sitogether.db} file.
 *
 * <p>The migration test builds an "old" database exactly in the schema
 * that existed before the priority and resource features were added,
 * and then opens it with the new code: the new tables and the priority
 * column must be added without touching the existing rows.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SchedulingIntegrationTest {

    @TempDir
    static Path tempDir;

    @BeforeAll
    static void pointTestsToTheirOwnDatabase() {
        System.setProperty("sitogether.db",
                tempDir.resolve("scheduling-test.db").toString());
    }

    @AfterAll
    static void releaseDatabase() {
        DatabaseConnection.getInstance().close();
        System.clearProperty("sitogether.db");
    }

    private static AppContext restart() {
        DatabaseConnection.getInstance().close();
        return new AppContext();
    }

    private static Room findRoom(AppContext app, String roomName) {
        for (Room room : app.getRooms()) {
            if (room.getRoomName().equals(roomName)) return room;
        }
        return null;
    }

    private static Event publishEvent(AppContext app, String id, String title,
                                      int capacity, Room room, LocalDate date) {
        Event event = new Workshop(id, title, "Created by SchedulingIntegrationTest",
                date, LocalTime.of(14, 0), LocalTime.of(16, 0), capacity,
                ParticipationType.OPTIONAL, EventScope.ALL_STUDENTS, "", 0,
                new ArrayList<>(), room, null);
        app.publishEvent(event);
        return app.findEvent(id);
    }

    // ---------- run 1: migration of an old database ----------

    @Test
    @Order(1)
    @DisplayName("An old database without the priority column is migrated without losing data")
    void oldDatabaseIsMigratedWithoutDataLoss() throws Exception {
        Path legacyPath = tempDir.resolve("legacy-schema.db");

        // Build the OLD schema by hand: the events table has 19 columns and
        // NO priority column, and the new tables do not exist at all.
        try (Connection connection = DriverManager.getConnection(
                "jdbc:sqlite:" + legacyPath.toAbsolutePath());
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE students (student_id TEXT PRIMARY KEY, "
                    + "full_name TEXT NOT NULL, department TEXT NOT NULL, year INTEGER NOT NULL)");
            statement.execute("CREATE TABLE staff (staff_id TEXT PRIMARY KEY, "
                    + "full_name TEXT NOT NULL, role TEXT NOT NULL)");
            statement.execute("CREATE TABLE rooms (room_name TEXT PRIMARY KEY, "
                    + "capacity INTEGER NOT NULL, room_type TEXT NOT NULL)");
            statement.execute("CREATE TABLE events (event_id TEXT PRIMARY KEY, "
                    + "event_type TEXT NOT NULL, title TEXT NOT NULL, description TEXT NOT NULL, "
                    + "date TEXT NOT NULL, start_time TEXT NOT NULL, end_time TEXT NOT NULL, "
                    + "capacity INTEGER NOT NULL, participation TEXT NOT NULL, scope TEXT NOT NULL, "
                    + "target_department TEXT, target_year INTEGER, target_staff_roles TEXT, "
                    + "room_name TEXT NOT NULL, speaker_name TEXT, speaker_org TEXT, "
                    + "speaker_topic TEXT, speaker_contact TEXT, status TEXT NOT NULL)");
            statement.execute("CREATE TABLE registrations (reg_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + "event_id TEXT NOT NULL, participant_id TEXT NOT NULL, "
                    + "status TEXT NOT NULL, attendance TEXT NOT NULL)");

            statement.execute("INSERT INTO rooms VALUES ('Lecture Hall 1', 500, 'LECTURE_HALL')");
            statement.execute("INSERT INTO events VALUES ('E1', 'Seminar', 'Legacy Orientation', "
                    + "'An event created with the old version', '2027-06-01', '10:00', '12:00', "
                    + "100, 'OPTIONAL', 'ALL_STUDENTS', '', 0, '', 'Lecture Hall 1', "
                    + "NULL, NULL, NULL, NULL, 'UPCOMING')");
            statement.execute("INSERT INTO students VALUES ('SIT-ST-2029-00145', 'Abel Bekele', 'AI', 2)");
            statement.execute("INSERT INTO registrations (event_id, participant_id, status, attendance) "
                    + "VALUES ('E1', 'SIT-ST-2029-00145', 'CONFIRMED', 'NOT_RECORDED')");
        }

        // Opening the old file with the new code must migrate it in place.
        DatabaseConnection database = DatabaseConnection.openFile(legacyPath.toAbsolutePath());
        AppContext app = new AppContext(database, false);

        // The old rows are intact and usable.
        assertEquals(1, app.getRooms().size(), "the campus room survived the migration");
        assertEquals(1, app.getEvents().size(), "the event survived the migration");
        Event legacy = app.findEvent("E1");
        assertNotNull(legacy);
        assertEquals("Legacy Orientation", legacy.getTitle());
        assertEquals(100, legacy.getCapacity());
        assertEquals("Seminar", legacy.getEventType());
        assertEquals(EventStatus.UPCOMING, legacy.getStatus());
        assertEquals(1, legacy.getConfirmedCount(), "the registration survived the migration");
        // The migrated event gets the default priority.
        assertEquals(EventPriority.NORMAL, legacy.getPriority(),
                "a migrated event defaults to NORMAL priority");
        assertTrue(legacy.getRoom().getRoomName().equals("Lecture Hall 1"));

        // The new tables exist and work (proven by using them right away).
        Resource resource = app.addResource("Migration Probe", ResourceCategory.EQUIPMENT, "", 3);
        assertNotNull(resource);
        assertTrue(resource.getResourceId() > 0);

        database.close();
    }

    @Test
    @Order(2)
    @DisplayName("The migrated old database keeps working after a restart")
    void migratedDatabaseSurvivesRestart() {
        // Open the migrated file again: the second run must not re-alter it.
        DatabaseConnection database = DatabaseConnection.openFile(
                tempDir.resolve("legacy-schema.db").toAbsolutePath());
        AppContext app = new AppContext(database, false);

        assertEquals(1, app.getEvents().size());
        assertEquals(EventPriority.NORMAL, app.findEvent("E1").getPriority(),
                "the priority default was persisted, not recomputed");
        assertEquals(3, app.getResources().get(0).getTotalQuantity(),
                "the resource written after the migration survived");
        database.close();
    }

    // ---------- run 2: the standard (new) database ----------

    @Test
    @Order(3)
    @DisplayName("The event priority is saved and loaded")
    void priorityPersists() {
        AppContext app = new AppContext();
        LocalDate date = LocalDate.now().plusDays(40);
        Room room = findRoom(app, "Lecture Hall 1");
        Event event = publishEvent(app, "E5", "High Priority Ceremony", 100, room, date);
        app.updateEventDetails(withPriority(app.findEvent("E5"), EventPriority.HIGH));

        assertEquals(EventPriority.HIGH, app.findEvent("E5").getPriority());

        AppContext reloaded = restart();
        assertEquals(EventPriority.HIGH, reloaded.findEvent("E5").getPriority(),
                "the priority survived the restart");
    }

    @Test
    @Order(4)
    @DisplayName("A multi-room event reserves every room and blocks conflicts on all of them")
    void multiRoomEventPersistsAndBlocksAllRooms() {
        AppContext app = new AppContext();
        Event event = app.findEvent("E5");
        Room hall = findRoom(app, "Lecture Hall 1");   // main room of E5
        Room secondHall = findRoom(app, "Lecture Hall 2"); // becomes additional

        List<Room> additional = new ArrayList<>();
        additional.add(secondHall);
        event.setAdditionalRooms(additional);
        app.updateEventDetails(event);

        // Both rooms are blocked for an overlapping event.
        AppContext reloaded = restart();
        Event saved = reloaded.findEvent("E5");
        assertEquals(2, saved.getRooms().size(), "main + additional room were persisted");
        assertTrue(saved.getRooms().stream()
                        .anyMatch(room -> room.getRoomName().equals("Lecture Hall 2")),
                "the additional room was loaded from the event_rooms table");
        assertEquals(1000, saved.getTotalRoomCapacity(), "500 + 500 combined seats");

        LocalDate bookedDate = saved.getDate();
        Room freeRoom = findRoom(reloaded, "Classroom 001");
        Event intruder = new Workshop("E6", "Intruder", "should fail", bookedDate,
                LocalTime.of(15, 0), LocalTime.of(16, 0), 2,
                ParticipationType.OPTIONAL, EventScope.ALL_STUDENTS, "", 0,
                new ArrayList<>(), freeRoom, null);
        // Try to reserve the additional room as the intruder's additional room.
        List<Room> intruderAdditional = new ArrayList<>();
        intruderAdditional.add(secondHall);
        intruder.setAdditionalRooms(intruderAdditional);
        assertThrows(RoomConflictException.class, () -> reloaded.publishEvent(intruder),
                "the additional room of E5 is protected like a main room");
    }

    @Test
    @Order(5)
    @DisplayName("Cancelling a multi-room event frees all of its rooms")
    void cancellingFreesAllRooms() {
        AppContext app = new AppContext();
        Event event = app.findEvent("E5");

        app.changeEventStatus(event, EventStatus.CANCELLED);

        AppContext reloaded = restart();
        LocalDate bookedDate = LocalDate.now().plusDays(40);
        // Both halls are free again at the former E5 slot.
        List<Room> recommended = reloaded.getRoomManager().recommendRooms(
                bookedDate, LocalTime.of(14, 0), LocalTime.of(16, 0), 100, null);
        assertTrue(recommended.stream().anyMatch(room -> room.getRoomName().equals("Lecture Hall 1")),
                "the main room is free again");
        assertTrue(recommended.stream().anyMatch(room -> room.getRoomName().equals("Lecture Hall 2")),
                "the additional room is free again");
    }

    // Helper that returns the event with a new priority (the object the
    // form would hand over to updateEventDetails).
    private static Event withPriority(Event source, EventPriority priority) {
        source.setPriority(priority);
        return source;
    }
}

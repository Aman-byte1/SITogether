package com.sitogether.dao;

import com.sitogether.app.AppContext;
import com.sitogether.enums.AttendanceStatus;
import com.sitogether.enums.EventScope;
import com.sitogether.enums.EventStatus;
import com.sitogether.enums.ParticipationType;
import com.sitogether.enums.RegistrationStatus;
import com.sitogether.enums.StaffRole;
import com.sitogether.exception.DatabaseException;
import com.sitogether.model.Event;
import com.sitogether.model.GuestSpeaker;
import com.sitogether.model.Registration;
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
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Integration test for the SQLite persistence layer (concept 3: JUnit,
// concept 2: DatabaseException). This test class REPLACES the old
// standalone SmokeTest program and runs automatically with "mvn test".
//
// It uses a temporary test database (JUnit @TempDir), NEVER the
// application's own sitogether.db file: the system property sitogether.db
// is pointed to the temp folder before the first connection is opened.
//
// "Restarting the application" is simulated the same way the real
// application does it: the database connection is closed and a new
// AppContext loads everything from the same file again.
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class DatabaseIntegrationTest {

    @TempDir
    static Path tempDir;

    @BeforeAll
    static void pointTestsToTheirOwnDatabase() {
        // Must happen BEFORE the first DatabaseConnection.getInstance() call.
        System.setProperty("sitogether.db",
                tempDir.resolve("integration-test.db").toString());
    }

    @AfterAll
    static void releaseDatabase() {
        DatabaseConnection.getInstance().close();
        System.clearProperty("sitogether.db");
    }

    // Simulates closing the application window and starting it again.
    private static AppContext restart() {
        DatabaseConnection.getInstance().close();
        return new AppContext();
    }

    private static Event futureEvent(AppContext app, String id, String title, int capacity) {
        LocalDate date = LocalDate.now().plusDays(20);
        Room room = app.getRoomManager().recommendRooms(date,
                LocalTime.of(9, 0), LocalTime.of(11, 0), capacity, null).get(0);
        return new Workshop(id, title, "Created by DatabaseIntegrationTest", date,
                LocalTime.of(9, 0), LocalTime.of(11, 0), capacity,
                ParticipationType.OPTIONAL, EventScope.ALL_STUDENTS, "", 0,
                new ArrayList<>(), room, null);
    }

    // ---------- run 1: fresh database, seeding, event creation ----------

    @Test
    @Order(1)
    @DisplayName("A fresh database is created and filled with the sample data")
    void freshDatabaseIsSeeded() {
        AppContext app = new AppContext();

        assertEquals(4, app.getStudents().size());
        assertEquals(6, app.getStaffMembers().size());
        assertEquals(28, app.getRooms().size());
        assertEquals(4, app.getEvents().size());

        Event e1 = app.findEvent("E1");
        Event e4 = app.findEvent("E4");
        assertNotNull(e1);
        assertNotNull(e4);
        assertEquals(ParticipationType.MANDATORY, e1.getParticipationType());
        assertEquals("Seminar", e1.getEventType());
        assertEquals(4, e1.getConfirmedCount(), "E1 auto-enrolled all students");
        assertEquals(10, e4.getConfirmedCount(), "E4 enrolled students and staff");

        // The sample events are dated in the future (relative to today).
        assertTrue(e1.getDate().isAfter(LocalDate.now()));
        assertTrue(e4.getDate().isAfter(LocalDate.now()));
    }

    @Test
    @Order(2)
    @DisplayName("A published event with guest speaker survives a restart")
    void eventRoundTripSurvivesRestart() {
        AppContext app = new AppContext();

        Event created = futureEvent(app, "E5", "Persistence Test Workshop", 2);
        created.setGuestSpeaker(new GuestSpeaker("Dr. Test Speaker", "Test University",
                "Testing Databases", "speaker@test.edu"));
        app.publishEvent(created);

        AppContext reloaded = restart();
        Event saved = reloaded.findEvent("E5");

        assertNotNull(saved, "the event exists after the restart");
        assertEquals("Persistence Test Workshop", saved.getTitle());
        assertEquals(2, saved.getCapacity());
        assertEquals("Workshop", saved.getEventType());
        assertEquals(EventStatus.UPCOMING, saved.getStatus());
        assertEquals(created.getDate(), saved.getDate());
        assertNotNull(saved.getGuestSpeaker());
        assertEquals("Dr. Test Speaker", saved.getGuestSpeaker().getName());
        assertEquals("speaker@test.edu", saved.getGuestSpeaker().getContact());
        // Events are reconnected to the SHARED room objects after loading.
        Room sharedRoom = reloaded.getRooms().stream()
                .filter(r -> r.getRoomName().equals(saved.getRoom().getRoomName()))
                .findFirst().orElseThrow();
        assertTrue(saved.getRoom() == sharedRoom,
                "the reloaded event uses the same Room object as the rest of the application");
    }

    @Test
    @Order(3)
    @DisplayName("Registrations and the FIFO waitlist order survive a restart")
    void registrationsAndWaitlistPersist() {
        AppContext app = new AppContext();
        Event event = app.findEvent("E5");
        assertNotNull(event);
        assertEquals(2, event.getCapacity());

        app.registerForEvent(event, app.findStudent("SIT-ST-2029-00088")); // Sara
        app.registerForEvent(event, app.findStudent("SIT-ST-2030-00025")); // Mekdes
        String waitlistMessage = app.registerForEvent(event, app.findStudent("SIT-ST-2029-00145")); // Abel

        assertTrue(waitlistMessage.contains("waitlist"), "the event is full");
        assertEquals(1, event.getWaitlistPosition("SIT-ST-2029-00145"));

        AppContext reloaded = restart();
        Event saved = reloaded.findEvent("E5");

        Registration saraReg = saved.findRegistration("SIT-ST-2029-00088");
        Registration mekdesReg = saved.findRegistration("SIT-ST-2030-00025");
        Registration abelReg = saved.findRegistration("SIT-ST-2029-00145");
        assertNotNull(saraReg);
        assertNotNull(mekdesReg);
        assertNotNull(abelReg);
        assertEquals(RegistrationStatus.CONFIRMED, saraReg.getStatus());
        assertEquals(RegistrationStatus.CONFIRMED, mekdesReg.getStatus());
        assertEquals(RegistrationStatus.WAITLISTED, abelReg.getStatus());
        assertEquals(1, saved.getWaitlistPosition("SIT-ST-2029-00145"),
                "the FIFO waitlist order is kept after the restart");
    }

    @Test
    @Order(4)
    @DisplayName("Duplicate registration is refused and stays refused after a restart")
    void duplicateRegistrationIsRefused() {
        AppContext app = new AppContext();
        Event event = app.findEvent("E5");
        var sara = app.findStudent("SIT-ST-2029-00088");

        com.sitogether.exception.RegistrationException exception =
                assertThrowsExactly(com.sitogether.exception.RegistrationException.class,
                        () -> app.registerForEvent(event, sara));
        assertTrue(exception.getMessage().contains("already"));

        // ... also after loading everything from the database again.
        AppContext reloaded = restart();
        Event saved = reloaded.findEvent("E5");
        assertEquals(2, saved.getConfirmedCount(),
                "the refused registration did not change the database");
    }

    @Test
    @Order(5)
    @DisplayName("Attendance records survive a restart")
    void attendancePersists() {
        AppContext app = new AppContext();
        Event e1 = app.findEvent("E1");
        Registration saraInE1 = e1.findRegistration("SIT-ST-2029-00088");
        assertNotNull(saraInE1, "Sara is auto-enrolled in the mandatory seminar E1");

        app.recordAttendance(saraInE1, e1, AttendanceStatus.PRESENT);

        AppContext reloaded = restart();
        Registration reloadedReg = reloaded.findEvent("E1")
                .findRegistration("SIT-ST-2029-00088");
        assertEquals(AttendanceStatus.PRESENT, reloadedReg.getAttendanceStatus());
    }

    @Test
    @Order(6)
    @DisplayName("A cancelled confirmed place promotes the next waitlisted participant; the promotion persists")
    void cancellationAndPromotionPersist() {
        AppContext app = new AppContext();
        Event event = app.findEvent("E5");
        var sara = app.findStudent("SIT-ST-2029-00088");

        String cancelMessage = app.cancelRegistration(event, sara);
        assertTrue(cancelMessage.contains("promoted"), cancelMessage);

        Event afterCancel = app.findEvent("E5");
        assertEquals(RegistrationStatus.CONFIRMED,
                afterCancel.findRegistration("SIT-ST-2029-00145").getStatus(),
                "Abel (waitlist position 1) is promoted");

        AppContext reloaded = restart();
        Event saved = reloaded.findEvent("E5");
        assertEquals(RegistrationStatus.CONFIRMED,
                saved.findRegistration("SIT-ST-2029-00145").getStatus());
        assertNull(saved.findRegistration("SIT-ST-2029-00088"),
                "Sara has no active place anymore");
        assertEquals(2, saved.getConfirmedCount());
    }

    @Test
    @Order(7)
    @DisplayName("Room conflict rules still work after a restart")
    void roomConflictsWorkAfterRestart() {
        AppContext reloaded = restart();
        Event e5 = reloaded.findEvent("E5");
        assertNotNull(e5);

        // The booked room must not be recommended for the same time again.
        List<Room> recommended = reloaded.getRoomManager().recommendRooms(
                e5.getDate(), e5.getStartTime(), e5.getEndTime(), 2, null);
        for (Room room : recommended) {
            assertFalse(room.getRoomName().equals(e5.getRoom().getRoomName()),
                    "the booked room is excluded from the recommendations");
        }

        // And the room is really reported as unavailable for the booked slot.
        assertFalse(reloaded.getRoomManager().isAvailable(e5.getRoom(),
                e5.getDate(), e5.getStartTime(), e5.getEndTime(), null));
    }

    @Test
    @Order(8)
    @DisplayName("New profiles are enrolled in upcoming mandatory events and persisted")
    void newParticipantEnrollmentPersists() {
        AppContext app = new AppContext();
        app.createStudentProfile("SIT-ST-2031-00777", "Test Student", "EE", 1);
        app.createStaffProfile("SIT-SF-0009", "Integration Test Staff", StaffRole.LIBRARIAN);

        assertEquals(12, app.findEvent("E4").getCapacity(),
                "E4 grows by one for each new eligible participant (student + staff)");

        AppContext reloaded = restart();
        assertEquals(5, reloaded.getStudents().size());
        assertEquals(7, reloaded.getStaffMembers().size());
        assertNotNull(reloaded.findEvent("E4").findRegistration("SIT-ST-2031-00777"));
        assertNotNull(reloaded.findEvent("E4").findRegistration("SIT-SF-0009"));
    }

    // ---------- DatabaseException for a broken database connection ----------

    @Test
    @Order(9)
    @DisplayName("Using a DAO after the database was closed throws DatabaseException")
    void closedDatabaseThrowsDatabaseException() {
        DatabaseConnection database = DatabaseConnection.getInstance();
        StudentDAO dao = new StudentDAO(database);
        database.close();

        com.sitogether.model.Student newStudent =
                new com.sitogether.model.Student("SIT-ST-9999-00001", "Nobody", "AI", 1);

        DatabaseException exception = assertThrowsExactly(DatabaseException.class,
                () -> dao.insert(newStudent));

        assertTrue(exception.getMessage().contains("student"));
        assertTrue(exception.getCause() instanceof java.sql.SQLException,
                "the original SQLException stays visible for debugging");
    }

    // ---------- test database isolation ----------

    @Test
    @Order(10)
    @DisplayName("The tests run against their own temporary database, never the application database")
    void testDatabaseIsIsolated() {
        String usedPath = System.getProperty("sitogether.db");
        assertTrue(usedPath.startsWith(tempDir.toString()),
                "tests must use the @TempDir database, not the project database: " + usedPath);
    }
}

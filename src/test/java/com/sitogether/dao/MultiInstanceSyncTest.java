package com.sitogether.dao;

import com.sitogether.app.AppContext;
import com.sitogether.enums.AttendanceStatus;
import com.sitogether.enums.EventScope;
import com.sitogether.enums.ParticipationType;
import com.sitogether.enums.RegistrationStatus;
import com.sitogether.exception.RegistrationException;
import com.sitogether.exception.RoomConflictException;
import com.sitogether.model.Event;
import com.sitogether.model.Registration;
import com.sitogether.model.Room;
import com.sitogether.model.Student;
import com.sitogether.model.Workshop;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies multi-instance SQLite synchronization, WAL and busy-timeout
 * handling, {@code BEGIN IMMEDIATE} transactional writes, FIFO waitlist
 * ordering, duplicate prevention, and working-directory-independent
 * absolute database paths.
 */
class MultiInstanceSyncTest {

    @TempDir
    Path tempDir;

    private AppContext openInstance(Path dbPath) {
        return new AppContext(DatabaseConnection.openFile(dbPath));
    }

    private Event createFullEvent(AppContext app, String id, int dayOffset, int capacity) {
        LocalDate date = LocalDate.now().plusDays(dayOffset);
        Room room = app.getRoomManager().recommendRooms(
                date, LocalTime.of(10, 0), LocalTime.of(12, 0), capacity, null).get(0);
        return new Workshop(id, "Sync Test Workshop " + id, "Testing multi-instance sync",
                date, LocalTime.of(10, 0), LocalTime.of(12, 0), capacity,
                ParticipationType.OPTIONAL, EventScope.ALL_STUDENTS, "", 0,
                new ArrayList<>(), room, null);
    }

    @Test
    @DisplayName("Database path resolution always produces a normalized absolute path")
    void databasePathIsAbsolute() {
        Path defaultPath = DatabaseConnection.resolveDefaultDatabasePath();
        assertTrue(defaultPath.isAbsolute(), "default DB path must be absolute: " + defaultPath);
        assertEquals("sitogether.db", defaultPath.getFileName().toString());

        String previous = System.getProperty("sitogether.db");
        try {
            System.setProperty("sitogether.db", "relative-subdir/custom.db");
            Path configured = DatabaseConnection.resolveConfiguredDatabasePath();
            assertTrue(configured.isAbsolute(), "configured DB path must be absolute: " + configured);
            assertEquals("custom.db", configured.getFileName().toString());
        } finally {
            if (previous == null) System.clearProperty("sitogether.db");
            else System.setProperty("sitogether.db", previous);
        }
    }

    @Test
    @DisplayName("Student cancellation in Instance A promotes Student B and syncs to Coordinator Instance B")
    void studentCancelPromotesWaitlistedAndSyncsAcrossInstances() {
        Path db = tempDir.resolve("sync-scenario.db");
        AppContext instanceA = openInstance(db);
        AppContext instanceB = openInstance(db);
        try {
            assertEquals(instanceA.getDatabasePath(), instanceB.getDatabasePath());

            Event event = createFullEvent(instanceA, "E5", 15, 1);
            instanceA.publishEvent(event);

            Student studentA = instanceA.findStudent("SIT-ST-2029-00145"); // Abel
            Student studentB = instanceA.findStudent("SIT-ST-2029-00088"); // Sara

            String regAMsg = instanceA.registerForEvent(event, studentA);
            assertTrue(regAMsg.contains("confirmed"), regAMsg);

            String regBMsg = instanceA.registerForEvent(event, studentB);
            assertTrue(regBMsg.contains("waitlist"), regBMsg);

            // Instance B (Coordinator) detects changes and sees A confirmed, B waitlisted.
            assertTrue(instanceB.hasDatabaseChanges());
            assertTrue(instanceB.reloadIfChanged());
            Event coordEvent = instanceB.findEvent("E5");
            assertNotNull(coordEvent);
            assertEquals(RegistrationStatus.CONFIRMED,
                    coordEvent.findRegistration(studentA.getParticipantId()).getStatus());
            assertEquals(RegistrationStatus.WAITLISTED,
                    coordEvent.findRegistration(studentB.getParticipantId()).getStatus());
            assertEquals(1, coordEvent.getWaitlistPosition(studentB.getParticipantId()));

            // When nothing changed, reloadIfChanged skips unnecessary reloading.
            assertFalse(instanceB.hasDatabaseChanges());
            assertFalse(instanceB.reloadIfChanged());

            // Instance A cancels Student A -> Student B is automatically promoted.
            String cancelMsg = instanceA.cancelRegistration(event, studentA);
            assertTrue(cancelMsg.contains("promoted"), cancelMsg);

            // Instance B reloads and sees Student A cancelled and Student B confirmed.
            assertTrue(instanceB.hasDatabaseChanges());
            assertTrue(instanceB.reloadIfChanged());
            Event updatedCoordEvent = instanceB.findEvent("E5");
            assertNull(updatedCoordEvent.findRegistration(studentA.getParticipantId()));
            assertEquals(RegistrationStatus.CONFIRMED,
                    updatedCoordEvent.findRegistration(studentB.getParticipantId()).getStatus());
            assertEquals(1, updatedCoordEvent.getConfirmedCount());
            assertEquals(0, updatedCoordEvent.getWaitlistCount());
        } finally {
            instanceA.closeDatabase();
            instanceB.closeDatabase();
        }

        // Restart both instances and confirm the state persisted.
        AppContext restartedA = openInstance(db);
        AppContext restartedB = openInstance(db);
        try {
            Event eA = restartedA.findEvent("E5");
            Event eB = restartedB.findEvent("E5");
            assertNull(eA.findRegistration("SIT-ST-2029-00145"));
            assertEquals(RegistrationStatus.CONFIRMED,
                    eA.findRegistration("SIT-ST-2029-00088").getStatus());
            assertNull(eB.findRegistration("SIT-ST-2029-00145"));
            assertEquals(RegistrationStatus.CONFIRMED,
                    eB.findRegistration("SIT-ST-2029-00088").getStatus());
        } finally {
            restartedA.closeDatabase();
            restartedB.closeDatabase();
        }
    }

    @Test
    @DisplayName("Stale instance registration reads latest DB state and never overwrites another instance")
    void staleInstanceDoesNotLoseUpdates() {
        Path db = tempDir.resolve("stale-write.db");
        AppContext instanceA = openInstance(db);
        AppContext instanceB = openInstance(db);
        try {
            Event event = createFullEvent(instanceA, "E5", 16, 1);
            instanceA.publishEvent(event);
            instanceB.reloadFromDatabase();

            Event staleEventB = instanceB.findEvent("E5");
            Student studentA = instanceA.findStudent("SIT-ST-2029-00145");
            Student studentB = instanceB.findStudent("SIT-ST-2029-00088");

            // Instance A registers Student A; Instance B does NOT reload first.
            assertTrue(instanceA.registerForEvent(event, studentA).contains("confirmed"));
            assertTrue(instanceB.registerForEvent(staleEventB, studentB).contains("waitlist"));

            // Verify both registrations exist in SQLite and Student A stayed confirmed.
            instanceA.reloadFromDatabase();
            Event finalEvent = instanceA.findEvent("E5");
            assertEquals(1, finalEvent.getConfirmedCount());
            assertEquals(1, finalEvent.getWaitlistCount());
            assertEquals(RegistrationStatus.CONFIRMED,
                    finalEvent.findRegistration(studentA.getParticipantId()).getStatus());
            assertEquals(RegistrationStatus.WAITLISTED,
                    finalEvent.findRegistration(studentB.getParticipantId()).getStatus());
        } finally {
            instanceA.closeDatabase();
            instanceB.closeDatabase();
        }
    }

    @Test
    @DisplayName("Concurrent registration attempts produce exactly one confirmation and zero duplicates")
    void concurrentRegistrationsPreventDuplicateConfirmations() throws Exception {
        Path db = tempDir.resolve("concurrent-reg.db");
        AppContext setup = openInstance(db);
        Event event = createFullEvent(setup, "E5", 17, 1);
        setup.publishEvent(event);
        String[] studentIds = {
                "SIT-ST-2029-00145",
                "SIT-ST-2029-00088",
                "SIT-ST-2030-00025",
                "SIT-ST-2028-00310"
        };
        setup.closeDatabase();

        ExecutorService pool = Executors.newFixedThreadPool(8);
        CountDownLatch startGate = new CountDownLatch(1);
        AtomicInteger confirmedReplies = new AtomicInteger();
        AtomicInteger waitlistedReplies = new AtomicInteger();
        AtomicInteger duplicateRejections = new AtomicInteger();
        List<Future<?>> tasks = new ArrayList<>();

        // Two simultaneous attempts per student (8 concurrent threads on 8 connections).
        for (int i = 0; i < 8; i++) {
            String studentId = studentIds[i % studentIds.length];
            tasks.add(pool.submit(() -> {
                AppContext ctx = openInstance(db);
                try {
                    Student student = ctx.findStudent(studentId);
                    Event ev = ctx.findEvent("E5");
                    startGate.await();
                    String msg = ctx.registerForEvent(ev, student);
                    if (msg.contains("confirmed")) confirmedReplies.incrementAndGet();
                    else if (msg.contains("waitlist")) waitlistedReplies.incrementAndGet();
                } catch (RegistrationException e) {
                    if (e.getMessage().contains("already")) {
                        duplicateRejections.incrementAndGet();
                    } else {
                        throw new RuntimeException(e);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    ctx.closeDatabase();
                }
            }));
        }

        startGate.countDown();
        for (Future<?> f : tasks) {
            f.get(20, TimeUnit.SECONDS);
        }
        pool.shutdownNow();

        assertEquals(1, confirmedReplies.get(), "exactly one confirmation");
        assertEquals(3, waitlistedReplies.get(), "remaining 3 students waitlisted");
        assertEquals(4, duplicateRejections.get(), "all 4 duplicate attempts rejected");

        AppContext verify = openInstance(db);
        try {
            Event saved = verify.findEvent("E5");
            assertEquals(1, saved.getConfirmedCount());
            assertEquals(3, saved.getWaitlistCount());
            assertEquals(4, saved.getRegistrations().size());
        } finally {
            verify.closeDatabase();
        }
    }

    @Test
    @DisplayName("Simultaneous cancel and register preserve FIFO waitlist ordering")
    void simultaneousCancelAndRegisterPreserveFifo() throws Exception {
        Path db = tempDir.resolve("concurrent-cancel-reg.db");
        AppContext setup = openInstance(db);
        Event event = createFullEvent(setup, "E5", 18, 1);
        setup.publishEvent(event);
        setup.registerForEvent(event, setup.findStudent("SIT-ST-2029-00145")); // confirmed (Abel)
        setup.registerForEvent(event, setup.findStudent("SIT-ST-2029-00088")); // waitlisted #1 (Sara)
        setup.registerForEvent(event, setup.findStudent("SIT-ST-2030-00025")); // waitlisted #2 (Mekdes)
        setup.closeDatabase();

        AppContext cancelCtx = openInstance(db);
        AppContext registerCtx = openInstance(db);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch gate = new CountDownLatch(1);
        try {
            Future<?> cancelTask = pool.submit(() -> {
                try {
                    gate.await();
                    cancelCtx.cancelRegistration(
                            cancelCtx.findEvent("E5"),
                            cancelCtx.findStudent("SIT-ST-2029-00145"));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            Future<?> registerTask = pool.submit(() -> {
                try {
                    gate.await();
                    registerCtx.registerForEvent(
                            registerCtx.findEvent("E5"),
                            registerCtx.findStudent("SIT-ST-2028-00310")); // Dawit
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });

            gate.countDown();
            cancelTask.get(20, TimeUnit.SECONDS);
            registerTask.get(20, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
            cancelCtx.closeDatabase();
            registerCtx.closeDatabase();
        }

        AppContext verify = openInstance(db);
        try {
            Event saved = verify.findEvent("E5");
            assertNull(saved.findRegistration("SIT-ST-2029-00145"));
            assertEquals(RegistrationStatus.CONFIRMED,
                    saved.findRegistration("SIT-ST-2029-00088").getStatus(),
                    "Sara (FIFO #1) must be promoted to confirmed");
            assertEquals(RegistrationStatus.WAITLISTED,
                    saved.findRegistration("SIT-ST-2030-00025").getStatus(),
                    "Mekdes stays waitlisted ahead of Dawit");
            assertEquals(1, saved.getWaitlistPosition("SIT-ST-2030-00025"));
            assertEquals(RegistrationStatus.WAITLISTED,
                    saved.findRegistration("SIT-ST-2028-00310").getStatus());
            assertEquals(2, saved.getWaitlistPosition("SIT-ST-2028-00310"));
            assertEquals(1, saved.getConfirmedCount());
            assertEquals(2, saved.getWaitlistCount());
        } finally {
            verify.closeDatabase();
        }
    }

    @Test
    @DisplayName("Recording attendance never overwrites concurrent registrations from another instance")
    void attendanceUpdatePreservesConcurrentRegistrations() {
        Path db = tempDir.resolve("attendance-sync.db");
        AppContext coord = openInstance(db);
        AppContext student = openInstance(db);
        try {
            Event event = createFullEvent(coord, "E5", 19, 1);
            coord.publishEvent(event);
            Student abel = coord.findStudent("SIT-ST-2029-00145");
            coord.registerForEvent(event, abel);
            Registration abelReg = coord.findEvent("E5").findRegistration(abel.getParticipantId());

            // Student instance registers Sara onto the waitlist concurrently.
            student.reloadFromDatabase();
            Student sara = student.findStudent("SIT-ST-2029-00088");
            assertTrue(student.registerForEvent(student.findEvent("E5"), sara).contains("waitlist"));

            // Coordinator records attendance WITHOUT reloading first.
            coord.recordAttendance(abelReg, coord.findEvent("E5"), AttendanceStatus.PRESENT);

            // Both the attendance mark AND Sara's waitlist entry must be preserved.
            Event latest = coord.findEvent("E5");
            assertEquals(AttendanceStatus.PRESENT,
                    latest.findRegistration(abel.getParticipantId()).getAttendanceStatus());
            assertEquals(RegistrationStatus.WAITLISTED,
                    latest.findRegistration(sara.getParticipantId()).getStatus());
        } finally {
            coord.closeDatabase();
            student.closeDatabase();
        }
    }

    @Test
    @DisplayName("Simultaneous publishNewEvent calls generate distinct IDs and detect room conflicts")
    void concurrentPublishGeneratesDistinctIdsAndGuardsRooms() throws Exception {
        Path db = tempDir.resolve("concurrent-publish.db");
        AppContext instanceA = openInstance(db);
        AppContext instanceB = openInstance(db);
        try {
            LocalDate date = LocalDate.now().plusDays(25);
            List<Room> rooms = instanceA.getRoomManager().recommendRooms(
                    date, LocalTime.of(14, 0), LocalTime.of(15, 0), 10, null);
            Room room1 = rooms.get(0);
            Room room2 = rooms.get(1);

            ExecutorService pool = Executors.newFixedThreadPool(2);
            CountDownLatch gate = new CountDownLatch(1);
            Future<Event> f1 = pool.submit(() -> {
                gate.await();
                return instanceA.publishNewEvent(id -> new Workshop(
                        id, "Event A", "Desc A", date,
                        LocalTime.of(14, 0), LocalTime.of(15, 0), 10,
                        ParticipationType.OPTIONAL, EventScope.ALL_STUDENTS, "", 0,
                        new ArrayList<>(), room1, null));
            });
            Future<Event> f2 = pool.submit(() -> {
                gate.await();
                return instanceB.publishNewEvent(id -> new Workshop(
                        id, "Event B", "Desc B", date,
                        LocalTime.of(14, 0), LocalTime.of(15, 0), 10,
                        ParticipationType.OPTIONAL, EventScope.ALL_STUDENTS, "", 0,
                        new ArrayList<>(), room2, null));
            });
            gate.countDown();
            Event e1 = f1.get(20, TimeUnit.SECONDS);
            Event e2 = f2.get(20, TimeUnit.SECONDS);
            pool.shutdownNow();

            assertNotEquals(e1.getEventId(), e2.getEventId(), "generated event IDs must not collide");

            // Now try booking room1 at the same overlapping time from instanceB -> rejected.
            assertThrows(RoomConflictException.class, () ->
                    instanceB.publishNewEvent(id -> new Workshop(
                            id, "Conflicting", "Desc", date,
                            LocalTime.of(14, 30), LocalTime.of(15, 30), 10,
                            ParticipationType.OPTIONAL, EventScope.ALL_STUDENTS, "", 0,
                            new ArrayList<>(), room1, null)));
        } finally {
            instanceA.closeDatabase();
            instanceB.closeDatabase();
        }
    }

    @Test
    @DisplayName("Database unique index rejects duplicate active registrations while allowing re-registration")
    void partialUniqueIndexEnforcesNoDuplicateActiveRegistrations() {
        Path db = tempDir.resolve("unique-index.db");
        DatabaseConnection conn = DatabaseConnection.openFile(db);
        AppContext ctx = new AppContext(conn);
        try {
            Event event = createFullEvent(ctx, "E5", 20, 2);
            ctx.publishEvent(event);
            Student abel = ctx.findStudent("SIT-ST-2029-00145");
            ctx.registerForEvent(event, abel);

            assertThrows(RuntimeException.class, () ->
                    conn.runInWriteTransaction("Insert duplicate", sqlConn -> {
                        try (PreparedStatement ps = sqlConn.prepareStatement(
                                "INSERT INTO registrations (event_id, participant_id, status, attendance) "
                                        + "VALUES (?, ?, 'WAITLISTED', 'NOT_RECORDED')")) {
                            ps.setString(1, "E5");
                            ps.setString(2, abel.getParticipantId());
                            ps.executeUpdate();
                        }
                    }));

            // Cancelling allows re-registration cleanly.
            ctx.cancelRegistration(event, abel);
            assertTrue(ctx.registerForEvent(event, abel).contains("confirmed"));
        } finally {
            conn.close();
        }
    }

    @Test
    @DisplayName("Two separate OS JVM processes synchronize registrations and waitlist promotion via SQLite")
    void twoSeparateJvmProcessesSyncViaSameDatabase() throws Exception {
        Path db = tempDir.resolve("multi-jvm.db");
        AppContext setup = openInstance(db);
        Event event = createFullEvent(setup, "E5", 22, 1);
        setup.publishEvent(event);
        setup.closeDatabase();

        String javaBin = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String classpath = System.getProperty("java.class.path");

        // Process A: Student A registers (confirmed)
        assertEquals(0, runChildAction(javaBin, classpath, db, "register", "SIT-ST-2029-00145"));
        // Process B: Student B registers (waitlisted #1)
        assertEquals(0, runChildAction(javaBin, classpath, db, "register", "SIT-ST-2029-00088"));
        // Process A: Student A cancels -> Student B promoted
        assertEquals(0, runChildAction(javaBin, classpath, db, "cancel", "SIT-ST-2029-00145"));

        // Verify persisted result in a fresh JVM/AppContext.
        AppContext verify = openInstance(db);
        try {
            Event saved = verify.findEvent("E5");
            assertNull(saved.findRegistration("SIT-ST-2029-00145"));
            assertEquals(RegistrationStatus.CONFIRMED,
                    saved.findRegistration("SIT-ST-2029-00088").getStatus());
            assertEquals(1, saved.getConfirmedCount());
            assertEquals(0, saved.getWaitlistCount());
        } finally {
            verify.closeDatabase();
        }
    }

    private int runChildAction(String javaBin, String classpath, Path dbPath,
                               String action, String studentId) throws Exception {
        ProcessBuilder pb = new ProcessBuilder(
                javaBin, "-cp", classpath,
                ChildSyncWorker.class.getName(),
                dbPath.toString(), action, studentId);
        pb.inheritIO();
        Process process = pb.start();
        assertTrue(process.waitFor(30, TimeUnit.SECONDS), "child JVM timed out");
        return process.exitValue();
    }

    // Separate JVM entry point used by twoSeparateJvmProcessesSyncViaSameDatabase.
    /**
     * Standalone child process entry point used by the multi-instance
     * tests: boots an {@link com.sitogether.app.AppContext} against a
     * database file passed as argument and performs a small write, so
     * a second JVM instance can be simulated realistically.
     */
    public static final class ChildSyncWorker {
        /**
         * Runs the child worker: registers for an event or creates a
         * participant (selected by arguments) and exits, so the parent
         * test can observe the change from its own connection.
         *
         * @param args the database path followed by the action to perform
         * @throws Exception when the database work fails
         */
        public static void main(String[] args) {
            Path dbPath = Path.of(args[0]);
            String action = args[1];
            String studentId = args[2];
            AppContext ctx = new AppContext(DatabaseConnection.openFile(dbPath));
            try {
                Event event = ctx.findEvent("E5");
                Student student = ctx.findStudent(studentId);
                if ("register".equals(action)) {
                    ctx.registerForEvent(event, student);
                } else if ("cancel".equals(action)) {
                    ctx.cancelRegistration(event, student);
                } else {
                    throw new IllegalArgumentException("Unknown action: " + action);
                }
            } finally {
                ctx.closeDatabase();
            }
        }
    }
}

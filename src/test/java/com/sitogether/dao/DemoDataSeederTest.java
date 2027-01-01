package com.sitogether.dao;

import com.sitogether.app.AppContext;
import com.sitogether.app.DemoDataSetup;
import com.sitogether.enums.AttendanceStatus;
import com.sitogether.enums.EventScope;
import com.sitogether.enums.ParticipationType;
import com.sitogether.enums.RegistrationStatus;
import com.sitogether.exception.RoomConflictException;
import com.sitogether.model.Event;
import com.sitogether.model.Registration;
import com.sitogether.model.Room;
import com.sitogether.model.Staff;
import com.sitogether.model.Student;
import com.sitogether.model.Workshop;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the realistic presentation dataset of
 * {@link com.sitogether.dao.DemoDataSeeder}: it uses ONLY the existing
 * 28 campus rooms with their original capacities and types, is
 * idempotent, and passes every business rule on the way.
 */
class DemoDataSeederTest {

    @TempDir
    Path tempDir;

    private List<Room> seedOriginalRooms(Path dbPath) {
        DatabaseConnection source = DatabaseConnection.openFile(tempDir.resolve("source-rooms.db"));
        AppContext sampleCtx = new AppContext(source, true);
        List<Room> originalRooms = new ArrayList<>(sampleCtx.getRooms());
        sampleCtx.closeDatabase();

        DatabaseConnection target = DatabaseConnection.openFile(dbPath);
        try {
            RoomDAO roomDAO = new RoomDAO(target);
            target.runInWriteTransaction("Copy original rooms", conn -> {
                for (Room room : originalRooms) {
                    roomDAO.insert(conn, room);
                }
            });
        } finally {
            target.close();
        }
        return originalRooms;
    }

    private AppContext openPresentationDb(Path dbPath) {
        return new AppContext(DatabaseConnection.openFile(dbPath), false);
    }

    @Test
    @DisplayName("Presentation data preserves original rooms, uses realistic names, and passes all scenarios")
    void presentationDataMeetsAllRequirements() {
        Path demoDb = tempDir.resolve("sitogether-demo.db");
        List<Room> originalRooms = seedOriginalRooms(demoDb);
        AppContext ctx = openPresentationDb(demoDb);
        try {
            DemoDataSeeder.SeedSummary summary = DemoDataSeeder.seed(ctx);
            assertEquals(8, summary.getStudentsAdded());
            assertEquals(4, summary.getStaffAdded());
            assertEquals(5, summary.getEventsAdded());
            assertEquals(4, summary.getAttendanceMarked());

            // 2-3. Exact original rooms preserved (no new rooms, no modified capacities/types).
            assertEquals(originalRooms.size(), ctx.getRooms().size());
            for (int i = 0; i < originalRooms.size(); i++) {
                Room expected = originalRooms.get(i);
                Room actual = ctx.getRooms().get(i);
                assertEquals(expected.getRoomName(), actual.getRoomName());
                assertEquals(expected.getCapacity(), actual.getCapacity());
                assertEquals(expected.getRoomType(), actual.getRoomType());
            }

            // 4. Valid IDs, Year 2, and zero placeholder labels anywhere.
            for (Student student : ctx.getStudents()) {
                assertEquals("", Student.findIdProblem(student.getParticipantId()));
                assertEquals(2, student.getYear(), "expected Year 2 for " + student.getFullName());
                assertNoPlaceholderText(student.getFullName());
            }
            for (Staff staff : ctx.getStaffMembers()) {
                assertEquals("", Staff.findIdProblem(staff.getParticipantId()));
                assertNoPlaceholderText(staff.getFullName());
            }
            for (Event event : ctx.getEvents()) {
                assertTrue(event.getDate().isAfter(LocalDate.now()));
                assertNoPlaceholderText(event.getTitle());
                assertNoPlaceholderText(event.getDescription());
                assertTrue(event.getCapacity() <= event.getRoom().getCapacity(),
                        "event capacity must not exceed room capacity");
                if (event.getGuestSpeaker() != null) {
                    assertNoPlaceholderText(event.getGuestSpeaker().getName());
                    assertNoPlaceholderText(event.getGuestSpeaker().getOrganization());
                }
            }

            // 5-7. Java Programming Workshop (E1): full, 2 confirmed, 2 waiting FIFO.
            Event javaWorkshop = ctx.findEvent(DemoDataSeeder.EVENT_JAVA_WORKSHOP_ID);
            assertEquals("Classroom 001", javaWorkshop.getRoom().getRoomName());
            assertEquals(40, javaWorkshop.getRoom().getCapacity());
            assertEquals(2, javaWorkshop.getCapacity());
            assertEquals(2, javaWorkshop.getConfirmedCount());
            assertEquals(0, javaWorkshop.getAvailableSeats());
            assertEquals(2, javaWorkshop.getWaitlistCount());
            assertEquals(RegistrationStatus.CONFIRMED,
                    javaWorkshop.findRegistration(DemoDataSeeder.DAWIT_ID).getStatus());
            assertEquals(RegistrationStatus.CONFIRMED,
                    javaWorkshop.findRegistration(DemoDataSeeder.HANA_ID).getStatus());
            assertEquals(1, javaWorkshop.getWaitlistPosition(DemoDataSeeder.MERON_ID));
            assertEquals(2, javaWorkshop.getWaitlistPosition(DemoDataSeeder.NATNAEL_ID));

            // 8. Artificial Intelligence Seminar (E2): normal registration succeeds.
            Event aiSeminar = ctx.findEvent(DemoDataSeeder.EVENT_AI_SEMINAR_ID);
            assertEquals("Classroom 002", aiSeminar.getRoom().getRoomName());
            assertTrue(aiSeminar.getAvailableSeats() > 0);
            assertTrue(ctx.registerForEvent(aiSeminar,
                    ctx.findStudent(DemoDataSeeder.KIDUS_ID)).contains("confirmed"));

            // 9-10. General Assembly (E3): mandatory enrollment + attendance.
            Event assembly = ctx.findEvent(DemoDataSeeder.EVENT_GENERAL_ASSEMBLY_ID);
            assertEquals(ParticipationType.MANDATORY, assembly.getParticipationType());
            assertEquals("Lecture Hall 1", assembly.getRoom().getRoomName());
            assertEquals(8, assembly.getConfirmedCount());
            assertEquals(AttendanceStatus.PRESENT,
                    assembly.findRegistration(DemoDataSeeder.DAWIT_ID).getAttendanceStatus());
            assertEquals(AttendanceStatus.ABSENT,
                    assembly.findRegistration(DemoDataSeeder.MERON_ID).getAttendanceStatus());
            Registration selamReg = assembly.findRegistration(DemoDataSeeder.SELAMAWIT_ID);
            assertEquals(AttendanceStatus.NOT_RECORDED, selamReg.getAttendanceStatus());
            ctx.recordAttendance(selamReg, assembly, AttendanceStatus.PRESENT);

            // Web Development Workshop (E4): second full event with waitlist.
            Event webWorkshop = ctx.findEvent(DemoDataSeeder.EVENT_WEB_WORKSHOP_ID);
            assertEquals("Classroom 101", webWorkshop.getRoom().getRoomName());
            assertEquals(2, webWorkshop.getCapacity());
            assertEquals(0, webWorkshop.getAvailableSeats());
            assertEquals(1, webWorkshop.getWaitlistCount());

            // Technology and Innovation Talk (E5): students & staff + guest speaker.
            Event talk = ctx.findEvent(DemoDataSeeder.EVENT_INNOVATION_TALK_ID);
            assertEquals("Lecture Hall 2", talk.getRoom().getRoomName());
            assertEquals(EventScope.STUDENTS_AND_STAFF, talk.getEventScope());
            assertNotNull(talk.getGuestSpeaker());

            // 11-12. Room capacity & conflict validation using real existing rooms.
            List<Room> roomsFor50 = ctx.getRoomManager().recommendRooms(
                    javaWorkshop.getDate(), LocalTime.of(14, 0), LocalTime.of(15, 0), 50, null);
            assertEquals(2, roomsFor50.size(), "only Lecture Hall 1 and 2 hold 50+");
            assertTrue(ctx.getRoomManager().recommendRooms(
                    javaWorkshop.getDate(), LocalTime.of(14, 0), LocalTime.of(15, 0), 501, null).isEmpty());

            Room classroom001 = javaWorkshop.getRoom();
            assertFalse(ctx.getRoomManager().isAvailable(
                    classroom001, javaWorkshop.getDate(),
                    LocalTime.of(10, 30), LocalTime.of(11, 30), null));
            assertThrows(RoomConflictException.class, () ->
                    ctx.publishNewEvent(id -> new Workshop(
                            id, "Overlapping Session", "Conflict test",
                            javaWorkshop.getDate(), LocalTime.of(10, 30), LocalTime.of(11, 30),
                            10, ParticipationType.OPTIONAL, EventScope.ALL_STUDENTS, "", 0,
                            new ArrayList<>(), classroom001, null)));

            // Cancelling Dawit promotes Meron; Natnael stays waitlist #1.
            assertTrue(ctx.cancelRegistration(javaWorkshop,
                    ctx.findStudent(DemoDataSeeder.DAWIT_ID)).contains("promoted"));
            Event after = ctx.findEvent(DemoDataSeeder.EVENT_JAVA_WORKSHOP_ID);
            assertNull(after.findRegistration(DemoDataSeeder.DAWIT_ID));
            assertEquals(RegistrationStatus.CONFIRMED,
                    after.findRegistration(DemoDataSeeder.MERON_ID).getStatus());
            assertEquals(1, after.getWaitlistPosition(DemoDataSeeder.NATNAEL_ID));
        } finally {
            ctx.closeDatabase();
        }

        // 14. Persistence after restart.
        AppContext restarted = openPresentationDb(demoDb);
        try {
            Event javaWorkshop = restarted.findEvent(DemoDataSeeder.EVENT_JAVA_WORKSHOP_ID);
            assertNull(javaWorkshop.findRegistration(DemoDataSeeder.DAWIT_ID));
            assertEquals(RegistrationStatus.CONFIRMED,
                    javaWorkshop.findRegistration(DemoDataSeeder.MERON_ID).getStatus());
            assertEquals(1, javaWorkshop.getWaitlistPosition(DemoDataSeeder.NATNAEL_ID));
            assertEquals(AttendanceStatus.PRESENT,
                    restarted.findEvent(DemoDataSeeder.EVENT_GENERAL_ASSEMBLY_ID)
                            .findRegistration(DemoDataSeeder.SELAMAWIT_ID).getAttendanceStatus());
            assertNotNull(restarted.findEvent(DemoDataSeeder.EVENT_AI_SEMINAR_ID)
                    .findRegistration(DemoDataSeeder.KIDUS_ID));
        } finally {
            restarted.closeDatabase();
        }
    }

    @Test
    @DisplayName("Running DemoDataSeeder again is idempotent and leaves rooms untouched")
    void seederIsIdempotentAndLeavesRoomsUntouched() {
        Path demoDb = tempDir.resolve("idempotent-demo.db");
        List<Room> originalRooms = seedOriginalRooms(demoDb);
        AppContext ctx = openPresentationDb(demoDb);
        try {
            DemoDataSeeder.seed(ctx);
            DemoDataSeeder.SeedSummary run2 = DemoDataSeeder.seed(ctx);

            assertEquals(0, run2.getStudentsAdded());
            assertEquals(0, run2.getStaffAdded());
            assertEquals(0, run2.getEventsAdded());
            assertEquals(0, run2.getRegistrationsAdded());
            assertEquals(0, run2.getAttendanceMarked());
            assertEquals(originalRooms.size(), ctx.getRooms().size());
            assertEquals(8, ctx.getStudents().size());
            assertEquals(4, ctx.getStaffMembers().size());
            assertEquals(5, ctx.getEvents().size());
        } finally {
            ctx.closeDatabase();
        }
    }

    @Test
    @DisplayName("Two instances share sitogether-demo.db and reflect cancellation and promotion")
    void twoInstancesSyncWithPresentationDatabase() {
        Path demoDb = tempDir.resolve("multi-instance-demo.db");
        seedOriginalRooms(demoDb);
        AppContext instanceA = openPresentationDb(demoDb);
        AppContext instanceB = openPresentationDb(demoDb);
        try {
            DemoDataSeeder.seed(instanceA);
            assertTrue(instanceB.reloadIfChanged());
            assertEquals(2, instanceB.findEvent(DemoDataSeeder.EVENT_JAVA_WORKSHOP_ID).getConfirmedCount());
            assertEquals(2, instanceB.findEvent(DemoDataSeeder.EVENT_JAVA_WORKSHOP_ID).getWaitlistCount());

            instanceA.cancelRegistration(
                    instanceA.findEvent(DemoDataSeeder.EVENT_JAVA_WORKSHOP_ID),
                    instanceA.findStudent(DemoDataSeeder.DAWIT_ID));

            assertTrue(instanceB.reloadIfChanged());
            Event after = instanceB.findEvent(DemoDataSeeder.EVENT_JAVA_WORKSHOP_ID);
            assertNull(after.findRegistration(DemoDataSeeder.DAWIT_ID));
            assertEquals(RegistrationStatus.CONFIRMED,
                    after.findRegistration(DemoDataSeeder.MERON_ID).getStatus());
            assertEquals(1, after.getWaitlistPosition(DemoDataSeeder.NATNAEL_ID));
        } finally {
            instanceA.closeDatabase();
            instanceB.closeDatabase();
        }
    }

    @Test
    @DisplayName("DemoDataSetup safety guard refuses to reset non-demo database files")
    void resetRefusesNonDemoDatabase() {
        Path mainDb = tempDir.resolve("sitogether.db");
        assertThrows(IllegalArgumentException.class,
                () -> DemoDataSetup.resetDemoDatabaseFiles(mainDb));
    }

    private void assertNoPlaceholderText(String value) {
        String lower = value.toLowerCase();
        assertFalse(lower.contains("student a"), "placeholder found in: " + value);
        assertFalse(lower.contains("student b"), "placeholder found in: " + value);
        assertFalse(lower.contains("staff a"), "placeholder found in: " + value);
        assertFalse(lower.contains("[demo]"), "demo label found in: " + value);
        assertFalse(lower.contains("demo student"), "demo label found in: " + value);
        assertFalse(lower.contains("demo staff"), "demo label found in: " + value);
    }
}

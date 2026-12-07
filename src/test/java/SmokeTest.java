import com.sitogether.app.AppContext;
import com.sitogether.enums.AttendanceStatus;
import com.sitogether.enums.EventScope;
import com.sitogether.enums.EventStatus;
import com.sitogether.enums.ParticipationType;
import com.sitogether.enums.RegistrationStatus;
import com.sitogether.model.Event;
import com.sitogether.model.Registration;
import com.sitogether.model.Room;
import com.sitogether.model.Staff;
import com.sitogether.model.Student;
import com.sitogether.model.Workshop;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;

/**
 * Headless integration test for the SITogether database upgrade.
 *
 * It simulates exactly the test plan from the upgrade requirements by
 * creating THREE AppContext instances one after another. Every new
 * AppContext loads everything from the SQLite file again - the same thing
 * that happens when a user closes and restarts the application.
 *
 * This file is part of the project (src/test/java). It is a plain program
 * with a main() method, not a JUnit test, so it does not run automatically
 * with "mvn test". Compile and run it like this (from the project folder):
 *
 *   mvn -q clean test-compile dependency:build-classpath -Dmdep.outputFile=target/cp.txt
 *   java -Dsitogether.db=target/test-db/sitogether.db \
 *        -cp "target/classes:target/test-classes:$(cat target/cp.txt)" SmokeTest
 *
 * The program exits with code 0 when every check passed and 1 otherwise.
 */
public class SmokeTest {
    private static int passed = 0;
    private static int failed = 0;

    // Fixed date for the events the test creates: ten days in the future,
    // so the room bookings never collide with the sample events and stay
    // valid no matter when the test is run.
    private static final LocalDate TEST_DATE = LocalDate.now().plusDays(10);

    public static void main(String[] args) {
        String dbDir = System.getProperty("sitogether.db");
        if (dbDir == null) {
            System.out.println("FAIL: start with -Dsitogether.db=<folder>/sitogether.db");
            System.exit(2);
        }

        // ---------- run 1: first start, seeding, event creation ----------
        AppContext app1 = new AppContext();

        check("seeded students", app1.getStudents().size() == 4, app1.getStudents().size());
        check("seeded staff", app1.getStaffMembers().size() == 6, app1.getStaffMembers().size());
        check("seeded rooms", app1.getRooms().size() == 28, app1.getRooms().size());
        check("seeded events", app1.getEvents().size() == 4, app1.getEvents().size());

        Event e1 = app1.findEvent("E1");
        Event e4 = app1.findEvent("E4");
        check("E1 is mandatory seminar", e1 != null && e1.getParticipationType() == ParticipationType.MANDATORY
                && e1.getEventType().equals("Seminar"), e1 == null ? "null" : e1.getEventType());
        check("E1 auto-enrolled all students", e1.getConfirmedCount() == 4, e1.getConfirmedCount());
        check("E4 students+staff enrolled", e4.getConfirmedCount() == 10, e4.getConfirmedCount());
        check("sample events are in the future", e1.getDate().isAfter(LocalDate.now())
                && e4.getDate().isAfter(LocalDate.now()), "E1=" + e1.getDate() + ", E4=" + e4.getDate());

        // Test 2/3: coordinator creates an event, then the app "restarts".
        Room freeRoom = app1.getRoomManager().recommendRooms(
                TEST_DATE, LocalTime.of(15, 0), LocalTime.of(17, 0), 2, null).get(0);
        Event created = new Workshop("E5", "Database Upgrade Test Workshop",
                "Created by SmokeTest", TEST_DATE,
                LocalTime.of(15, 0), LocalTime.of(17, 0), 2,
                ParticipationType.OPTIONAL, EventScope.ALL_STUDENTS, "", 0,
                new ArrayList<>(), freeRoom, null);
        app1.publishEvent(created);
        check("event E5 created", app1.findEvent("E5") != null, "E5");

        // Test 4: fill the capacity-2 event and put one student on the waitlist.
        Student sara = app1.findStudent("SIT-ST-2029-00088");
        Student abel = app1.findStudent("SIT-ST-2029-00145");
        Student mekdes = app1.findStudent("SIT-ST-2030-00025");
        String msg1 = app1.registerForEvent(created, sara);
        check("registration confirmed", msg1.contains("confirmed"), msg1);
        String msg2 = app1.registerForEvent(created, mekdes);
        check("second registration confirmed", msg2.contains("confirmed"), msg2);
        String msg3 = app1.registerForEvent(created, abel);
        check("third registration waitlisted (capacity full)",
                msg3.contains("waitlist"), msg3);
        check("waitlist position is 1", created.getWaitlistPosition("SIT-ST-2029-00145") == 1,
                created.getWaitlistPosition("SIT-ST-2029-00145"));

        // duplicate registration must be refused
        String dup = app1.registerForEvent(created, sara);
        check("duplicate registration refused", dup.contains("already"), dup);

        // eligibility: staff is NOT in the audience of an ALL_STUDENTS event
        Staff librarian = app1.findStaff("SIT-SF-0001");
        String staffMsg = app1.registerForEvent(created, librarian);
        check("staff not eligible for student event", staffMsg.contains("audience"), staffMsg);

        // room conflict: the booked room must not be recommended again
        ArrayList<Room> conflictOptions = app1.getRoomManager().recommendRooms(
                TEST_DATE, LocalTime.of(16, 0), LocalTime.of(18, 0), 2, null);
        boolean roomExcluded = true;
        for (Room option : conflictOptions) {
            if (option.getRoomName().equals(freeRoom.getRoomName())) roomExcluded = false;
        }
        check("booked room excluded from recommendations", roomExcluded, conflictOptions.size());

        // attendance on a mandatory enrollment (E1)
        Registration saraInE1 = e1.findRegistration("SIT-ST-2029-00088");
        app1.recordAttendance(saraInE1, e1, AttendanceStatus.PRESENT);
        check("attendance recorded in memory", saraInE1.getAttendanceStatus() == AttendanceStatus.PRESENT, "PRESENT");

        // ---------- run 2: restart number 1 ----------
        AppContext app2 = new AppContext();

        Event reloadedE5 = app2.findEvent("E5");
        check("restart 1: E5 still exists (test 2/3)", reloadedE5 != null, "E5");
        check("restart 1: E5 capacity kept", reloadedE5 != null && reloadedE5.getCapacity() == 2, "2");
        check("restart 1: registration saved (test 4/6)",
                reloadedE5.findRegistration("SIT-ST-2029-00088") != null
                && reloadedE5.findRegistration("SIT-ST-2029-00088").getStatus() == RegistrationStatus.CONFIRMED,
                "CONFIRMED");
        check("restart 1: waitlist order kept (test 7)",
                reloadedE5.getWaitlistPosition("SIT-ST-2029-00145") == 1,
                reloadedE5.getWaitlistPosition("SIT-ST-2029-00145"));

        // attendance survived the restart
        Registration saraInE1Reloaded = app2.findEvent("E1").findRegistration("SIT-ST-2029-00088");
        check("restart 1: attendance saved (test 9)",
                saraInE1Reloaded.getAttendanceStatus() == AttendanceStatus.PRESENT, "PRESENT");

        // Test 8: cancel a confirmed registration -> next waitlisted is promoted.
        String cancelMsg = app2.cancelRegistration(reloadedE5, sara);
        check("cancel message mentions promotion", cancelMsg.contains("promoted"), cancelMsg);
        // FIFO: Abel was first on the waitlist, so he is promoted.
        check("promotion applied in memory",
                reloadedE5.findRegistration("SIT-ST-2029-00145").getStatus() == RegistrationStatus.CONFIRMED
                && reloadedE5.findRegistration("SIT-ST-2030-00025").getStatus() == RegistrationStatus.CONFIRMED,
                "abel promoted, mekdes still confirmed");

        // status change on E2 (the screen sets the status, the context saves it)
        Event e2 = app2.findEvent("E2");
        e2.setStatus(EventStatus.COMPLETED);
        app2.changeEventStatus(e2);
        check("status changed in memory", app2.findEvent("E2").getStatus() == EventStatus.COMPLETED, "COMPLETED");

        // new student profile -> auto-enrollment in mandatory events
        app2.createStudentProfile("SIT-ST-2031-00777", "Test Student", "EE", 1);
        check("new student created", app2.findStudent("SIT-ST-2031-00777") != null, "created");
        check("new student enrolled in E4 (students+staff)",
                app2.findEvent("E4").findRegistration("SIT-ST-2031-00777") != null, "E4");
        check("E4 capacity grew with enrollment",
                app2.findEvent("E4").getCapacity() == 11, app2.findEvent("E4").getCapacity());

        // staff profile creation
        app2.createStaffProfile("SIT-SF-0009", "Smoke Test Staff", com.sitogether.enums.StaffRole.LIBRARIAN);
        check("new staff created", app2.findStaff("SIT-SF-0009") != null, "created");

        // ---------- run 3: restart number 2 ----------
        AppContext app3 = new AppContext();

        check("restart 2: student count grew (4+1)", app3.getStudents().size() == 5, app3.getStudents().size());
        check("restart 2: staff count grew (6+1)", app3.getStaffMembers().size() == 7, app3.getStaffMembers().size());
        check("restart 2: promotion persisted (test 8)",
                app3.findEvent("E5").findRegistration("SIT-ST-2029-00145").getStatus() == RegistrationStatus.CONFIRMED
                && app3.findEvent("E5").findRegistration("SIT-ST-2030-00025").getStatus() == RegistrationStatus.CONFIRMED,
                "promotion survived restart");
        check("restart 2: cancelled registration has no active place",
                app3.findEvent("E5").findRegistration("SIT-ST-2029-00088") == null, "no active reg for sara");
        check("restart 2: E2 status persisted",
                app3.findEvent("E2").getStatus() == EventStatus.COMPLETED, "COMPLETED");
        check("restart 2: new student enrolled in E4",
                app3.findEvent("E4").findRegistration("SIT-ST-2031-00777").getStatus() == RegistrationStatus.CONFIRMED,
                "CONFIRMED");
        check("restart 2: new staff enrolled in E4",
                app3.findEvent("E4").findRegistration("SIT-SF-0009") != null, "E4");
        check("restart 2: room conflict rules still work after restart",
                !app3.getRoomManager().isAvailable(
                        app3.findEvent("E5").getRoom(),
                        TEST_DATE, LocalTime.of(15, 30), LocalTime.of(16, 30),
                        null),
                "conflict detected");

        app3.closeDatabase();

        System.out.println();
        System.out.println("====================================");
        System.out.println("PASSED: " + passed + "   FAILED: " + failed);
        System.out.println("====================================");
        System.exit(failed == 0 ? 0 : 1);
    }

    private static void check(String name, boolean ok, Object detail) {
        if (ok) {
            passed++;
            System.out.println("[PASS] " + name + (detail != null ? "  (" + detail + ")" : ""));
        } else {
            failed++;
            System.out.println("[FAIL] " + name + "  ->  " + detail);
        }
    }
}

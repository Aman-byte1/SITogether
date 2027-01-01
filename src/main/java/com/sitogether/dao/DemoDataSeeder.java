package com.sitogether.dao;

import com.sitogether.app.AppContext;
import com.sitogether.enums.AttendanceStatus;
import com.sitogether.enums.EventScope;
import com.sitogether.enums.ParticipationType;
import com.sitogether.enums.StaffRole;
import com.sitogether.model.Event;
import com.sitogether.model.GuestSpeaker;
import com.sitogether.model.Registration;
import com.sitogether.model.Room;
import com.sitogether.model.Seminar;
import com.sitogether.model.Staff;
import com.sitogether.model.Student;
import com.sitogether.model.Workshop;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Populates realistic, ready-to-present university records using ONLY
 * the existing campus rooms already stored in the database.
 *
 * <p>It never creates, renames, deletes, or modifies any room record.
 * All records are inserted through {@link com.sitogether.app.AppContext}
 * so every validation rule, mandatory enrollment rule, room conflict
 * check, and FIFO waitlist rule is enforced normally. Running the
 * seeder multiple times is idempotent: existing records are skipped.
 */
public final class DemoDataSeeder {

    // Realistic fictional Ethiopian university students (valid SIT-ST-YYYY-NNNNN IDs).
    /**
     * The student ID of the Dawit record used by the demo events.
     */
    public static final String DAWIT_ID = "SIT-ST-2029-00101";
    /**
     * The student ID of the Hana record used by the demo events.
     */
    public static final String HANA_ID = "SIT-ST-2029-00102";
    /**
     * The student ID of the Meron record used by the demo events.
     */
    public static final String MERON_ID = "SIT-ST-2029-00103";
    /**
     * The student ID of the Natnael record used by the demo events.
     */
    public static final String NATNAEL_ID = "SIT-ST-2029-00104";
    /**
     * The student ID of the Selamawit record used by the demo events.
     */
    public static final String SELAMAWIT_ID = "SIT-ST-2029-00105";
    /**
     * The student ID of the Yonas record used by the demo events.
     */
    public static final String YONAS_ID = "SIT-ST-2029-00106";
    /**
     * The student ID of the Betelhem record used by the demo events.
     */
    public static final String BETELHEM_ID = "SIT-ST-2029-00107";
    /**
     * The student ID of the Kidus record used by the demo events.
     */
    public static final String KIDUS_ID = "SIT-ST-2029-00108";

    // Realistic fictional university staff (valid SIT-SF-NNNN IDs).
    /**
     * The staff ID of the Elias record used by the demo events.
     */
    public static final String ELIAS_STAFF_ID = "SIT-SF-0011";
    /**
     * The staff ID of the Almaz record used by the demo events.
     */
    public static final String ALMAZ_STAFF_ID = "SIT-SF-0012";
    /**
     * The staff ID of the Daniel record used by the demo events.
     */
    public static final String DANIEL_STAFF_ID = "SIT-SF-0013";
    /**
     * The staff ID of the Rahel record used by the demo events.
     */
    public static final String RAHEL_STAFF_ID = "SIT-SF-0014";

    // Upcoming presentation events (standard E<number> ID format).
    /**
     * The event ID of the demo Java workshop (full, FIFO waitlist demo).
     */
    public static final String EVENT_JAVA_WORKSHOP_ID = "E1";
    /**
     * The event ID of the demo AI seminar (open seats for registration).
     */
    public static final String EVENT_AI_SEMINAR_ID = "E2";
    /**
     * The event ID of the demo mandatory general assembly (attendance demo).
     */
    public static final String EVENT_GENERAL_ASSEMBLY_ID = "E3";
    /**
     * The event ID of the demo web development workshop (full, with waitlist).
     */
    public static final String EVENT_WEB_WORKSHOP_ID = "E4";
    /**
     * The event ID of the demo innovation talk (students and staff, guest speaker).
     */
    public static final String EVENT_INNOVATION_TALK_ID = "E5";

    // Existing campus rooms already present in the SITogether database.
    /**
     * The existing campus room used for the demo Java workshop.
     */
    public static final String ROOM_JAVA_WORKSHOP = "Classroom 001";
    /**
     * The existing campus room used for the demo AI seminar.
     */
    public static final String ROOM_AI_SEMINAR = "Classroom 002";
    /**
     * The existing campus room used for the demo general assembly.
     */
    public static final String ROOM_GENERAL_ASSEMBLY = "Lecture Hall 1";
    /**
     * The existing campus room used for the demo web workshop.
     */
    public static final String ROOM_WEB_WORKSHOP = "Classroom 101";
    /**
     * The existing campus room used for the demo innovation talk.
     */
    public static final String ROOM_INNOVATION_TALK = "Lecture Hall 2";

    /**
     * Readable summary of one seeding run: how many students, staff
     * members, events, registrations and attendance marks were added.
     */
    public static final class SeedSummary {

        /**
         * Creates an empty summary; the counters grow while the demo
         * data is inserted.
         */
        public SeedSummary() {
        }

        private int studentsAdded;
        private int staffAdded;
        private int eventsAdded;
        private int registrationsAdded;
        private int attendanceMarked;

        /**
         * Returns how many students were added.
         *
         * @return the number of students added
         */
        public int getStudentsAdded() { return studentsAdded; }

        /**
         * Returns how many staff members were added.
         *
         * @return the number of staff members added
         */
        public int getStaffAdded() { return staffAdded; }

        /**
         * Returns how many events were added.
         *
         * @return the number of events added
         */
        public int getEventsAdded() { return eventsAdded; }

        /**
         * Returns how many registrations were added.
         *
         * @return the number of registrations added
         */
        public int getRegistrationsAdded() { return registrationsAdded; }

        /**
         * Returns how many attendance marks were recorded.
         *
         * @return the number of attendance marks recorded
         */
        public int getAttendanceMarked() { return attendanceMarked; }

        /**
         * Returns a readable summary line of the seeding run.
         *
         * @return the counts of the run in one line
         */
        @Override
        public String toString() {
            return "Added: " + studentsAdded + " student(s), "
                    + staffAdded + " staff member(s), "
                    + eventsAdded + " event(s), "
                    + registrationsAdded + " registration(s), "
                    + attendanceMarked + " attendance mark(s). Rooms were not modified.";
        }
    }

    private DemoDataSeeder() {
        // no objects of this class; everything is static
    }

    /**
     * Seeds the presentation data into the given application context.
     *
     * <p>The seeder first confirms that all five required campus rooms
     * exist, then adds the students, staff members, events,
     * registrations and attendance records that are not present yet.
     * Rooms are never modified.
     *
     * @param context the application context of the database to seed
     * @return a summary of how many records were added
     * @throws IllegalStateException when a required campus room is
     *         missing from the database
     */
    public static SeedSummary seed(AppContext context) {
        SeedSummary summary = new SeedSummary();
        context.reloadFromDatabase();

        // Confirm existing rooms are present before seeding anything.
        requireRoom(context, ROOM_JAVA_WORKSHOP);
        requireRoom(context, ROOM_AI_SEMINAR);
        requireRoom(context, ROOM_GENERAL_ASSEMBLY);
        requireRoom(context, ROOM_WEB_WORKSHOP);
        requireRoom(context, ROOM_INNOVATION_TALK);

        seedStudents(context, summary);
        seedStaff(context, summary);
        seedEventsAndRegistrations(context, summary);

        context.reloadFromDatabase();
        return summary;
    }

    private static void seedStudents(AppContext context, SeedSummary summary) {
        List<Student> students = List.of(
                new Student(DAWIT_ID, "Dawit Bekele", "AI", 2),
                new Student(HANA_ID, "Hana Tesfaye", "AI", 2),
                new Student(MERON_ID, "Meron Alemu", "EE", 2),
                new Student(NATNAEL_ID, "Natnael Girma", "Space Science", 2),
                new Student(SELAMAWIT_ID, "Selamawit Abebe", "Biotechnology", 2),
                new Student(YONAS_ID, "Yonas Kebede", "ME", 2),
                new Student(BETELHEM_ID, "Betelhem Tadesse", "AI", 2),
                new Student(KIDUS_ID, "Kidus Mekonnen", "Nuclear Engineering", 2)
        );
        for (Student student : students) {
            validateStudentId(student.getParticipantId());
            if (context.findStudent(student.getParticipantId()) == null) {
                context.createStudentProfile(
                        student.getParticipantId(),
                        student.getFullName(),
                        student.getDepartment(),
                        student.getYear());
                summary.studentsAdded++;
            }
        }
    }

    private static void seedStaff(AppContext context, SeedSummary summary) {
        List<Staff> staffMembers = List.of(
                new Staff(ELIAS_STAFF_ID, "Dr. Elias Hailu", StaffRole.TEACHING_ASSISTANT),
                new Staff(ALMAZ_STAFF_ID, "Almaz Worku", StaffRole.LIBRARIAN),
                new Staff(DANIEL_STAFF_ID, "Daniel Teshome", StaffRole.CAFETERIA_WORKER),
                new Staff(RAHEL_STAFF_ID, "Rahel Solomon", StaffRole.GYM_WORKER)
        );
        for (Staff member : staffMembers) {
            validateStaffId(member.getParticipantId());
            if (context.findStaff(member.getParticipantId()) == null) {
                context.createStaffProfile(
                        member.getParticipantId(),
                        member.getFullName(),
                        member.getRole());
                summary.staffAdded++;
            }
        }
    }

    private static void seedEventsAndRegistrations(AppContext context, SeedSummary summary) {
        LocalDate today = LocalDate.now();

        Student dawit = context.findStudent(DAWIT_ID);
        Student hana = context.findStudent(HANA_ID);
        Student meron = context.findStudent(MERON_ID);
        Student natnael = context.findStudent(NATNAEL_ID);
        Student selamawit = context.findStudent(SELAMAWIT_ID);
        Student yonas = context.findStudent(YONAS_ID);
        Student betelhem = context.findStudent(BETELHEM_ID);
        Student kidus = context.findStudent(KIDUS_ID);
        Staff elias = context.findStaff(ELIAS_STAFF_ID);
        Staff almaz = context.findStaff(ALMAZ_STAFF_ID);

        // Event 1: Java Programming Workshop (FULL, FIFO waitlist promotion demo)
        if (context.findEvent(EVENT_JAVA_WORKSHOP_ID) == null) {
            Room room = requireRoomWithCapacity(context, ROOM_JAVA_WORKSHOP, 2);
            Event javaWorkshop = new Workshop(
                    EVENT_JAVA_WORKSHOP_ID,
                    "Java Programming Workshop",
                    "A practical hands-on session covering object-oriented design, collections, "
                            + "and exception handling in Java.",
                    today.plusDays(3), LocalTime.of(10, 0), LocalTime.of(12, 0),
                    2, ParticipationType.OPTIONAL, EventScope.ALL_STUDENTS, "", 0,
                    new ArrayList<>(), room, null);
            context.publishEvent(javaWorkshop);
            summary.eventsAdded++;

            context.registerForEvent(javaWorkshop, dawit);   // Confirmed #1
            context.registerForEvent(javaWorkshop, hana);    // Confirmed #2 (event now FULL)
            context.registerForEvent(javaWorkshop, meron);   // Waitlist position 1
            context.registerForEvent(javaWorkshop, natnael); // Waitlist position 2
            summary.registrationsAdded += 4;
        }

        // Event 2: Artificial Intelligence Seminar (open seats for normal registration)
        if (context.findEvent(EVENT_AI_SEMINAR_ID) == null) {
            Room room = requireRoomWithCapacity(context, ROOM_AI_SEMINAR, 25);
            Event aiSeminar = new Seminar(
                    EVENT_AI_SEMINAR_ID,
                    "Artificial Intelligence Seminar",
                    "An academic seminar exploring modern machine learning methods, natural language "
                            + "processing, and real-world applications in engineering.",
                    today.plusDays(5), LocalTime.of(14, 0), LocalTime.of(16, 0),
                    25, ParticipationType.OPTIONAL, EventScope.ALL_STUDENTS, "", 0,
                    new ArrayList<>(), room, null);
            context.publishEvent(aiSeminar);
            summary.eventsAdded++;

            context.registerForEvent(aiSeminar, selamawit);
            context.registerForEvent(aiSeminar, yonas);
            summary.registrationsAdded += 2;
        }

        // Event 3: General Assembly (mandatory for all students + realistic attendance)
        if (context.findEvent(EVENT_GENERAL_ASSEMBLY_ID) == null) {
            int eligibleCount = context.getEventManager()
                    .countEligibleStudents(EventScope.ALL_STUDENTS, "", 0);
            Room room = requireRoomWithCapacity(context, ROOM_GENERAL_ASSEMBLY, eligibleCount);
            Event assembly = new Seminar(
                    EVENT_GENERAL_ASSEMBLY_ID,
                    "General Assembly",
                    "Semester-wide mandatory assembly for all Shaggar Institute of Technology "
                            + "students covering academic updates and campus initiatives.",
                    today.plusDays(7), LocalTime.of(9, 0), LocalTime.of(11, 0),
                    eligibleCount, ParticipationType.MANDATORY, EventScope.ALL_STUDENTS, "", 0,
                    new ArrayList<>(), room, null);
            context.publishEvent(assembly);
            summary.eventsAdded++;

            Event published = context.findEvent(EVENT_GENERAL_ASSEMBLY_ID);
            summary.registrationsAdded += published.getConfirmedCount();

            markAttendanceIfConfirmed(context, EVENT_GENERAL_ASSEMBLY_ID, DAWIT_ID,
                    AttendanceStatus.PRESENT, summary);
            markAttendanceIfConfirmed(context, EVENT_GENERAL_ASSEMBLY_ID, HANA_ID,
                    AttendanceStatus.PRESENT, summary);
            markAttendanceIfConfirmed(context, EVENT_GENERAL_ASSEMBLY_ID, MERON_ID,
                    AttendanceStatus.ABSENT, summary);
            markAttendanceIfConfirmed(context, EVENT_GENERAL_ASSEMBLY_ID, NATNAEL_ID,
                    AttendanceStatus.ABSENT, summary);
            // Selamawit, Yonas, Betelhem, Kidus remain NOT_RECORDED for live attendance updates.
        }

        // Event 4: Web Development Workshop (second FULL event with waitlist)
        if (context.findEvent(EVENT_WEB_WORKSHOP_ID) == null) {
            Room room = requireRoomWithCapacity(context, ROOM_WEB_WORKSHOP, 2);
            Event webWorkshop = new Workshop(
                    EVENT_WEB_WORKSHOP_ID,
                    "Web Development Workshop",
                    "An intensive lab session focused on building responsive front-end interfaces "
                            + "and connecting them to relational databases.",
                    today.plusDays(9), LocalTime.of(13, 0), LocalTime.of(15, 0),
                    2, ParticipationType.OPTIONAL, EventScope.ALL_STUDENTS, "", 0,
                    new ArrayList<>(), room, null);
            context.publishEvent(webWorkshop);
            summary.eventsAdded++;

            context.registerForEvent(webWorkshop, betelhem); // Confirmed
            context.registerForEvent(webWorkshop, kidus);    // Confirmed (event now FULL)
            context.registerForEvent(webWorkshop, yonas);    // Waitlist position 1
            summary.registrationsAdded += 3;
        }

        // Event 5: Technology and Innovation Talk (students + staff, guest speaker)
        if (context.findEvent(EVENT_INNOVATION_TALK_ID) == null) {
            Room room = requireRoomWithCapacity(context, ROOM_INNOVATION_TALK, 120);
            GuestSpeaker speaker = new GuestSpeaker(
                    "Dr. Tewodros Assefa",
                    "Ethiopian Institute of Innovation",
                    "Applied AI and Distributed Systems in East Africa",
                    "t.assefa@innovation-et.org");
            Event talk = new Seminar(
                    EVENT_INNOVATION_TALK_ID,
                    "Technology and Innovation Talk",
                    "An open campus lecture examining emerging software architectures, applied AI, "
                            + "and research collaboration across Ethiopian universities.",
                    today.plusDays(12), LocalTime.of(15, 0), LocalTime.of(17, 0),
                    120, ParticipationType.OPTIONAL, EventScope.STUDENTS_AND_STAFF, "", 0,
                    new ArrayList<>(), room, speaker);
            context.publishEvent(talk);
            summary.eventsAdded++;

            context.registerForEvent(talk, dawit);
            context.registerForEvent(talk, selamawit);
            context.registerForEvent(talk, elias);
            context.registerForEvent(talk, almaz);
            summary.registrationsAdded += 4;
        }
    }

    private static void markAttendanceIfConfirmed(AppContext context, String eventId,
                                                  String participantId, AttendanceStatus status,
                                                  SeedSummary summary) {
        Event event = context.findEvent(eventId);
        Registration registration = event == null ? null : event.findRegistration(participantId);
        if (registration != null) {
            context.recordAttendance(registration, event, status);
            summary.attendanceMarked++;
        }
    }

    private static Room requireRoom(AppContext context, String roomName) {
        for (Room room : context.getRooms()) {
            if (room.getRoomName().equals(roomName)) {
                return room;
            }
        }
        throw new IllegalStateException(
                "Required existing room \"" + roomName + "\" was not found in the database.");
    }

    private static Room requireRoomWithCapacity(AppContext context, String roomName, int eventCapacity) {
        Room room = requireRoom(context, roomName);
        if (eventCapacity > room.getCapacity()) {
            throw new IllegalStateException(
                    "Event capacity (" + eventCapacity + ") exceeds existing room capacity ("
                            + room.getCapacity() + ") for " + room.getRoomName());
        }
        return room;
    }

    private static void validateStudentId(String id) {
        String problem = Student.findIdProblem(id);
        if (!problem.isEmpty()) {
            throw new IllegalArgumentException("Invalid student ID " + id + ": " + problem);
        }
    }

    private static void validateStaffId(String id) {
        String problem = Staff.findIdProblem(id);
        if (!problem.isEmpty()) {
            throw new IllegalArgumentException("Invalid staff ID " + id + ": " + problem);
        }
    }
}

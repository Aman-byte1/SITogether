package com.sitogether.service;

import com.sitogether.enums.EventStatus;
import com.sitogether.enums.RegistrationStatus;
import com.sitogether.exception.RegistrationException;
import com.sitogether.model.Event;
import com.sitogether.model.Participant;
import com.sitogether.model.Registration;
import com.sitogether.model.Room;
import com.sitogether.model.Staff;
import com.sitogether.model.Student;
import com.sitogether.testutil.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Unit tests for the registration rules (concept 3: JUnit + concept 2:
// exceptions). Pure in-memory tests: no database is involved, each test
// builds its own event with Arrange-Act-Assert.
//
// Covered rules: successful registration, duplicate prevention, capacity
// restrictions, waitlist FIFO behavior, promotion of the next waitlisted
// participant, cancellation, eligibility validation, closed and mandatory
// events, and the double-enrollment guard of the mandatory enrollment.
class RegistrationManagerTest {

    private RegistrationManager manager;
    private Room room;
    private Student sara;
    private Student abel;
    private Student mekdes;

    @BeforeEach
    void setUp() {
        manager = new RegistrationManager();
        room = TestData.room("Classroom 001", 40);
        sara = TestData.student("SIT-ST-2029-00088", "Sara Tadesse");
        abel = TestData.student("SIT-ST-2029-00145", "Abel Bekele");
        mekdes = TestData.studentOf("SIT-ST-2030-00025", "Mekdes Alemu", "EE", 1);
    }

    private Event eventWithCapacity(int capacity) {
        return TestData.workshop("E1", "Java Programming Workshop", 3, capacity, room);
    }

    // ---------- successful registration ----------

    @Test
    @DisplayName("Registering an eligible participant confirms the place")
    void successfulRegistrationConfirms() {
        Event event = eventWithCapacity(2);

        String message = manager.registerParticipant(event, sara);

        assertTrue(message.contains("confirmed"));
        assertEquals(RegistrationStatus.CONFIRMED,
                event.findRegistration("SIT-ST-2029-00088").getStatus());
        assertEquals(1, event.getAvailableSeats());
    }

    // ---------- duplicate registration prevention ----------

    @Test
    @DisplayName("Registering twice for the same event throws RegistrationException")
    void duplicateRegistrationThrows() {
        Event event = eventWithCapacity(2);
        manager.registerParticipant(event, sara);

        RegistrationException exception = assertThrows(RegistrationException.class,
                () -> manager.registerParticipant(event, sara));

        assertTrue(exception.getMessage().contains("already"));
        assertEquals(1, event.getRegistrations().size(),
                "no second registration row was created");
    }

    @Test
    @DisplayName("Registering again while already WAITLISTED throws RegistrationException")
    void registeringWhileWaitlistedThrows() {
        Event event = eventWithCapacity(1);
        manager.registerParticipant(event, sara);   // confirmed, fills the event
        manager.registerParticipant(event, abel);   // waitlisted

        RegistrationException exception = assertThrows(RegistrationException.class,
                () -> manager.registerParticipant(event, abel));

        assertTrue(exception.getMessage().contains("already"),
                "a waitlist place is also an active place");
        assertEquals(2, event.getRegistrations().size(),
                "no second registration row was created (Sara confirmed + Abel waitlisted)");
        assertEquals(1, event.getWaitlistCount(), "the waitlist position stays unchanged");
    }

    // ---------- capacity restrictions + FIFO waitlist ----------

    @Test
    @DisplayName("When the event is full the participant lands on the waitlist")
    void fullEventWaitlistsParticipant() {
        Event event = eventWithCapacity(1);
        manager.registerParticipant(event, sara);

        String message = manager.registerParticipant(event, abel);

        assertTrue(message.contains("waitlist"));
        assertTrue(message.contains("number 1"));
        assertEquals(RegistrationStatus.WAITLISTED,
                event.findRegistration("SIT-ST-2029-00145").getStatus());
        assertEquals(1, event.getWaitlistCount());
    }

    @Test
    @DisplayName("Waitlist positions follow the FIFO joining order")
    void waitlistPositionsFollowJoiningOrder() {
        Event event = eventWithCapacity(1);
        manager.registerParticipant(event, sara);   // confirmed
        manager.registerParticipant(event, abel);   // waitlist 1
        manager.registerParticipant(event, mekdes); // waitlist 2

        assertEquals(1, event.getWaitlistPosition("SIT-ST-2029-00145"));
        assertEquals(2, event.getWaitlistPosition("SIT-ST-2030-00025"));
    }

    // ---------- promotion of the next waitlisted participant ----------

    @Test
    @DisplayName("A confirmed cancellation promotes the FIRST waitlisted participant (FIFO)")
    void cancellationPromotesFirstWaitlistedFifo() {
        Event event = eventWithCapacity(1);
        manager.registerParticipant(event, sara);
        manager.registerParticipant(event, abel);   // waitlist position 1
        manager.registerParticipant(event, mekdes); // waitlist position 2

        String message = manager.cancelRegistration(event, sara);

        assertTrue(message.contains("promoted"));
        assertEquals(RegistrationStatus.CONFIRMED,
                event.findRegistration("SIT-ST-2029-00145").getStatus(),
                "Abel was first on the waitlist and is promoted");
        assertEquals(RegistrationStatus.WAITLISTED,
                event.findRegistration("SIT-ST-2030-00025").getStatus(),
                "Mekdes stays on the waitlist");
        assertEquals(1, event.getWaitlistPosition("SIT-ST-2030-00025"));
    }

    @Test
    @DisplayName("Repeated cycles keep the FIFO order")
    void repeatedPromotionsKeepFifoOrder() {
        Event event = eventWithCapacity(1);
        manager.registerParticipant(event, sara);
        manager.registerParticipant(event, abel);
        manager.registerParticipant(event, mekdes);

        // Two cancel/register cycles; every promoted participant cancels again.
        manager.cancelRegistration(event, sara);            // promotes abel
        manager.cancelRegistration(event, abel);            // promotes mekdes
        manager.cancelRegistration(event, mekdes);          // nobody left to promote

        assertNull(event.findRegistration("SIT-ST-2029-00088"));
        assertNull(event.findRegistration("SIT-ST-2029-00145"));
        assertNull(event.findRegistration("SIT-ST-2030-00025"));
        assertEquals(0, event.getConfirmedCount());
        assertEquals(0, event.getWaitlistCount());
    }

    // ---------- cancellation ----------

    @Test
    @DisplayName("Cancelling a waitlist place frees the position without promoting")
    void cancellingWaitlistPlaceFreesPosition() {
        Event event = eventWithCapacity(1);
        manager.registerParticipant(event, sara);
        manager.registerParticipant(event, abel);
        manager.registerParticipant(event, mekdes);

        String message = manager.cancelRegistration(event, abel);

        assertTrue(message.contains("waitlist place was cancelled"));
        assertEquals(-1, event.getWaitlistPosition("SIT-ST-2029-00145"));
        assertEquals(1, event.getWaitlistPosition("SIT-ST-2030-00025"),
                "Mekdes moves up to position 1");
        assertEquals(1, event.getConfirmedCount(), "no promotion happened");
    }

    @Test
    @DisplayName("Cancelling without an active place throws RegistrationException")
    void cancellingWithoutPlaceThrows() {
        Event event = eventWithCapacity(2);

        RegistrationException exception = assertThrows(RegistrationException.class,
                () -> manager.cancelRegistration(event, sara));

        assertTrue(exception.getMessage().contains("do not have an active place"));
    }

    // ---------- eligibility validation ----------

    @Test
    @DisplayName("A participant outside the audience cannot register")
    void ineligibleParticipantThrows() {
        // Event only for EE students of year 1 - sara (AI, year 2) is not eligible.
        Room seminarRoom = TestData.room("Classroom 002", 40);
        Event event = TestData.studentsOnlyEvent("E2", "EE Orientation", "EE", 1, 4, 20, seminarRoom);

        RegistrationException exception = assertThrows(RegistrationException.class,
                () -> manager.registerParticipant(event, sara));

        assertTrue(exception.getMessage().contains("audience"));
        assertEquals(0, event.getRegistrations().size());
    }

    @Test
    @DisplayName("An eligible staff member CAN register for a students-and-staff event")
    void eligibleStaffCanRegister() {
        Room hall = TestData.room("Lecture Hall 1", 500);
        Event event = TestData.seminar("E3", "Campus Forum", 5, 100, hall,
                com.sitogether.enums.ParticipationType.OPTIONAL,
                com.sitogether.enums.EventScope.STUDENTS_AND_STAFF, "", 0);
        Staff librarian = TestData.staff("SIT-SF-0001", "Almaz Girma");

        String message = manager.registerParticipant(event, librarian);

        assertTrue(message.contains("confirmed"));
        assertNotNull(event.findRegistration("SIT-SF-0001"));
    }

    // ---------- closed and mandatory events ----------

    @Test
    @DisplayName("Registering for a cancelled event throws RegistrationException")
    void cancelledEventThrows() {
        Event event = eventWithCapacity(2);
        event.setStatus(EventStatus.CANCELLED);

        RegistrationException exception = assertThrows(RegistrationException.class,
                () -> manager.registerParticipant(event, sara));

        assertTrue(exception.getMessage().contains("cancelled"));
    }

    @Test
    @DisplayName("Registering for a completed event throws RegistrationException")
    void completedEventThrows() {
        Event event = eventWithCapacity(2);
        event.setStatus(EventStatus.COMPLETED);

        RegistrationException exception = assertThrows(RegistrationException.class,
                () -> manager.registerParticipant(event, sara));

        assertTrue(exception.getMessage().contains("completed"));
    }

    @Test
    @DisplayName("Mandatory events cannot be registered for manually")
    void mandatoryEventThrows() {
        Room hall = TestData.room("Lecture Hall 2", 500);
        Event event = TestData.seminar("E4", "Town Hall", 6, 10, hall,
                com.sitogether.enums.ParticipationType.MANDATORY,
                com.sitogether.enums.EventScope.ALL_STUDENTS, "", 0);

        RegistrationException exception = assertThrows(RegistrationException.class,
                () -> manager.registerParticipant(event, sara));

        assertTrue(exception.getMessage().contains("mandatory"));
    }

    @Test
    @DisplayName("Cancelling a mandatory enrollment throws RegistrationException")
    void cancellingMandatoryEnrollmentThrows() {
        Room hall = TestData.room("Lecture Hall 2", 500);
        Event event = TestData.seminar("E4", "Town Hall", 6, 10, hall,
                com.sitogether.enums.ParticipationType.MANDATORY,
                com.sitogether.enums.EventScope.ALL_STUDENTS, "", 0);
        List<Student> students = new ArrayList<>();
        students.add(sara);
        manager.enrollMandatoryParticipants(event, students, new ArrayList<>());

        RegistrationException exception = assertThrows(RegistrationException.class,
                () -> manager.cancelRegistration(event, sara));

        assertTrue(exception.getMessage().contains("mandatory"));
    }

    // ---------- mandatory enrollment (HashSet duplicate guard) ----------

    @Test
    @DisplayName("Mandatory enrollment enrolls every eligible participant once")
    void mandatoryEnrollmentEnrollsEligibleParticipants() {
        Room hall = TestData.room("Lecture Hall 3", 500);
        Event event = TestData.seminar("E5", "Safety Training", 7, 10, hall,
                com.sitogether.enums.ParticipationType.MANDATORY,
                com.sitogether.enums.EventScope.ALL_STUDENTS, "", 0);
        List<Student> students = new ArrayList<>();
        students.add(sara);
        students.add(abel);
        students.add(mekdes); // eligible too: ALL_STUDENTS ignores department

        manager.enrollMandatoryParticipants(event, students, new ArrayList<>());

        assertEquals(3, event.getConfirmedCount());
    }

    @Test
    @DisplayName("Calling the mandatory enrollment twice enrolls nobody twice (HashSet guard)")
    void mandatoryEnrollmentGuardsAgainstDuplicates() {
        Room hall = TestData.room("Lecture Hall 3", 500);
        Event event = TestData.seminar("E5", "Safety Training", 7, 10, hall,
                com.sitogether.enums.ParticipationType.MANDATORY,
                com.sitogether.enums.EventScope.ALL_STUDENTS, "", 0);
        List<Student> students = new ArrayList<>();
        students.add(sara);
        students.add(abel);

        manager.enrollMandatoryParticipants(event, students, new ArrayList<>());
        manager.enrollMandatoryParticipants(event, students, new ArrayList<>());

        assertEquals(2, event.getConfirmedCount(),
                "the second call must not add duplicate registrations");
    }

    @Test
    @DisplayName("Participants without an active place can register after cancelling")
    void reRegistrationAfterCancelWorks() {
        Event event = eventWithCapacity(2);
        manager.registerParticipant(event, sara);
        manager.cancelRegistration(event, sara);

        String message = manager.registerParticipant(event, sara);

        assertTrue(message.contains("confirmed"));
        assertEquals(RegistrationStatus.CONFIRMED,
                event.findRegistration("SIT-ST-2029-00088").getStatus());
    }

    // ---------- findRegistration (used for attendance) ----------

    @Test
    @DisplayName("findRegistration returns only the CONFIRMED registration")
    void findRegistrationReturnsConfirmedOnly() {
        Event event = eventWithCapacity(1);
        manager.registerParticipant(event, sara);    // confirmed
        manager.registerParticipant(event, abel);    // waitlisted

        Registration confirmed = manager.findRegistration(event, "SIT-ST-2029-00088");
        Registration waitlisted = manager.findRegistration(event, "SIT-ST-2029-00145");

        assertNotNull(confirmed);
        assertEquals(RegistrationStatus.CONFIRMED, confirmed.getStatus());
        assertNull(waitlisted, "waitlisted participants are not found by this method");
    }

    // ---------- participants describe themselves ----------

    @Test
    @DisplayName("The describe() text shows ID, name and details")
    void participantsDescribeThemselves() {
        assertEquals("SIT-ST-2029-00088 - Sara Tadesse (AI, Year 2)", sara.describe());

        Staff chef = new Staff("SIT-SF-0003", "Fatuma Ahmed", com.sitogether.enums.StaffRole.CHEF);
        assertEquals("SIT-SF-0003 - Fatuma Ahmed (Chef)", chef.describe());
    }
}

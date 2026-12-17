package com.sitogether.model;

import com.sitogether.enums.EventScope;
import com.sitogether.enums.EventStatus;
import com.sitogether.enums.ParticipationType;
import com.sitogether.enums.RegistrationStatus;
import com.sitogether.enums.StaffRole;
import com.sitogether.testutil.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Tests for the Event model: creation of all three event types, the
// registration/seat/waitlist properties, the audience rules and the
// cancel/promotion behavior (spec: Event tests - creation, validation,
// properties).
class EventTest {

    private Event event;
    private Student sara;
    private Student abel;
    private Student mekdes;

    @BeforeEach
    void setUp() {
        event = TestData.workshop("E1", "Java Programming Workshop", 3, 2,
                TestData.room("Classroom 001", 40));
        sara = TestData.student("SIT-ST-2029-00088", "Sara Tadesse");
        abel = TestData.student("SIT-ST-2029-00145", "Abel Bekele");
        mekdes = TestData.studentOf("SIT-ST-2030-00025", "Mekdes Alemu", "EE", 1);
    }

    // ---------- creation ----------

    @Test
    @DisplayName("All three event types report their correct type name")
    void eventTypesReportThemselves() {
        assertEquals("Workshop", event.getEventType());
        assertEquals("Seminar", TestData.seminar("E2", "Seminar", 4, 10,
                TestData.room("R", 40), ParticipationType.OPTIONAL,
                EventScope.ALL_STUDENTS, "", 0).getEventType());
        assertEquals("Club Gathering", TestData.gathering("E3", "Gathering", 5, 10,
                TestData.room("R", 40)).getEventType());
    }

    @Test
    @DisplayName("A new event starts UPCOMING with no registrations")
    void newEventStartsUpcomingAndEmpty() {
        assertEquals(EventStatus.UPCOMING, event.getStatus());
        assertEquals(0, event.getConfirmedCount());
        assertEquals(0, event.getWaitlistCount());
        assertEquals(2, event.getAvailableSeats());
        assertNull(event.getGuestSpeaker());
    }

    // ---------- properties ----------

    @Test
    @DisplayName("Seats, confirmed and waitlist counts follow the registrations")
    void countsFollowRegistrations() {
        event.addRegistration(sara, RegistrationStatus.CONFIRMED);
        event.addRegistration(abel, RegistrationStatus.CONFIRMED);
        event.addRegistration(mekdes, RegistrationStatus.WAITLISTED);

        assertEquals(2, event.getConfirmedCount());
        assertEquals(1, event.getWaitlistCount());
        assertEquals(0, event.getAvailableSeats());
        assertEquals(1, event.getWaitlistPosition("SIT-ST-2030-00025"));
        assertEquals(-1, event.getWaitlistPosition("SIT-ST-2029-00088"),
                "confirmed participants have no waitlist position");
    }

    // ---------- audience rules (validation of who may attend) ----------

    @Test
    @DisplayName("Student eligibility follows the audience rules")
    void studentEligibilityRules() {
        // ALL_STUDENTS: everybody is eligible.
        assertTrue(event.isStudentEligible(sara));
        assertTrue(event.isStudentEligible(mekdes));

        // SELECTED_STUDENTS with department + year: only exact matches.
        Event eeFirstYear = TestData.studentsOnlyEvent("E7", "EE Orientation", "EE", 1, 4, 20,
                TestData.room("R", 40));
        assertTrue(eeFirstYear.isStudentEligible(mekdes));
        assertFalse(eeFirstYear.isStudentEligible(sara), "wrong department and year");
    }

    @Test
    @DisplayName("Staff eligibility follows the audience rules")
    void staffEligibilityRules() {
        Staff librarian = TestData.staff("SIT-SF-0001", "Almaz Girma");
        Staff chef = new Staff("SIT-SF-0003", "Fatuma Ahmed", StaffRole.CHEF);

        Event allStaff = TestData.seminar("E8", "All Staff", 6, 10, TestData.room("R", 40),
                ParticipationType.OPTIONAL, EventScope.ALL_STAFF, "", 0);
        assertTrue(allStaff.isStaffEligible(librarian));
        assertTrue(allStaff.isStaffEligible(chef), "ALL_STAFF ignores the role");

        Event studentsAndStaff = TestData.seminar("E9", "Students and staff", 6, 10,
                TestData.room("R", 40), ParticipationType.OPTIONAL,
                EventScope.STUDENTS_AND_STAFF, "", 0);
        assertTrue(studentsAndStaff.isStaffEligible(librarian),
                "STUDENTS_AND_STAFF with empty role list = all staff");
        assertTrue(studentsAndStaff.isStaffEligible(chef));
    }

    @Test
    @DisplayName("describeAudience writes a readable audience line")
    void audienceIsDescribed() {
        assertEquals("All SIT students", event.describeAudience());

        Event eeFirstYear = TestData.studentsOnlyEvent("E10", "EE Orientation", "EE", 1, 4, 20,
                TestData.room("R", 40));
        assertEquals("EE students, Year 1", eeFirstYear.describeAudience());
    }

    // ---------- FIFO waitlist queue + cancel/promotion ----------

    @Test
    @DisplayName("The waitlist queue preserves the FIFO joining order")
    void waitlistQueuePreservesFifoOrder() {
        event.addRegistration(sara, RegistrationStatus.CONFIRMED);
        event.addRegistration(abel, RegistrationStatus.WAITLISTED);
        event.addRegistration(mekdes, RegistrationStatus.WAITLISTED);

        Queue<Registration> waitlist = event.waitlistQueue();

        assertEquals(2, waitlist.size());
        assertEquals("SIT-ST-2029-00145", waitlist.poll().getParticipant().getParticipantId(),
                "Abel joined the waitlist first");
        assertEquals("SIT-ST-2030-00025", waitlist.poll().getParticipant().getParticipantId());
    }

    @Test
    @DisplayName("Cancelling a confirmed place promotes the first waiting participant")
    void cancelPromotesFifo() {
        event.addRegistration(sara, RegistrationStatus.CONFIRMED);
        event.addRegistration(abel, RegistrationStatus.WAITLISTED);

        Participant promoted = event.cancelRegistration("SIT-ST-2029-00088");

        assertEquals(abel, promoted);
        assertEquals(RegistrationStatus.CONFIRMED,
                event.findRegistration("SIT-ST-2029-00145").getStatus());
    }

    @Test
    @DisplayName("Completed events never promote waitlisted participants")
    void completedEventDoesNotPromote() {
        event.addRegistration(sara, RegistrationStatus.CONFIRMED);
        event.addRegistration(abel, RegistrationStatus.WAITLISTED);
        event.setStatus(EventStatus.COMPLETED);

        Participant promoted = event.cancelRegistration("SIT-ST-2029-00088");

        assertNull(promoted);
        assertEquals(RegistrationStatus.WAITLISTED,
                event.findRegistration("SIT-ST-2029-00145").getStatus());
        assertEquals(0, event.getConfirmedCount(),
                "the confirmed place was cancelled without promotion");
    }

    @Test
    @DisplayName("Cancelling an unknown participant changes nothing")
    void cancellingUnknownParticipantChangesNothing() {
        event.addRegistration(sara, RegistrationStatus.CONFIRMED);

        assertNull(event.cancelRegistration("SIT-ST-9999-99999"));
        assertEquals(1, event.getConfirmedCount());
    }

    // ---------- coordinator setters ----------

    @Test
    @DisplayName("The coordinator can replace room and guest speaker")
    void coordinatorCanReplaceRoomAndSpeaker() {
        Room newRoom = TestData.room("Lecture Hall 1", 500);
        GuestSpeaker speaker = new GuestSpeaker("Dr. Example", "TRC", "AI", "mail@trc.edu");

        event.setRoom(newRoom);
        event.setGuestSpeaker(speaker);

        assertEquals(newRoom, event.getRoom());
        assertEquals("Dr. Example", event.getGuestSpeaker().getName());
    }
}

package com.sitogether.model;

import com.sitogether.enums.EventScope;
import com.sitogether.enums.EventStatus;
import com.sitogether.enums.ParticipationType;
import com.sitogether.enums.RegistrationStatus;

import java.time.LocalDate;
import java.time.LocalTime;

public class EventRegistrationTest {
    public static void main(String[] args) {
        promotesFirstWaitlistedParticipantWhenConfirmedRegistrationIsCancelled();
        doesNotPromoteWaitlistedParticipantForCancelledEvent();
    }

    private static void promotesFirstWaitlistedParticipantWhenConfirmedRegistrationIsCancelled() {
        Seminar event = newEvent("E1");
        Student confirmed = newStudent("SIT-ST-2029-00001");
        Student firstWaitlisted = newStudent("SIT-ST-2029-00002");
        Student secondWaitlisted = newStudent("SIT-ST-2029-00003");

        event.addRegistration(confirmed, RegistrationStatus.CONFIRMED);
        event.addRegistration(firstWaitlisted, RegistrationStatus.WAITLISTED);
        event.addRegistration(secondWaitlisted, RegistrationStatus.WAITLISTED);

        check(event.getConfirmedCount() == 1, "confirmed count should include confirmed registrations");
        check(event.getAvailableSeats() == 0, "a full event should have no available seats");
        check(event.getWaitlistPosition(secondWaitlisted.getParticipantId()) == 2,
                "waitlist position should follow registration order");
        check(event.cancelRegistration(confirmed.getParticipantId()) == firstWaitlisted,
                "the first waitlisted participant should be promoted");
        check(event.getConfirmedCount() == 1, "the promoted participant should take the released seat");
        check(event.getWaitlistCount() == 1, "only the second participant should remain waitlisted");
    }

    private static void doesNotPromoteWaitlistedParticipantForCancelledEvent() {
        Seminar event = newEvent("E2");
        Student confirmed = newStudent("SIT-ST-2029-00004");
        Student waiting = newStudent("SIT-ST-2029-00005");

        event.addRegistration(confirmed, RegistrationStatus.CONFIRMED);
        event.addRegistration(waiting, RegistrationStatus.WAITLISTED);
        event.setStatus(EventStatus.CANCELLED);

        check(event.cancelRegistration(confirmed.getParticipantId()) == null,
                "a cancelled event should not promote a waitlisted participant");
        check(event.getWaitlistCount() == 1, "the waiting registration should remain waitlisted");
    }

    private static Seminar newEvent(String eventId) {
        return new Seminar(eventId, "Test seminar", "Test event",
                LocalDate.of(2026, 12, 1), LocalTime.of(10, 0), LocalTime.of(11, 0),
                1, ParticipationType.OPTIONAL, EventScope.ALL_STUDENTS,
                "", 0, null, null, null);
    }

    private static Student newStudent(String id) {
        return new Student(id, "Test student", "Computer Science", 1);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}

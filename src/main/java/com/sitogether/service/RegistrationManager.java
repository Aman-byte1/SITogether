package com.sitogether.service;

import com.sitogether.enums.EventStatus;
import com.sitogether.enums.ParticipationType;
import com.sitogether.enums.RegistrationStatus;
import com.sitogether.exception.RegistrationException;
import com.sitogether.model.Event;
import com.sitogether.model.Participant;
import com.sitogether.model.Registration;
import com.sitogether.model.Staff;
import com.sitogether.model.Student;
import com.sitogether.util.CollectionSearchUtil;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

// RegistrationManager contains the rules for registering and cancelling.
// The same rules work for students and staff because both are Participants.
//
// Since the Java-concepts upgrade this class signals rule violations with
// the custom exception RegistrationException (duplicate registration,
// missing eligibility, closed event...). Valid operations still return a
// message string that the GUI can display directly. Throwing instead of
// returning an error text has two advantages:
// - the rule "this operation is not allowed" cannot be confused with a
//   success message by the caller,
// - JUnit tests can assert the exception with assertThrows.
public class RegistrationManager {

    // Tries to register a participant for an optional event.
    // Returns a confirmation / waitlist message on success and throws a
    // RegistrationException when a rule forbids the registration.
    public String registerParticipant(Event event, Participant participant) {
        if (event.getStatus() == EventStatus.CANCELLED) {
            throw new RegistrationException(
                    "This event has been cancelled, so registration is closed.");
        }
        if (event.getStatus() == EventStatus.COMPLETED) {
            throw new RegistrationException(
                    "This event is already completed, so registration is closed.");
        }
        if (event.getParticipationType() == ParticipationType.MANDATORY) {
            throw new RegistrationException(
                    "This is a mandatory event. Eligible participants are enrolled automatically.");
        }
        if (!participant.isEligibleFor(event)) {
            throw new RegistrationException(
                    "You are not in the audience for this event, so you cannot register.");
        }
        if (event.findRegistration(participant.getParticipantId()) != null) {
            throw new RegistrationException("You already have a place in this event.");
        }

        if (event.getAvailableSeats() > 0) {
            event.addRegistration(participant, RegistrationStatus.CONFIRMED);
            return "Registration confirmed. See you at " + event.getTitle() + "!";
        }
        event.addRegistration(participant, RegistrationStatus.WAITLISTED);
        int position = event.getWaitlistPosition(participant.getParticipantId());
        return "The event is full. You are number " + position + " on the waitlist.";
    }

    // Cancels the active place (confirmed or waitlisted) of a participant.
    // Note: the promotion message never mentions another participant's name,
    // because students must not see other participants' details.
    public String cancelRegistration(Event event, Participant participant) {
        if (event.getParticipationType() == ParticipationType.MANDATORY) {
            throw new RegistrationException(
                    "This is a mandatory event. Your enrollment cannot be cancelled here.");
        }
        Registration registration = event.findRegistration(participant.getParticipantId());
        if (registration == null) {
            throw new RegistrationException("You do not have an active place in this event.");
        }
        boolean wasConfirmed = registration.getStatus() == RegistrationStatus.CONFIRMED;
        Participant promoted = event.cancelRegistration(participant.getParticipantId());

        if (wasConfirmed && promoted != null) {
            return "Your place was cancelled. The first participant on the waitlist has been promoted.";
        }
        if (wasConfirmed) {
            return "Your place was cancelled.";
        }
        return "Your waitlist place was cancelled.";
    }

    // For mandatory events: every eligible student and staff member is
    // enrolled automatically with a confirmed place. No waitlist is used.
    //
    // The HashSet keeps the IDs of everyone who already has an active place
    // in this event, so nobody can be enrolled twice even if this method
    // were called again for the same event. A HashSet is used because it
    // only answers "is this ID already inside?" - no order, no duplicates,
    // and contains() is fast.
    public void enrollMandatoryParticipants(Event event, List<Student> students,
                                            List<Staff> staff) {
        Set<String> alreadyEnrolled = new HashSet<>();
        for (Registration registration : event.getRegistrations()) {
            if (registration.getStatus() != RegistrationStatus.CANCELLED) {
                alreadyEnrolled.add(registration.getParticipant().getParticipantId());
            }
        }

        for (Student student : students) {
            if (alreadyEnrolled.contains(student.getParticipantId())) continue;
            if (event.isStudentEligible(student)) {
                event.addRegistration(student, RegistrationStatus.CONFIRMED);
                alreadyEnrolled.add(student.getParticipantId());
            }
        }
        for (Staff member : staff) {
            if (alreadyEnrolled.contains(member.getParticipantId())) continue;
            if (event.isStaffEligible(member)) {
                event.addRegistration(member, RegistrationStatus.CONFIRMED);
                alreadyEnrolled.add(member.getParticipantId());
            }
        }
    }

    // Finds the confirmed registration of a participant, used for attendance.
    // The generic findFirst utility does the linear search, so no manual
    // loop is needed here.
    public Registration findRegistration(Event event, String participantId) {
        return CollectionSearchUtil.findFirst(event.getRegistrations(),
                registration -> registration.getParticipant().getParticipantId()
                        .equalsIgnoreCase(participantId)
                        && registration.getStatus() == RegistrationStatus.CONFIRMED);
    }
}

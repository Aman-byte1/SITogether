package com.sitogether.service;

import com.sitogether.enums.EventStatus;
import com.sitogether.enums.ParticipationType;
import com.sitogether.enums.RegistrationStatus;
import com.sitogether.model.Event;
import com.sitogether.model.Participant;
import com.sitogether.model.Registration;
import com.sitogether.model.Staff;
import com.sitogether.model.Student;

import java.util.ArrayList;

// RegistrationManager contains the rules for registering and cancelling.
// The same rules work for students and staff because both are Participants.
public class RegistrationManager {

    // Tries to register a participant for an optional event.
    // Returns a message that the menu can print directly.
    public String registerParticipant(Event event, Participant participant) {
        if (event.getStatus() == EventStatus.CANCELLED) {
            return "This event has been cancelled, so registration is closed.";
        }
        if (event.getStatus() == EventStatus.COMPLETED) {
            return "This event is already completed, so registration is closed.";
        }
        if (event.getParticipationType() == ParticipationType.MANDATORY) {
            return "This is a mandatory event. Eligible participants are enrolled automatically.";
        }
        if (!participant.isEligibleFor(event)) {
            return "You are not in the audience for this event, so you cannot register.";
        }
        if (event.findRegistration(participant.getParticipantId()) != null) {
            return "You already have a place in this event.";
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
            return "This is a mandatory event. Your enrollment cannot be cancelled here.";
        }
        Registration registration = event.findRegistration(participant.getParticipantId());
        if (registration == null) {
            return "You do not have an active place in this event.";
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
    public void enrollMandatoryParticipants(Event event, ArrayList<Student> students,
                                            ArrayList<Staff> staff) {
        for (Student student : students) {
            if (event.isStudentEligible(student)) {
                event.addRegistration(student, RegistrationStatus.CONFIRMED);
            }
        }
        for (Staff member : staff) {
            if (event.isStaffEligible(member)) {
                event.addRegistration(member, RegistrationStatus.CONFIRMED);
            }
        }
    }

    // Finds the confirmed registration of a participant, used for attendance.
    public Registration findRegistration(Event event, String participantId) {
        for (Registration registration : event.getRegistrations()) {
            if (registration.getParticipant().getParticipantId().equalsIgnoreCase(participantId)
                    && registration.getStatus() == RegistrationStatus.CONFIRMED) {
                return registration;
            }
        }
        return null;
    }
}

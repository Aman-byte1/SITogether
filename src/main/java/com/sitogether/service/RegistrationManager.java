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

/**
 * Contains the rules for registering and cancelling.
 *
 * <p>The same rules work for students and staff because both are
 * {@link com.sitogether.model.Participant Participants}.
 *
 * <p>This class signals rule violations with the custom exception
 * {@link com.sitogether.exception.RegistrationException} (duplicate
 * registration, missing eligibility, closed event...). Valid operations
 * return a message string that the GUI can display directly. Throwing
 * instead of returning an error text has two advantages: the rule "this
 * operation is not allowed" cannot be confused with a success message
 * by the caller, and JUnit tests can assert the exception with
 * {@code assertThrows}.
 *
 * <p>The manager mutates the given {@link com.sitogether.model.Event}
 * objects; {@link com.sitogether.app.AppContext} calls it inside its
 * write transactions and persists the changed events afterwards.
 */
public class RegistrationManager {

    /**
     * Creates a registration manager. All state is passed to the
     * methods, so the manager itself is stateless.
     */
    public RegistrationManager() {
    }

    /**
     * Tries to register a participant for an optional event.
     *
     * <p>The participant gets a confirmed place when free seats are
     * left, otherwise a FIFO waitlist position. The registration is
     * forbidden (and this method throws) when the event is cancelled,
     * completed or mandatory, when the participant is not in the
     * audience, or when they already hold an active place.
     *
     * @param event the optional event to register for
     * @param participant the student or staff member that registers
     * @return a confirmation or waitlist message that the GUI can
     *         display directly
     * @throws com.sitogether.exception.RegistrationException when a
     *         registration rule forbids the registration
     */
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

    /**
     * Cancels the active place (confirmed or waitlisted) of a
     * participant in an optional event.
     *
     * <p>When a confirmed place is cancelled and the event is still
     * upcoming, the first waitlisted participant is promoted in the
     * same operation. Note: the promotion message never mentions
     * another participant's name, because students must not see other
     * participants' details.
     *
     * @param event the optional event to cancel from
     * @param participant the student or staff member that cancels
     * @return a confirmation message that the GUI can display directly
     * @throws com.sitogether.exception.RegistrationException for a
     *         mandatory event (enrollment cannot be cancelled here) or
     *         when the participant has no active place
     */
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

    /**
     * Enrolls every eligible participant in a mandatory event.
     *
     * <p>Every eligible student and staff member is enrolled
     * automatically with a confirmed place; no waitlist is used. The
     * {@link java.util.HashSet} keeps the IDs of everyone who already
     * has an active place in this event, so nobody can be enrolled
     * twice even if this method were called again for the same event.
     *
     * @param event the mandatory event whose audience is enrolled
     * @param students all students of the application
     * @param staff all staff members of the application
     */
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

    /**
     * Finds the confirmed registration of a participant, used for
     * attendance recording. The generic {@link CollectionSearchUtil#findFirst}
     * utility does the linear search, so no manual loop is needed here.
     *
     * @param event the event to search in
     * @param participantId the SIT ID of the participant (case-insensitive)
     * @return the confirmed registration, or {@code null} when the
     *         participant has no confirmed place
     */
    public Registration findRegistration(Event event, String participantId) {
        return CollectionSearchUtil.findFirst(event.getRegistrations(),
                registration -> registration.getParticipant().getParticipantId()
                        .equalsIgnoreCase(participantId)
                        && registration.getStatus() == RegistrationStatus.CONFIRMED);
    }
}

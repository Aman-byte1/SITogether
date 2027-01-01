package com.sitogether.model;

import com.sitogether.enums.AttendanceStatus;
import com.sitogether.enums.RegistrationStatus;

/**
 * A registration connects one participant (student or staff) with one
 * event.
 *
 * <p>It stores the registration status (confirmed, waitlisted or
 * cancelled) and the attendance status of the participant. The
 * registration object lives in the event's registration list, whose
 * order is preserved by the database, so the FIFO waitlist order
 * survives restarts.
 */
public class Registration {
    private Participant participant;
    private RegistrationStatus status;
    private AttendanceStatus attendanceStatus;

    /**
     * Creates a registration with the given status; attendance starts
     * as not recorded.
     *
     * @param participant the participant that holds this registration
     * @param status the initial registration status
     */
    public Registration(Participant participant, RegistrationStatus status) {
        this.participant = participant;
        this.status = status;
        this.attendanceStatus = AttendanceStatus.NOT_RECORDED;
    }

    /**
     * Returns the participant this registration belongs to.
     *
     * @return the registered participant
     */
    public Participant getParticipant() { return participant; }

    /**
     * Returns the current registration status.
     *
     * @return the registration status
     */
    public RegistrationStatus getStatus() { return status; }

    /**
     * Returns the attendance record of this registration.
     *
     * @return the attendance status
     */
    public AttendanceStatus getAttendanceStatus() { return attendanceStatus; }

    /**
     * Updates the registration status, for example when a confirmed
     * participant cancels or a waitlisted participant is promoted.
     *
     * @param status the new registration status
     */
    public void setStatus(RegistrationStatus status) { this.status = status; }

    /**
     * Updates the attendance record of this registration.
     *
     * @param status the new attendance status
     */
    public void setAttendanceStatus(AttendanceStatus status) { this.attendanceStatus = status; }
}

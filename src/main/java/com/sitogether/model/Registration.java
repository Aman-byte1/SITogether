package com.sitogether.model;

import com.sitogether.enums.AttendanceStatus;
import com.sitogether.enums.RegistrationStatus;

// A registration connects one participant (student or staff) with one event.
// It stores the registration status and the attendance status.
public class Registration {
    private Participant participant;
    private RegistrationStatus status;
    private AttendanceStatus attendanceStatus;

    public Registration(Participant participant, RegistrationStatus status) {
        this.participant = participant;
        this.status = status;
        this.attendanceStatus = AttendanceStatus.NOT_RECORDED;
    }

    public Participant getParticipant() { return participant; }
    public RegistrationStatus getStatus() { return status; }
    public AttendanceStatus getAttendanceStatus() { return attendanceStatus; }

    public void setStatus(RegistrationStatus status) { this.status = status; }
    public void setAttendanceStatus(AttendanceStatus status) { this.attendanceStatus = status; }
}

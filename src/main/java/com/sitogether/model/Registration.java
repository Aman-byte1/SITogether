package com.sitogether.model;

import com.sitogether.enums.RegistrationStatus;
import com.sitogether.enums.AttendanceStatus;

public class Registration {
    private String registrationId;
    private Student student;
    private Event event;
    private RegistrationStatus status;
    private AttendanceStatus attendance;

    public Registration(String registrationId, Student student, Event event, RegistrationStatus status) {
        this.registrationId = registrationId;
        this.student = student;
        this.event = event;
        this.status = status;
        this.attendance = AttendanceStatus.EXCUSED;
    }

    public String getRegistrationId() {
        return registrationId;
    }

    public Student getStudent() {
        return student;
    }

    public Event getEvent() {
        return event;
    }

    public RegistrationStatus getStatus() {
        return status;
    }

    public void setStatus(RegistrationStatus status) {
        this.status = status;
    }

    public AttendanceStatus getAttendance() {
        return attendance;
    }

    public void setAttendance(AttendanceStatus attendance) {
        this.attendance = attendance;
    }
}
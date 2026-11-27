package com.sitogether.service;

import com.sitogether.model.Event;
import com.sitogether.model.Registration;
import com.sitogether.model.Student;
import com.sitogether.enums.RegistrationStatus;
import com.sitogether.enums.AttendanceStatus;
import java.util.UUID;
import com.sitogether.enums.EventScope;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class RegistrationManager {
    private List<Registration> registrations;

    public RegistrationManager() {
        this.registrations = new ArrayList<>();
    }

    public void registerStudent(Student student, Event event) {
        String registrationId = UUID.randomUUID().toString();
        Registration registration = new Registration(registrationId, student, event, RegistrationStatus.ACTIVE);
        registrations.add(registration);

        // Automatic mandatory enrollment
        if (event.getScope() == EventScope.MANDATORY) {
            registration.setStatus(RegistrationStatus.ACTIVE);
        }
    }

    public Optional<Registration> getRegistration(String registrationId) {
        return registrations.stream()
                .filter(r -> r.getRegistrationId().equals(registrationId))
                .findFirst();
    }

    public List<Registration> getRegistrationsByStudent(Student student) {
        List<Registration> result = new ArrayList<>();
        for (Registration r : registrations) {
            if (r.getStudent().getStudentId().equals(student.getStudentId())) {
                result.add(r);
            }
        }
        return result;
    }

    public List<Registration> getRegistrationsByEvent(Event event) {
        List<Registration> result = new ArrayList<>();
        for (Registration r : registrations) {
            if (r.getEvent().getEventId().equals(event.getEventId())) {
                result.add(r);
            }
        }
        return result;
    }

    public boolean unregisterStudent(String registrationId) {
        return registrations.removeIf(r -> r.getRegistrationId().equals(registrationId));
    }

    public List<Registration> getWaitlistEntries(Event event) {
        List<Registration> waitlist = new ArrayList<>();
        for (Registration r : registrations) {
            if (r.getEvent().getEventId().equals(event.getEventId())
                    && r.getStatus() == RegistrationStatus.WAITLIST) {
                waitlist.add(r);
            }
        }
        return waitlist;
    }

    public int getEnrolledCount(Event event) {
        int count = 0;
        for (Registration r : registrations) {
            if (r.getEvent().getEventId().equals(event.getEventId())
                    && r.getStatus() == RegistrationStatus.ACTIVE) {
                count++;
            }
        }
        return count;
    }

    public void markAttendance(String registrationId, AttendanceStatus status) {
        Optional<Registration> optReg = getRegistration(registrationId);
        if (optReg.isPresent()) {
            optReg.get().setAttendance(status);
        }
    }

    public AttendanceStatus getAttendance(String registrationId) {
        Optional<Registration> optReg = getRegistration(registrationId);
        if (optReg.isPresent()) {
            return optReg.get().getAttendance();
        }
        return null;
    }

    public RegistrationStatus getRegistrationStatus(String registrationId) {
        Optional<Registration> optReg = getRegistration(registrationId);
        if (optReg.isPresent()) {
            return optReg.get().getStatus();
        }
        return null;
    }

    public int getTotalRegistrationCount() {
        return registrations.size();
    }
}
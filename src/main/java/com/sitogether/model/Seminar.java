package com.sitogether.model;

import com.sitogether.enums.EventScope;
import com.sitogether.enums.ParticipationType;
import com.sitogether.enums.StaffRole;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

// A seminar is a formal talk or presentation, often with a guest speaker.
public class Seminar extends Event {
    public Seminar(String eventId, String title, String description, LocalDate date,
                   LocalTime startTime, LocalTime endTime, int capacity,
                   ParticipationType participationType, EventScope eventScope,
                   String targetDepartment, int targetYear, List<StaffRole> targetStaffRoles,
                   Room room, GuestSpeaker guestSpeaker) {
        super(eventId, title, description, date, startTime, endTime, capacity,
                participationType, eventScope, targetDepartment, targetYear,
                targetStaffRoles, room, guestSpeaker);
    }

    @Override
    public String getEventType() {
        return "Seminar";
    }
}

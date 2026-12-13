package com.sitogether.model;

import com.sitogether.enums.EventScope;
import com.sitogether.enums.ParticipationType;
import com.sitogether.enums.StaffRole;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

// A workshop is a practical hands-on session, for example a coding workshop.
public class Workshop extends Event {
    public Workshop(String eventId, String title, String description, LocalDate date,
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
        return "Workshop";
    }
}

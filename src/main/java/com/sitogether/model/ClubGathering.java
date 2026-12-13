package com.sitogether.model;

import com.sitogether.enums.EventScope;
import com.sitogether.enums.ParticipationType;
import com.sitogether.enums.StaffRole;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

// A club gathering is an informal meeting of a student club.
public class ClubGathering extends Event {
    public ClubGathering(String eventId, String title, String description, LocalDate date,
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
        return "Club Gathering";
    }
}

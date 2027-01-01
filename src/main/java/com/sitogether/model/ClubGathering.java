package com.sitogether.model;

import com.sitogether.enums.EventScope;
import com.sitogether.enums.ParticipationType;
import com.sitogether.enums.StaffRole;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * A club gathering is an informal meeting of a student club.
 *
 * <p>It is one of the three concrete event types of SITogether and
 * inherits all behavior (registrations, waitlist, rooms, resources)
 * from {@link Event}; only the event type name differs.
 */
public class ClubGathering extends Event {

    /**
     * Creates a new club gathering with the details shared by all event types.
     *
     * @param eventId the unique event ID, for example {@code "E3"}
     * @param title the event title shown in the lists
     * @param description a short description of the event
     * @param date the date of the event
     * @param startTime the start time of the event
     * @param endTime the end time of the event, must be after the start time
     * @param capacity the maximum number of participants
     * @param participationType whether participants are enrolled automatically or register themselves
     * @param eventScope the audience of the event
     * @param targetDepartment the target department for selected-student events, otherwise empty
     * @param targetYear the target academic year for selected-student events, {@code 0} for any year
     * @param targetStaffRoles the selected staff roles for staff audiences, empty for all roles
     * @param room the room the event takes place in
     * @param guestSpeaker the invited guest speaker, or {@code null} when there is none
     */
    public ClubGathering(String eventId, String title, String description, LocalDate date,
                         LocalTime startTime, LocalTime endTime, int capacity,
                         ParticipationType participationType, EventScope eventScope,
                         String targetDepartment, int targetYear, List<StaffRole> targetStaffRoles,
                         Room room, GuestSpeaker guestSpeaker) {
        super(eventId, title, description, date, startTime, endTime, capacity,
                participationType, eventScope, targetDepartment, targetYear,
                targetStaffRoles, room, guestSpeaker);
    }

    /**
     * Returns the event type name of this subclass.
     *
     * @return {@code "Club Gathering"}
     */
    @Override
    public String getEventType() {
        return "Club Gathering";
    }
}

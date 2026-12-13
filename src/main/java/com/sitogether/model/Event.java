package com.sitogether.model;

import com.sitogether.enums.EventScope;
import com.sitogether.enums.EventStatus;
import com.sitogether.enums.ParticipationType;
import com.sitogether.enums.RegistrationStatus;
import com.sitogether.enums.StaffRole;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

// Event is the abstract parent of all event types (Seminar, Workshop, ClubGathering).
// It stores the event details, the audience, the capacity and all registrations.
public abstract class Event {
    private String eventId;
    private String title;
    private String description;
    private LocalDate date;
    private LocalTime startTime;
    private LocalTime endTime;
    private int capacity;
    private ParticipationType participationType;
    private EventScope eventScope;
    private String targetDepartment;
    private int targetYear;
    private List<StaffRole> targetStaffRoles;
    private Room room;
    private GuestSpeaker guestSpeaker;
    private EventStatus status;
    private ArrayList<Registration> registrations;

    public Event(String eventId, String title, String description, LocalDate date,
                 LocalTime startTime, LocalTime endTime, int capacity,
                 ParticipationType participationType, EventScope eventScope,
                 String targetDepartment, int targetYear, List<StaffRole> targetStaffRoles,
                 Room room, GuestSpeaker guestSpeaker) {
        this.eventId = eventId;
        this.title = title;
        this.description = description;
        this.date = date;
        this.startTime = startTime;
        this.endTime = endTime;
        this.capacity = capacity;
        this.participationType = participationType;
        this.eventScope = eventScope;
        this.targetDepartment = targetDepartment;
        this.targetYear = targetYear;
        // Copy the staff roles into our own list so the event owns its data.
        // An empty list means "all staff" or "no staff", depending on the scope.
        this.targetStaffRoles = new ArrayList<>();
        if (targetStaffRoles != null) {
            this.targetStaffRoles.addAll(targetStaffRoles);
        }
        this.room = room;
        this.guestSpeaker = guestSpeaker;
        this.status = EventStatus.UPCOMING;
        this.registrations = new ArrayList<>();
    }

    // Each event subclass says what kind of event it is.
    public abstract String getEventType();

    public String getEventId() { return eventId; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public LocalDate getDate() { return date; }
    public LocalTime getStartTime() { return startTime; }
    public LocalTime getEndTime() { return endTime; }
    public int getCapacity() { return capacity; }
    public ParticipationType getParticipationType() { return participationType; }
    public EventScope getEventScope() { return eventScope; }
    public String getTargetDepartment() { return targetDepartment; }
    public int getTargetYear() { return targetYear; }
    public List<StaffRole> getTargetStaffRoles() { return targetStaffRoles; }
    public Room getRoom() { return room; }
    public GuestSpeaker getGuestSpeaker() { return guestSpeaker; }
    public EventStatus getStatus() { return status; }
    public ArrayList<Registration> getRegistrations() { return registrations; }

    // Setters are used by the coordinator when updating an event.
    public void setTitle(String title) { this.title = title; }
    public void setDescription(String description) { this.description = description; }
    public void setDate(LocalDate date) { this.date = date; }
    public void setStartTime(LocalTime startTime) { this.startTime = startTime; }
    public void setEndTime(LocalTime endTime) { this.endTime = endTime; }
    public void setCapacity(int capacity) { this.capacity = capacity; }
    public void setRoom(Room room) { this.room = room; }
    public void setStatus(EventStatus status) { this.status = status; }
    // Used by the coordinator when adding, replacing or removing a guest speaker
    // after the event was published.
    public void setGuestSpeaker(GuestSpeaker speaker) { this.guestSpeaker = speaker; }

    public int getConfirmedCount() {
        int count = 0;
        for (Registration registration : registrations) {
            if (registration.getStatus() == RegistrationStatus.CONFIRMED) count++;
        }
        return count;
    }

    public int getAvailableSeats() {
        return capacity - getConfirmedCount();
    }

    public int getWaitlistCount() {
        int count = 0;
        for (Registration registration : registrations) {
            if (registration.getStatus() == RegistrationStatus.WAITLISTED) count++;
        }
        return count;
    }

    // ---------- Audience rules ----------

    // Checks if a student matches the student part of this event's audience.
    public boolean isStudentEligible(Student student) {
        return isStudentMatching(eventScope, targetDepartment, targetYear, student);
    }

    // Checks if a staff member matches the staff part of this event's audience.
    public boolean isStaffEligible(Staff staff) {
        return isStaffMatching(eventScope, targetStaffRoles, staff);
    }

    public String describeAudience() {
        return describeAudience(eventScope, targetDepartment, targetYear, targetStaffRoles);
    }

    // The three methods below are static so the counting code in EventManager
    // can use exactly the same rules before an event object exists.
    // That way the eligibility rules are written only once.

    public static boolean isStudentMatching(EventScope scope, String targetDepartment,
                                            int targetYear, Student student) {
        if (scope == EventScope.ALL_STUDENTS || scope == EventScope.STUDENTS_AND_STAFF) {
            return true;
        }
        if (scope == EventScope.SELECTED_STUDENTS) {
            boolean departmentMatches = targetDepartment.equalsIgnoreCase(student.getDepartment());
            boolean yearMatches = targetYear == 0 || targetYear == student.getYear();
            return departmentMatches && yearMatches;
        }
        return false; // the event is only for staff members
    }

    public static boolean isStaffMatching(EventScope scope, List<StaffRole> staffRoles, Staff staff) {
        if (scope == EventScope.ALL_STAFF) return true;
        if (scope == EventScope.SELECTED_STAFF_ROLES) return staffRoles.contains(staff.getRole());
        if (scope == EventScope.STUDENTS_AND_STAFF) {
            // An empty role list means every staff member is invited.
            return staffRoles.isEmpty() || staffRoles.contains(staff.getRole());
        }
        return false; // the event is only for students
    }

    public static String describeAudience(EventScope scope, String targetDepartment,
                                          int targetYear, List<StaffRole> staffRoles) {
        switch (scope) {
            case ALL_STUDENTS:
                return "All SIT students";
            case SELECTED_STUDENTS:
                return targetDepartment + " students, "
                        + (targetYear == 0 ? "any year" : "Year " + targetYear);
            case ALL_STAFF:
                return "All staff members";
            case SELECTED_STAFF_ROLES:
                return "Staff roles: " + rolesAsText(staffRoles);
            case STUDENTS_AND_STAFF:
                return "All students and "
                        + (staffRoles.isEmpty() ? "all staff" : "staff (" + rolesAsText(staffRoles) + ")");
            default:
                return scope.name();
        }
    }

    // Turns a list of roles into one readable line, for example "Librarian, Chef".
    private static String rolesAsText(List<StaffRole> roles) {
        String text = "";
        for (int i = 0; i < roles.size(); i++) {
            if (i > 0) text += ", ";
            text += roles.get(i).getDisplayName();
        }
        return text;
    }

    // ---------- Registrations ----------

    // Looks for an active (confirmed or waitlisted) registration of one participant.
    public Registration findRegistration(String participantId) {
        for (Registration registration : registrations) {
            if (registration.getParticipant().getParticipantId().equalsIgnoreCase(participantId)
                    && registration.getStatus() != RegistrationStatus.CANCELLED) {
                return registration;
            }
        }
        return null;
    }

    public Registration addRegistration(Participant participant, RegistrationStatus status) {
        Registration registration = new Registration(participant, status);
        registrations.add(registration);
        return registration;
    }

    // Cancels the active registration of a participant.
    // If a confirmed participant cancels, the first waitlisted participant is promoted,
    // but only while the event is still upcoming. Completed and cancelled events
    // never promote waitlisted participants.
    // Returns the promoted participant, or null if nobody was promoted.
    public Participant cancelRegistration(String participantId) {
        for (Registration registration : registrations) {
            if (registration.getParticipant().getParticipantId().equalsIgnoreCase(participantId)
                    && registration.getStatus() == RegistrationStatus.CONFIRMED) {
                registration.setStatus(RegistrationStatus.CANCELLED);
                if (status == EventStatus.UPCOMING) {
                    return promoteFirstWaitingParticipant();
                }
                return null;
            }
        }
        for (Registration registration : registrations) {
            if (registration.getParticipant().getParticipantId().equalsIgnoreCase(participantId)
                    && registration.getStatus() == RegistrationStatus.WAITLISTED) {
                registration.setStatus(RegistrationStatus.CANCELLED);
                return null;
            }
        }
        return null;
    }

    // The waitlist as a FIFO queue (first in, first out). The Queue is
    // built fresh from the registration list on every call, so it can never
    // drift out of sync with the registrations that are saved in the
    // database. ArrayDeque was chosen because it is Java's standard,
    // efficient Queue implementation.
    public Queue<Registration> waitlistQueue() {
        Queue<Registration> waitlist = new ArrayDeque<>();
        for (Registration registration : registrations) {
            if (registration.getStatus() == RegistrationStatus.WAITLISTED) {
                waitlist.add(registration);
            }
        }
        return waitlist;
    }

    // Promotes the earliest waitlisted registration (FIFO: first in, first out).
    // The promotion takes the head of the waitlist queue - the participant
    // who has been waiting the longest.
    private Participant promoteFirstWaitingParticipant() {
        Registration firstWaiting = waitlistQueue().poll();
        if (firstWaiting != null) {
            firstWaiting.setStatus(RegistrationStatus.CONFIRMED);
            return firstWaiting.getParticipant();
        }
        return null;
    }

    // Returns the position of a participant in the waitlist (1 = first), or -1.
    public int getWaitlistPosition(String participantId) {
        int position = 0;
        for (Registration registration : registrations) {
            if (registration.getStatus() == RegistrationStatus.WAITLISTED) {
                position++;
                if (registration.getParticipant().getParticipantId().equalsIgnoreCase(participantId)) {
                    return position;
                }
            }
        }
        return -1;
    }
}

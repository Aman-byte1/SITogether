package com.sitogether.model;

import com.sitogether.enums.EventPriority;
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

/**
 * Event is the abstract parent of all event types ({@link Seminar
 * Seminar}, {@link Workshop Workshop}, {@link ClubGathering ClubGathering}).
 *
 * <p>It stores the event details, the audience, the capacity, the
 * schedule and all registrations, and owns the business rules that the
 * three subclasses share: the audience checks, the registration list,
 * the FIFO waitlist (a {@link java.util.Queue} built from the
 * registrations) and the promotion of the first waitlisted participant
 * when a confirmed place is cancelled.
 *
 * <p>Besides its main room, an event can reserve additional rooms of a
 * coordinator-approved multi-room arrangement, hold an {@link
 * com.sitogether.enums.EventPriority} for the scheduling suggestions
 * and carry the resource requests of professor's comment 1.
 */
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

    // How important the schedule of this event is (professor's comment 2).
    // Every event defaults to NORMAL; existing events loaded from an older
    // database get NORMAL too (the migration fills the new column).
    private EventPriority priority = EventPriority.NORMAL;

    // Additional rooms reserved together with the main room. Used when one
    // room cannot hold all participants and the coordinator approves a
    // multi-room arrangement suggested by the SchedulingManager.
    // The main room stays in the "room" field, so the database migration
    // and all existing code keep working unchanged.
    private final ArrayList<Room> additionalRooms = new ArrayList<>();

    // The resources requested for this event (professor's comment 1),
    // with the allocation that was really possible for each request.
    private final ArrayList<ResourceRequest> resourceRequests = new ArrayList<>();

    /**
     * Creates an event with all details shared by the three subclasses.
     *
     * <p>The staff role list is copied into the event's own list so the
     * event owns its data; an empty list means "all staff" or "no
     * staff", depending on the scope. The event starts as {@link
     * com.sitogether.enums.EventStatus#UPCOMING} with no registrations.
     *
     * @param eventId the unique event ID, for example {@code "E1"}
     * @param title the event title shown in the lists
     * @param description a short description of the event
     * @param date the date of the event
     * @param startTime the start time of the event
     * @param endTime the end time of the event, must be after the start time
     * @param capacity the maximum number of participants (for mandatory
     *                 events the number of eligible participants)
     * @param participationType whether participants are enrolled automatically or register themselves
     * @param eventScope the audience of the event
     * @param targetDepartment the target department for selected-student events, otherwise empty
     * @param targetYear the target academic year for selected-student events, {@code 0} for any year
     * @param targetStaffRoles the selected staff roles for staff audiences, empty for all roles
     * @param room the main room the event takes place in
     * @param guestSpeaker the invited guest speaker, or {@code null} when there is none
     */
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

    /**
     * Returns the event type name of this subclass. Each event subclass
     * says what kind of event it is.
     *
     * @return {@code "Seminar"}, {@code "Workshop"} or {@code "Club Gathering"}
     */
    public abstract String getEventType();

    /**
     * Returns the unique ID of this event.
     *
     * @return the event ID, for example {@code "E1"}
     */
    public String getEventId() { return eventId; }

    /**
     * Returns the title of this event.
     *
     * @return the event title
     */
    public String getTitle() { return title; }

    /**
     * Returns the description of this event.
     *
     * @return the event description
     */
    public String getDescription() { return description; }

    /**
     * Returns the date of this event.
     *
     * @return the event date
     */
    public LocalDate getDate() { return date; }

    /**
     * Returns the start time of this event.
     *
     * @return the start time
     */
    public LocalTime getStartTime() { return startTime; }

    /**
     * Returns the end time of this event.
     *
     * @return the end time
     */
    public LocalTime getEndTime() { return endTime; }

    /**
     * Returns the maximum number of participants. For mandatory events
     * this equals the number of eligible participants and grows by one
     * for each new eligible profile.
     *
     * @return the event capacity
     */
    public int getCapacity() { return capacity; }

    /**
     * Returns whether participants are enrolled automatically or
     * register themselves.
     *
     * @return the participation type
     */
    public ParticipationType getParticipationType() { return participationType; }

    /**
     * Returns the audience definition of this event.
     *
     * @return the event scope
     */
    public EventScope getEventScope() { return eventScope; }

    /**
     * Returns the target department of selected-student events.
     *
     * @return the department code, or an empty string when the event is not restricted
     */
    public String getTargetDepartment() { return targetDepartment; }

    /**
     * Returns the target academic year of selected-student events.
     *
     * @return the academic year, or {@code 0} for any year
     */
    public int getTargetYear() { return targetYear; }

    /**
     * Returns the selected staff roles of staff audiences.
     *
     * @return the list of staff roles; empty means all roles
     */
    public List<StaffRole> getTargetStaffRoles() { return targetStaffRoles; }

    /**
     * Returns the main room of this event.
     *
     * @return the main room of the event
     */
    public Room getRoom() { return room; }

    /**
     * Returns the guest speaker of this event.
     *
     * @return the speaker, or {@code null} when there is none
     */
    public GuestSpeaker getGuestSpeaker() { return guestSpeaker; }

    /**
     * Returns the life cycle state of this event.
     *
     * @return the event status
     */
    public EventStatus getStatus() { return status; }

    /**
     * Returns all registrations of this event in database order, which
     * keeps the FIFO waitlist order correct after restarts.
     *
     * @return the registration list of the event
     */
    public ArrayList<Registration> getRegistrations() { return registrations; }
    /**
     * Returns the scheduling priority of this event.
     *
     * @return the event priority, never {@code null}
     */
    public EventPriority getPriority() { return priority; }

    /**
     * Returns the additional rooms of a coordinator-approved multi-room
     * arrangement (the main room stays in {@link #getRoom()}).
     *
     * @return the list of additional rooms; empty for single-room events
     */
    public List<Room> getAdditionalRooms() { return additionalRooms; }

    /**
     * Returns the resource requests of this event with the allocation
     * that was really possible for each request.
     *
     * @return the list of resource requests; empty when none were made
     */
    public List<ResourceRequest> getResourceRequests() { return resourceRequests; }

    /**
     * Returns all rooms this event reserves: the main room first, then
     * the additional rooms. Duplicate names are filtered out so a room
     * can never be reserved twice by the same event.
     *
     * @return the list of rooms reserved by this event
     */
    public List<Room> getRooms() {
        ArrayList<Room> all = new ArrayList<>();
        if (room != null) {
            all.add(room);
        }
        for (Room additional : additionalRooms) {
            if (additional == null) continue;
            boolean sameAsMain = room != null
                    && additional.getRoomName().equals(room.getRoomName());
            boolean alreadyListed = false;
            for (Room listed : all) {
                if (listed.getRoomName().equals(additional.getRoomName())) {
                    alreadyListed = true;
                    break;
                }
            }
            if (!sameAsMain && !alreadyListed) {
                all.add(additional);
            }
        }
        return all;
    }

    /**
     * Returns the combined number of seats of all rooms this event uses.
     *
     * @return the total capacity of the main room plus the additional rooms
     */
    public int getTotalRoomCapacity() {
        int total = 0;
        for (Room reservedRoom : getRooms()) {
            total += reservedRoom.getCapacity();
        }
        return total;
    }

    // Setters are used by the coordinator when updating an event.

    /**
     * Updates the title of this event (used by the coordinator form).
     *
     * @param title the new event title
     */
    public void setTitle(String title) { this.title = title; }

    /**
     * Updates the description of this event (used by the coordinator form).
     *
     * @param description the new event description
     */
    public void setDescription(String description) { this.description = description; }

    /**
     * Updates the date of this event (used by the coordinator form).
     *
     * @param date the new event date
     */
    public void setDate(LocalDate date) { this.date = date; }

    /**
     * Updates the start time of this event (used by the coordinator form).
     *
     * @param startTime the new start time
     */
    public void setStartTime(LocalTime startTime) { this.startTime = startTime; }

    /**
     * Updates the end time of this event (used by the coordinator form).
     *
     * @param endTime the new end time
     */
    public void setEndTime(LocalTime endTime) { this.endTime = endTime; }

    /**
     * Updates the capacity of this event. Only possible for optional
     * events; for mandatory events the capacity follows the eligible audience.
     *
     * @param capacity the new maximum number of participants
     */
    public void setCapacity(int capacity) { this.capacity = capacity; }

    /**
     * Replaces the main room of this event (used by the coordinator
     * form and by {@link com.sitogether.app.AppContext} when resolving
     * rooms against the fresh database state).
     *
     * @param room the new main room
     */
    public void setRoom(Room room) { this.room = room; }

    /**
     * Updates the life cycle state of this event.
     *
     * @param status the new event status
     */
    public void setStatus(EventStatus status) { this.status = status; }

    /**
     * Sets the scheduling priority of this event. Used by the
     * coordinator form and by the DAO when loading an event; {@code
     * null} falls back to {@link com.sitogether.enums.EventPriority#NORMAL}.
     *
     * @param priority the new priority, or {@code null} for the default
     */
    public void setPriority(EventPriority priority) {
        this.priority = priority == null ? EventPriority.NORMAL : priority;
    }

    /**
     * Replaces the additional rooms with the given list. A room that is
     * already the main room or already in the list is skipped, so the same
     * room can never be reserved twice by one event.
     *
     * @param rooms the new list of additional rooms, or {@code null} to clear them
     */
    public void setAdditionalRooms(List<Room> rooms) {
        additionalRooms.clear();
        if (rooms == null) return;
        for (Room newRoom : rooms) {
            addAdditionalRoom(newRoom);
        }
    }

    /**
     * Adds one additional room, skipping {@code null} and duplicates (a
     * room that is already the main room or already in the additional
     * list). Used when loading the multi-room events from the database.
     *
     * @param newRoom the room to add as an additional room
     */
    public void addAdditionalRoom(Room newRoom) {
        if (newRoom == null) return;
        for (Room existing : getRooms()) {
            if (existing.getRoomName().equals(newRoom.getRoomName())) {
                return; // already the main room or already listed
            }
        }
        additionalRooms.add(newRoom);
    }

    /**
     * Replaces the resource requests of this event. Used by the event
     * form and by {@link com.sitogether.app.AppContext} when the
     * resolved requests are attached.
     *
     * @param requests the new list of requests, or {@code null} to clear them
     */
    public void setResourceRequests(List<ResourceRequest> requests) {
        resourceRequests.clear();
        if (requests != null) {
            resourceRequests.addAll(requests);
        }
    }

    /**
     * Adds, replaces or removes the guest speaker. Used by the
     * coordinator when changing the speaker after the event was published.
     *
     * @param speaker the new guest speaker, or {@code null} to remove the speaker
     */
    public void setGuestSpeaker(GuestSpeaker speaker) { this.guestSpeaker = speaker; }

    /**
     * Counts the confirmed registrations of this event.
     *
     * @return the number of participants with a confirmed place
     */
    public int getConfirmedCount() {
        int count = 0;
        for (Registration registration : registrations) {
            if (registration.getStatus() == RegistrationStatus.CONFIRMED) count++;
        }
        return count;
    }

    /**
     * Counts the free places of this event (capacity minus confirmed
     * participants). Only meaningful for optional events.
     *
     * @return the number of available seats
     */
    public int getAvailableSeats() {
        return capacity - getConfirmedCount();
    }

    /**
     * Counts the participants currently waiting on the FIFO waitlist
     * of this event.
     *
     * @return the number of waitlisted participants
     */
    public int getWaitlistCount() {
        int count = 0;
        for (Registration registration : registrations) {
            if (registration.getStatus() == RegistrationStatus.WAITLISTED) count++;
        }
        return count;
    }

    // ---------- Audience rules ----------

    /**
     * Checks if a student matches the student part of this event's audience.
     *
     * @param student the student to check
     * @return {@code true} when the student is inside the audience
     */
    public boolean isStudentEligible(Student student) {
        return isStudentMatching(eventScope, targetDepartment, targetYear, student);
    }

    /**
     * Checks if a staff member matches the staff part of this event's audience.
     *
     * @param staff the staff member to check
     * @return {@code true} when the staff member is inside the audience
     */
    public boolean isStaffEligible(Staff staff) {
        return isStaffMatching(eventScope, targetStaffRoles, staff);
    }

    /**
     * Returns a readable description of this event's audience, for
     * example {@code "All SIT students"} or {@code "AI students, Year 2"}.
     *
     * @return the audience described in one line
     */
    public String describeAudience() {
        return describeAudience(eventScope, targetDepartment, targetYear, targetStaffRoles);
    }

    // The three methods below are static so the counting code in EventManager
    // can use exactly the same rules before an event object exists.
    // That way the eligibility rules are written only once.

    /**
     * Applies the student part of the audience rules without an event
     * object, so the counting code in {@link
     * com.sitogether.service.EventManager} uses exactly the same rules
     * while the coordinator is still filling in the form.
     *
     * @param scope the audience scope of the planned event
     * @param targetDepartment the target department for selected students
     * @param targetYear the target academic year, {@code 0} for any year
     * @param student the student to check
     * @return {@code true} when the student matches the student part of the audience
     */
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

    /**
     * Applies the staff part of the audience rules without an event
     * object; an empty role list means every staff member is invited.
     *
     * @param scope the audience scope of the planned event
     * @param staffRoles the selected staff roles for the audience
     * @param staff the staff member to check
     * @return {@code true} when the staff member matches the staff part of the audience
     */
    public static boolean isStaffMatching(EventScope scope, List<StaffRole> staffRoles, Staff staff) {
        if (scope == EventScope.ALL_STAFF) return true;
        if (scope == EventScope.SELECTED_STAFF_ROLES) return staffRoles.contains(staff.getRole());
        if (scope == EventScope.STUDENTS_AND_STAFF) {
            // An empty role list means every staff member is invited.
            return staffRoles.isEmpty() || staffRoles.contains(staff.getRole());
        }
        return false; // the event is only for students
    }

    /**
     * Describes the audience of a planned event in one readable line,
     * using the same rules as {@link #describeAudience()}.
     *
     * @param scope the audience scope of the event
     * @param targetDepartment the target department for selected students
     * @param targetYear the target academic year, {@code 0} for any year
     * @param staffRoles the selected staff roles
     * @return the audience described in one line, for example {@code "All SIT students"}
     */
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

    /**
     * Looks for an active (confirmed or waitlisted) registration of one
     * participant in this event.
     *
     * @param participantId the SIT ID of the participant to look for
     * @return the active registration, or {@code null} when the
     *         participant has no active place (a cancelled registration
     *         does not count)
     */
    public Registration findRegistration(String participantId) {
        for (Registration registration : registrations) {
            if (registration.getParticipant().getParticipantId().equalsIgnoreCase(participantId)
                    && registration.getStatus() != RegistrationStatus.CANCELLED) {
                return registration;
            }
        }
        return null;
    }

    /**
     * Adds a registration for the given participant with the given
     * status and appends it to the event's registration list.
     *
     * <p>The status (confirmed or waitlisted) is decided by the caller
     * ({@link com.sitogether.service.RegistrationManager}) after
     * checking the free seats.
     *
     * @param participant the participant that receives the place
     * @param status the status of the new registration
     * @return the created {@link Registration}
     */
    public Registration addRegistration(Participant participant, RegistrationStatus status) {
        Registration registration = new Registration(participant, status);
        registrations.add(registration);
        return registration;
    }

    /**
     * Cancels the active registration of a participant.
     *
     * <p>If a confirmed participant cancels, the first waitlisted
     * participant is promoted, but only while the event is still
     * upcoming. Completed and cancelled events never promote waitlisted
     * participants.
     *
     * @param participantId the SIT ID of the participant whose place is cancelled
     * @return the promoted participant, or {@code null} if nobody was promoted
     */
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

    /**
     * Returns the waitlist of this event as a FIFO queue (first in,
     * first out).
     *
     * <p>The queue is built fresh from the registration list on every
     * call, so it can never drift out of sync with the registrations
     * that are saved in the database. {@link java.util.ArrayDeque} was
     * chosen because it is Java's standard, efficient {@link
     * java.util.Queue} implementation; the head of the queue is the
     * participant who has been waiting the longest.
     *
     * @return the waitlist queue with the earliest registration first
     */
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

    /**
     * Returns the position of a participant in the FIFO waitlist of
     * this event.
     *
     * @param participantId the SIT ID of the participant
     * @return the waitlist position (1 = first in the queue), or {@code
     *         -1} when the participant is not waitlisted
     */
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

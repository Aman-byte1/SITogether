package com.sitogether.service;

import com.sitogether.enums.EventScope;
import com.sitogether.enums.EventStatus;
import com.sitogether.enums.ParticipationType;
import com.sitogether.enums.RegistrationStatus;
import com.sitogether.enums.StaffRole;
import com.sitogether.exception.EventNotFoundException;
import com.sitogether.model.Event;
import com.sitogether.model.Participant;
import com.sitogether.model.Staff;
import com.sitogether.model.Student;
import com.sitogether.util.CollectionSearchUtil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Keeps the lists of students, staff and events, publishes events and
 * answers questions about them.
 *
 * <p>The collections follow the Java Collection Framework idea: the
 * fields are declared with the interface types {@link java.util.List}
 * and {@link java.util.Map}, and only the constructor chooses the
 * concrete implementation (ArrayList / HashMap). The HashMap is a real
 * index: it finds an event by its exact ID without walking the whole
 * list, and it is rebuilt whenever AppContext reloads fresh data from
 * SQLite so it can never drift out of sync.
 */
public class EventManager {
    private final List<Event> events;
    private final List<Student> students;
    private final List<Staff> staff;
    private final RegistrationManager registrationManager;

    // Index: event ID (uppercase) -> the event object. Used for every
    // exact-ID lookup (findById / requireEvent).
    private final Map<String, Event> eventsById = new HashMap<>();

    /**
     * Creates an event manager working on the given shared lists.
     *
     * @param events the events list of the application
     * @param students the students list of the application
     * @param staff the staff list of the application
     * @param registrationManager the registration rules used when publishing
     */
    public EventManager(List<Event> events, List<Student> students,
                        List<Staff> staff, RegistrationManager registrationManager) {
        this.events = events;
        this.students = students;
        this.staff = staff;
        this.registrationManager = registrationManager;
        rebuildIndex();
    }

    /**
     * Returns the events this manager works with.
     *
     * @return the events list of the application
     */
    public List<Event> getEvents() { return events; }

    /**
     * Rebuilds the HashMap index from the current events list after a
     * reload from SQLite, so the ID lookups always match the loaded data.
     */
    public synchronized void rebuildIndex() {
        eventsById.clear();
        for (Event event : events) {
            eventsById.put(event.getEventId().toUpperCase(), event);
        }
    }

    /**
     * Adds a new event to the list and to the ID index.
     *
     * <p>If the event is mandatory, every eligible student and staff
     * member is enrolled automatically (with a confirmed place, no
     * waitlist).
     *
     * @param event the event to publish
     */
    public synchronized void publish(Event event) {
        if (event.getParticipationType() == ParticipationType.MANDATORY) {
            registrationManager.enrollMandatoryParticipants(event, students, staff);
        }
        events.add(event);
        eventsById.put(event.getEventId().toUpperCase(), event);
    }

    /**
     * Enrolls a newly created participant in every upcoming mandatory
     * event they are eligible for.
     *
     * <p>The eligibility rules of each event itself are used, so the
     * audience logic is written only once. For mandatory events the
     * capacity equals the number of eligible participants, so the
     * capacity grows by one for each new enrollment and the participant
     * count is never larger than the capacity.
     *
     * @param newParticipant the student or staff member that was just created
     * @return the list of events the participant was enrolled in
     */
    public synchronized List<Event> enrollNewParticipantInMandatoryEvents(Participant newParticipant) {
        List<Event> enrolledEvents = new ArrayList<>();
        for (Event event : events) {
            if (event.getStatus() != EventStatus.UPCOMING) continue;
            if (event.getParticipationType() != ParticipationType.MANDATORY) continue;
            if (!newParticipant.isEligibleFor(event)) continue;
            if (event.findRegistration(newParticipant.getParticipantId()) != null) continue;
            event.setCapacity(event.getCapacity() + 1);
            event.addRegistration(newParticipant, RegistrationStatus.CONFIRMED);
            enrolledEvents.add(event);
        }
        return enrolledEvents;
    }

    /**
     * Counts how many students match an audience.
     *
     * <p>Used while a coordinator is still filling in the form, before
     * the event object exists.
     *
     * @param scope the audience scope of the planned event
     * @param department the target department for selected students
     * @param year the target academic year, {@code 0} for any year
     * @return the number of matching students
     */
    public int countEligibleStudents(EventScope scope, String department, int year) {
        int count = 0;
        for (Student student : students) {
            if (Event.isStudentMatching(scope, department, year, student)) count++;
        }
        return count;
    }

    /**
     * Counts how many staff members match an audience.
     *
     * @param scope the audience scope of the planned event
     * @param staffRoles the selected staff roles for the audience
     * @return the number of matching staff members
     */
    public int countEligibleStaff(EventScope scope, List<StaffRole> staffRoles) {
        int count = 0;
        for (Staff member : staff) {
            if (Event.isStaffMatching(scope, staffRoles, member)) count++;
        }
        return count;
    }

    /**
     * Finds an event by its exact ID using the HashMap index (case does
     * not matter, exactly like the old linear search).
     *
     * @param eventId the event ID to look up
     * @return the matching event, or {@code null} when the ID is unknown
     */
    public synchronized Event findById(String eventId) {
        if (eventId == null) return null;
        return eventsById.get(eventId.toUpperCase());
    }

    /**
     * Same lookup as {@link #findById(String)}, but an unknown ID
     * throws the custom {@link EventNotFoundException} instead of
     * returning {@code null}.
     *
     * <p>Used wherever an operation cannot continue without the event
     * (registering, cancelling), so a wrong ID produces one clear error
     * message instead of a {@code NullPointerException} later. The
     * exception is unchecked; the {@code throws} clause documents the
     * intent.
     *
     * @param eventId the event ID to look up
     * @return the matching event, never {@code null}
     * @throws EventNotFoundException when no event with this ID exists
     */
    public synchronized Event requireEvent(String eventId) throws EventNotFoundException {
        Event event = findById(eventId);
        if (event == null) {
            throw new EventNotFoundException(
                    "No event exists with the ID \"" + eventId + "\".");
        }
        return event;
    }

    /**
     * Searches the events whose title contains the keyword
     * (case-insensitive).
     *
     * <p>An empty keyword returns all events, exactly like the "Show
     * all" button in the participant portal. The generic {@link
     * CollectionSearchUtil#findAll} utility does the work - this method
     * only builds the condition, so the search loop is written only
     * once in the project.
     *
     * @param keyword the partial title to search for, {@code null} or
     *                empty for all events
     * @return a new list with all matching events, in stored order
     */
    public synchronized List<Event> searchEventsByTitle(String keyword) {
        if (keyword == null || keyword.isEmpty()) {
            return new ArrayList<>(events);
        }
        String lowerKeyword = keyword.toLowerCase();
        return CollectionSearchUtil.findAll(events,
                event -> event.getTitle().toLowerCase().contains(lowerKeyword));
    }

    /**
     * Finds a student by their exact ID (case-insensitive). The generic
     * {@link CollectionSearchUtil#findFirst} utility does the loop; the
     * matching rule lives here.
     *
     * @param studentId the student ID to look up
     * @return the matching student, or {@code null} when the ID is unknown
     */
    public synchronized Student findStudent(String studentId) {
        return CollectionSearchUtil.findFirst(students,
                student -> student.getParticipantId().equalsIgnoreCase(studentId));
    }

    /**
     * Finds a staff member by their exact ID (case-insensitive). The
     * generic {@link CollectionSearchUtil#findFirst} utility does the
     * loop; the matching rule lives here.
     *
     * @param staffId the staff ID to look up
     * @return the matching staff member, or {@code null} when the ID is unknown
     */
    public synchronized Staff findStaff(String staffId) {
        return CollectionSearchUtil.findFirst(staff,
                member -> member.getParticipantId().equalsIgnoreCase(staffId));
    }

    /**
     * Returns the next free event ID in the readable {@code E1, E2,
     * E3, ...} format.
     *
     * <p>Uses the highest numeric suffix present in the events, so
     * concurrent or non-contiguous IDs never collide.
     *
     * @return the next unused event ID, for example {@code "E5"}
     */
    public synchronized String nextEventId() {
        int maxNumber = 0;
        for (Event event : events) {
            String id = event.getEventId();
            if (id != null && id.length() >= 2 && Character.toUpperCase(id.charAt(0)) == 'E') {
                try {
                    int value = Integer.parseInt(id.substring(1));
                    if (value > maxNumber) {
                        maxNumber = value;
                    }
                } catch (NumberFormatException ignored) {
                    // Ignore non-numeric IDs.
                }
            }
        }
        return "E" + (maxNumber + 1);
    }
}

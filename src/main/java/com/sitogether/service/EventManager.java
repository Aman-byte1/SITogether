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

// EventManager keeps the lists of students, staff and events,
// publishes events and answers questions about them.
//
// The collections here follow the Java Collection Framework idea: the
// fields are declared with the INTERFACE types List and Map, and only the
// constructors choose the concrete implementation (ArrayList / HashMap).
// The HashMap is a real index: it finds an event by its exact ID without
// walking the whole list, and it is rebuilt whenever AppContext reloads
// fresh data from SQLite so it can never drift out of sync.
public class EventManager {
    private final List<Event> events;
    private final List<Student> students;
    private final List<Staff> staff;
    private final RegistrationManager registrationManager;

    // Index: event ID (uppercase) -> the event object. Used for every
    // exact-ID lookup (findById / requireEvent).
    private final Map<String, Event> eventsById = new HashMap<>();

    public EventManager(List<Event> events, List<Student> students,
                        List<Staff> staff, RegistrationManager registrationManager) {
        this.events = events;
        this.students = students;
        this.staff = staff;
        this.registrationManager = registrationManager;
        rebuildIndex();
    }

    public List<Event> getEvents() { return events; }

    // Rebuilds the HashMap index from the current events list after a
    // reload from SQLite.
    public synchronized void rebuildIndex() {
        eventsById.clear();
        for (Event event : events) {
            eventsById.put(event.getEventId().toUpperCase(), event);
        }
    }

    // Adds a new event to the list and to the ID index. If the event is
    // mandatory, every eligible student and staff member is enrolled
    // automatically.
    public synchronized void publish(Event event) {
        if (event.getParticipationType() == ParticipationType.MANDATORY) {
            registrationManager.enrollMandatoryParticipants(event, students, staff);
        }
        events.add(event);
        eventsById.put(event.getEventId().toUpperCase(), event);
    }

    // When a new participant (a student or a staff member) is created after an
    // event was published, they are enrolled automatically in every upcoming
    // mandatory event they are eligible for. The eligibility rules of the event
    // itself are used, so the audience logic is written only once.
    // For mandatory events the capacity equals the number of eligible
    // participants, so the capacity grows by one for each new enrollment and
    // the participant count is never larger than the capacity.
    // Returns the list of events the participant was enrolled in.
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

    // Counts how many students match an audience. Used while a coordinator
    // is still answering questions, before the event object is created.
    public int countEligibleStudents(EventScope scope, String department, int year) {
        int count = 0;
        for (Student student : students) {
            if (Event.isStudentMatching(scope, department, year, student)) count++;
        }
        return count;
    }

    // Counts how many staff members match an audience.
    public int countEligibleStaff(EventScope scope, List<StaffRole> staffRoles) {
        int count = 0;
        for (Staff member : staff) {
            if (Event.isStaffMatching(scope, staffRoles, member)) count++;
        }
        return count;
    }

    // Finds an event by its exact ID with the HashMap index (case does not
    // matter, exactly like the old linear search). Returns null when the
    // ID is unknown.
    public synchronized Event findById(String eventId) {
        if (eventId == null) return null;
        return eventsById.get(eventId.toUpperCase());
    }

    // Same lookup as findById, but an unknown ID throws the custom
    // EventNotFoundException instead of returning null. Used wherever an
    // operation cannot continue without the event (registering, cancelling),
    // so a wrong ID produces one clear error message instead of a
    // NullPointerException later.
    // (The exception is unchecked; the "throws" clause documents the intent.)
    public synchronized Event requireEvent(String eventId) throws EventNotFoundException {
        Event event = findById(eventId);
        if (event == null) {
            throw new EventNotFoundException(
                    "No event exists with the ID \"" + eventId + "\".");
        }
        return event;
    }

    // Linear search for events whose title contains the keyword
    // (case-insensitive). An empty keyword returns all events, exactly
    // like the "Show all" button in the participant portal. The generic
    // findAll utility does the work - this method only builds the
    // condition, so the search loop is written only once in the project.
    public synchronized List<Event> searchEventsByTitle(String keyword) {
        if (keyword == null || keyword.isEmpty()) {
            return new ArrayList<>(events);
        }
        String lowerKeyword = keyword.toLowerCase();
        return CollectionSearchUtil.findAll(events,
                event -> event.getTitle().toLowerCase().contains(lowerKeyword));
    }

    // The participant lookups use the same generic findFirst utility with
    // a condition for each type: the loop lives in CollectionSearchUtil,
    // the rule ("same ID, ignoring case") lives here.
    public synchronized Student findStudent(String studentId) {
        return CollectionSearchUtil.findFirst(students,
                student -> student.getParticipantId().equalsIgnoreCase(studentId));
    }

    public synchronized Staff findStaff(String staffId) {
        return CollectionSearchUtil.findFirst(staff,
                member -> member.getParticipantId().equalsIgnoreCase(staffId));
    }

    // Event IDs are simple and readable: E1, E2, E3, ...
    // Uses the highest numeric suffix present in events so concurrent or
    // non-contiguous IDs never collide.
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

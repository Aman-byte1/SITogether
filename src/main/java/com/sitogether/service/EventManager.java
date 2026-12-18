package com.sitogether.service;

import com.sitogether.enums.EventScope;
import com.sitogether.enums.EventStatus;
import com.sitogether.enums.ParticipationType;
import com.sitogether.enums.RegistrationStatus;
import com.sitogether.enums.StaffRole;
import com.sitogether.model.Event;
import com.sitogether.model.Participant;
import com.sitogether.model.Staff;
import com.sitogether.model.Student;

import java.util.ArrayList;

// EventManager keeps the lists of students, staff and events,
// publishes events and answers questions about them.
public class EventManager {
    private ArrayList<Event> events;
    private ArrayList<Student> students;
    private ArrayList<Staff> staff;
    private RegistrationManager registrationManager;

    public EventManager(ArrayList<Event> events, ArrayList<Student> students,
                        ArrayList<Staff> staff, RegistrationManager registrationManager) {
        this.events = events;
        this.students = students;
        this.staff = staff;
        this.registrationManager = registrationManager;
    }

    public ArrayList<Event> getEvents() { return events; }

    // Adds a new event to the list. If the event is mandatory, every
    // eligible student and staff member is enrolled automatically.
    public void publish(Event event) {
        if (event.getParticipationType() == ParticipationType.MANDATORY) {
            registrationManager.enrollMandatoryParticipants(event, students, staff);
        }
        events.add(event);
    }

    // When a new participant (a student or a staff member) is created after an
    // event was published, they are enrolled automatically in every upcoming
    // mandatory event they are eligible for. The eligibility rules of the event
    // itself are used, so the audience logic is written only once.
    // For mandatory events the capacity equals the number of eligible
    // participants, so the capacity grows by one for each new enrollment and
    // the participant count is never larger than the capacity.
    // Returns the list of events the participant was enrolled in.
    public ArrayList<Event> enrollNewParticipantInMandatoryEvents(Participant newParticipant) {
        ArrayList<Event> enrolledEvents = new ArrayList<>();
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
    public int countEligibleStaff(EventScope scope, ArrayList<StaffRole> staffRoles) {
        int count = 0;
        for (Staff member : staff) {
            if (Event.isStaffMatching(scope, staffRoles, member)) count++;
        }
        return count;
    }

    public Event findById(String eventId) {
        for (Event event : events) {
            if (event.getEventId().equalsIgnoreCase(eventId)) return event;
        }
        return null;
    }

    public Student findStudent(String studentId) {
        for (Student student : students) {
            if (student.getParticipantId().equalsIgnoreCase(studentId)) return student;
        }
        return null;
    }

    public Staff findStaff(String staffId) {
        for (Staff member : staff) {
            if (member.getParticipantId().equalsIgnoreCase(staffId)) return member;
        }
        return null;
    }

    // Event IDs are simple and readable: E1, E2, E3, ...
    public String nextEventId() {
        return "E" + (events.size() + 1);
    }
}

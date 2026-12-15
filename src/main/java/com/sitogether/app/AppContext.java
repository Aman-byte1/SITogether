package com.sitogether.app;

import com.sitogether.dao.DatabaseConnection;
import com.sitogether.dao.EventDAO;
import com.sitogether.dao.RegistrationDAO;
import com.sitogether.dao.RoomDAO;
import com.sitogether.dao.SampleDataSeeder;
import com.sitogether.dao.StaffDAO;
import com.sitogether.dao.StudentDAO;
import com.sitogether.enums.AttendanceStatus;
import com.sitogether.enums.StaffRole;
import com.sitogether.model.Event;
import com.sitogether.model.Participant;
import com.sitogether.model.Registration;
import com.sitogether.model.Room;
import com.sitogether.model.Staff;
import com.sitogether.model.Student;
import com.sitogether.service.EventManager;
import com.sitogether.service.RegistrationManager;
import com.sitogether.service.RoomManager;

import java.util.ArrayList;
import java.util.List;

// AppContext holds everything the whole application shares:
// the lists of students, staff, rooms and events, the three manager
// classes with all the business rules, and the DAO classes that
// save everything in the SQLite database.
//
// The screens only talk to this class. Each method here does two things:
// 1. it calls the manager class that owns the rule (for example the
//    RegistrationManager decides who is registered or promoted),
// 2. it saves the change in the database afterwards.
// That way the rules stay in the service classes and the database
// classes stay free of business logic.
//
// Rule violations (RegistrationException, EventNotFoundException,
// RoomConflictException) and database failures (DatabaseException)
// travel to the screens as exceptions. The screens catch them and show
// one readable message - a rule message goes to the status line, a
// technical failure goes to an error dialog. No stack trace is ever
// shown to a user.
public class AppContext {
    private final ArrayList<Student> students = new ArrayList<>();
    private final ArrayList<Staff> staffMembers = new ArrayList<>();
    private final ArrayList<Event> events = new ArrayList<>();
    private final ArrayList<Room> rooms = new ArrayList<>();

    private final RegistrationManager registrationManager = new RegistrationManager();
    private final EventManager eventManager;
    private final RoomManager roomManager;

    private final StudentDAO studentDAO;
    private final StaffDAO staffDAO;
    private final RoomDAO roomDAO;
    private final EventDAO eventDAO;
    private final RegistrationDAO registrationDAO;

    public AppContext() {
        DatabaseConnection database = DatabaseConnection.getInstance();

        studentDAO = new StudentDAO(database);
        staffDAO = new StaffDAO(database);
        roomDAO = new RoomDAO(database);
        eventDAO = new EventDAO(database);
        registrationDAO = new RegistrationDAO(database);

        // Load everything that was saved by earlier runs.
        students.addAll(studentDAO.loadAll());
        staffMembers.addAll(staffDAO.loadAll());
        rooms.addAll(roomDAO.loadAll());
        events.addAll(eventDAO.loadAll(rooms));
        registrationDAO.loadAll(events, students, staffMembers);

        eventManager = new EventManager(events, students, staffMembers, registrationManager);
        roomManager = new RoomManager(rooms, events);

        // First run: fill the empty database with the sample data and save it.
        if (students.isEmpty() && staffMembers.isEmpty() && rooms.isEmpty() && events.isEmpty()) {
            SampleDataSeeder.seed(students, staffMembers, rooms, eventManager);
            for (Student student : students) studentDAO.insert(student);
            for (Staff staff : staffMembers) staffDAO.insert(staff);
            for (Room room : rooms) roomDAO.insert(room);
            for (Event event : events) {
                eventDAO.insert(event);
                registrationDAO.saveAllForEvent(event);
            }
        }
    }

    // ---------- read access for the screens ----------

    public List<Student> getStudents() { return students; }
    public List<Staff> getStaffMembers() { return staffMembers; }
    public List<Event> getEvents() { return events; }
    public List<Room> getRooms() { return rooms; }
    public EventManager getEventManager() { return eventManager; }
    public RegistrationManager getRegistrationManager() { return registrationManager; }
    public RoomManager getRoomManager() { return roomManager; }

    // Small search helpers, used by the screens (for example the logins).
    public Student findStudent(String studentId) { return eventManager.findStudent(studentId); }
    public Staff findStaff(String staffId) { return eventManager.findStaff(staffId); }
    public Event findEvent(String eventId) { return eventManager.findById(eventId); }

    // ---------- changing data (each method also saves) ----------

    // Creates a student profile (student login with a new valid ID).
    // The student is automatically enrolled in the upcoming mandatory
    // events they are eligible for; those events are saved again because
    // their capacity and registration list change.
    public Student createStudentProfile(String studentId, String fullName,
                                        String department, int year) {
        Student student = new Student(studentId, fullName, department, year);
        students.add(student);
        studentDAO.insert(student);
        for (Event event : eventManager.enrollNewParticipantInMandatoryEvents(student)) {
            eventDAO.update(event);
            registrationDAO.saveAllForEvent(event);
        }
        return student;
    }

    // Creates a staff profile (used by coordinators and administrators).
    public Staff createStaffProfile(String staffId, String fullName, StaffRole role) {
        Staff staff = new Staff(staffId, fullName, role);
        staffMembers.add(staff);
        staffDAO.insert(staff);
        for (Event event : eventManager.enrollNewParticipantInMandatoryEvents(staff)) {
            eventDAO.update(event);
            registrationDAO.saveAllForEvent(event);
        }
        return staff;
    }

    // Publishes a new event. For mandatory events the manager enrolls every
    // eligible participant right away, so the registrations are saved too.
    // The room availability is validated HERE (not only in the form), so a
    // booking conflict can never reach the database.
    public void publishEvent(Event event) {
        roomManager.validateAvailable(event.getRoom(), event.getDate(),
                event.getStartTime(), event.getEndTime(), event);
        eventManager.publish(event);
        eventDAO.insert(event);
        registrationDAO.saveAllForEvent(event);
    }

    // Saves changes to an event's details (title, description, schedule,
    // room, capacity, guest speaker). The room slot is validated again
    // with the event's own booking ignored.
    public void updateEventDetails(Event event) {
        roomManager.validateAvailable(event.getRoom(), event.getDate(),
                event.getStartTime(), event.getEndTime(), event);
        eventDAO.update(event);
    }

    // Saves a status change (upcoming / completed / cancelled).
    public void changeEventStatus(Event event) {
        eventDAO.update(event);
    }

    // Registers a participant for an optional event (confirmed or waitlisted).
    // The event ID is resolved through the manager first: an unknown event
    // throws an EventNotFoundException instead of failing somewhere deeper.
    // RegistrationException (duplicate, audience, closed event...) and
    // DatabaseException reach the screen as exceptions.
    public String registerForEvent(Event event, Participant participant) {
        Event managedEvent = eventManager.requireEvent(event.getEventId());
        String message = registrationManager.registerParticipant(managedEvent, participant);
        registrationDAO.saveAllForEvent(managedEvent);
        return message;
    }

    // Cancels a participant's place or waitlist position. If a confirmed
    // participant cancels, the first waitlisted participant is promoted;
    // both changes are saved together.
    public String cancelRegistration(Event event, Participant participant) {
        Event managedEvent = eventManager.requireEvent(event.getEventId());
        String message = registrationManager.cancelRegistration(managedEvent, participant);
        registrationDAO.saveAllForEvent(managedEvent);
        return message;
    }

    // Records attendance for one confirmed registration.
    public void recordAttendance(Registration registration, Event event,
                                 AttendanceStatus status) {
        registration.setAttendanceStatus(status);
        registrationDAO.saveAllForEvent(event);
    }

    // Called when the window closes.
    public void closeDatabase() {
        DatabaseConnection.getInstance().close();
    }
}

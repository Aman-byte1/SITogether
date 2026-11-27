package com.sitogether.app;

import com.sitogether.enums.EventScope;
import com.sitogether.enums.EventStatus;
import com.sitogether.enums.ParticipationType;
import com.sitogether.model.Event;
import com.sitogether.model.Registration;
import com.sitogether.model.Student;
import com.sitogether.model.Staff;
import com.sitogether.service.EventManager;
import com.sitogether.service.RegistrationManager;
import com.sitogether.enums.AttendanceStatus;
import com.sitogether.enums.RoomType;
import com.sitogether.model.Event;
import com.sitogether.model.Room;
import com.sitogether.service.EventManager;
import com.sitogether.service.RegistrationManager;
import com.sitogether.service.RoomManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import java.util.UUID;

public class Main {
    private static final EventManager eventManager = new EventManager();
    private static final RegistrationManager registrationManager = new RegistrationManager();
    private static final RoomManager roomManager = new RoomManager();
    private static final Scanner scanner = new Scanner(System.in);
    private static Staff currentUser;
    private static Student s1;
    private static Student s2;
    private static Student s3;

    public static void main(String[] args) {
        setupSampleData();
        displayLoginMenu();
    }

    private static void setupSampleData() {
        // Create events
        eventManager.createEvent("Welcome Orientation", "Introduction to campus life", EventScope.MANDATORY, EventStatus.APPROVED, ParticipationType.INDIVIDUAL, 200);
        eventManager.createEvent("Career Fair", "Meet potential employers", EventScope.OPTIONAL, EventStatus.APPROVED, ParticipationType.INDIVIDUAL, 100);
        eventManager.createEvent("Math Workshop", "Advanced mathematics session", EventScope.OPTIONAL, EventStatus.APPROVED, ParticipationType.INDIVIDUAL, 30);

        // Create sample rooms
        roomManager.addRoom(new Room("R101", RoomType.CLASSROOM, 40));
        roomManager.addRoom(new Room("R202", RoomType.LABORATORY, 25));
        roomManager.addRoom(new Room("AUD1", RoomType.AUDITORIUM, 150));

        // Create sample students
        s1 = new Student("Alice Johnson", "alice@sit.edu", "SIT201");
        s2 = new Student("Bob Smith", "bob@sit.edu", "SIT202");
        s3 = new Student("Charlie Brown", "charlie@sit.edu", "SIT203");

        // Create sample staff
        Staff coordinator = new Staff("Dr. Smith", "smith@sit.edu", "FAC101");

        currentUser = coordinator;

        // Register students for mandatory events
        registrationManager.registerStudent(s1, eventManager.getEventsByScope(EventScope.MANDATORY).isEmpty() ? null : eventManager.getEventsByScope(EventScope.MANDATORY).get(0));
        registrationManager.registerStudent(s2, eventManager.getEventsByScope(EventScope.MANDATORY).isEmpty() ? null : eventManager.getEventsByScope(EventScope.MANDATORY).get(0));
        registrationManager.registerStudent(s3, eventManager.getEventsByScope(EventScope.MANDATORY).isEmpty() ? null : eventManager.getEventsByScope(EventScope.MANDATORY).get(0));
    }

    private static void displayLoginMenu() {
        System.out.println("=== SITogether Login ===");
        System.out.println("1. Student");
        System.out.println("2. Staff");
        System.out.println("3. Exit");

        int choice = scanner.nextInt();
        scanner.nextLine(); // consume newline

        switch (choice) {
            case 1:
                studentMenu();
                break;
            case 2:
                staffMenu();
                break;
            case 3:
                System.out.println("Goodbye!");
                System.exit(0);
            default:
                System.out.println("Invalid choice. Please try again.");
                displayLoginMenu();
        }
    }

    private static void studentMenu() {
        System.out.println("=== Student Menu ===");
        System.out.println("1. Browse Events");
        System.out.println("2. Register for Event");
        System.out.println("3. View My Registrations");
        System.out.println("4. Logout");

        int choice = scanner.nextInt();
        scanner.nextLine(); // consume newline

        switch (choice) {
            case 1:
                browseEvents();
                break;
            case 2:
                registerEvent();
                break;
            case 3:
                viewRegistrations();
                break;
            case 4:
                displayLoginMenu();
                break;
            default:
                System.out.println("Invalid choice. Please try again.");
                studentMenu();
        }
    }

    private static void staffMenu() {
        System.out.println("=== Staff Menu ===");
        System.out.println("1. Create Event");
        System.out.println("2. Assign Room");
        System.out.println("3. View Registrations");
        System.out.println("4. Logout");

        int choice = scanner.nextInt();
        scanner.nextLine(); // consume newline

        switch (choice) {
            case 1:
                createEvent();
                break;
            case 2:
                assignRoom();
                break;
            case 3:
                viewRegistrations();
                break;
            case 4:
                displayLoginMenu();
                break;
            default:
                System.out.println("Invalid choice. Please try again.");
                staffMenu();
        }
    }

    private static void coordinatorAdminMenu() {
        System.out.println("=== Coordinator/Admin Menu ===");
        System.out.println("1. Create Event");
        System.out.println("2. Assign Room & Speaker");
        System.out.println("3. Manage Participants");
        System.out.println("4. Record Attendance");
        System.out.println("5. Logout");

        int choice = scanner.nextInt();
        scanner.nextLine(); // consume newline

        switch (choice) {
            case 1:
                createEvent();
                break;
            case 2:
                assignRoomAndSpeaker();
                break;
            case 3:
                manageParticipants();
                break;
            case 4:
                recordAttendance();
                break;
            case 5:
                displayLoginMenu();
                break;
            default:
                System.out.println("Invalid choice. Please try again.");
                coordinatorAdminMenu();
        }
    }

    private static void browseEvents() {
        System.out.println("=== Available Events ===");
        List<Event> events = eventManager.getAllEvents();
        for (int i = 0; i < events.size(); i++) {
            Event event = events.get(i);
            System.out.println((i + 1) + ". " + event.getTitle() + " (" + event.getScope() + ", " + event.getAvailableSeats() + " seats available)");
        }

        System.out.println("0. Back to main menu");
        int choice = scanner.nextInt();

        if (choice > 0 && choice <= events.size()) {
            Event selected = events.get(choice - 1);
            System.out.println("Selected: " + selected.getTitle());
            System.out.println("Description: " + selected.getDescription());
            System.out.println("Scope: " + selected.getScope());
            System.out.println("Available seats: " + selected.getAvailableSeats());
        }

        studentMenu();
    }

    private static void registerEvent() {
        System.out.println("=== Register for Event ===");
        List<Event> events = eventManager.getAllEvents();
        System.out.println("Available events:");
        for (int i = 0; i < events.size(); i++) {
            Event event = events.get(i);
            System.out.println((i + 1) + ". " + event.getTitle() + " - Seats: " + event.getAvailableSeats());
        }
        System.out.println("0. Cancel");

        int choice = scanner.nextInt();
        scanner.nextLine(); // consume newline

        if (choice > 0 && choice <= events.size()) {
            Event selected = events.get(choice - 1);
            registrationManager.registerStudent(s1, selected);
            System.out.println("Registration attempted for: " + selected.getTitle());
        }

        studentMenu();
    }

    private static void viewRegistrations() {
        System.out.println("=== My Registrations ===");
        List<Registration> registrations = registrationManager.getRegistrationsByStudent(s1);
        if (registrations.isEmpty()) {
            System.out.println("No registrations found.");
        } else {
            for (Registration r : registrations) {
                System.out.println("- " + r.getEvent().getTitle() + " (Status: " + r.getStatus() + ")");
            }
        }
        System.out.println("0. Back to main menu");
        scanner.nextInt();
        studentMenu();
    }

    private static void createEvent() {
        System.out.println("=== Create Event ===");
        System.out.print("Enter event title: ");
        String title = scanner.nextLine();
        System.out.print("Enter description: ");
        String description = scanner.nextLine();
        System.out.print("Enter scope (MANDATORY/OPTIONAL): ");
        String scopeStr = scanner.nextLine();
        EventScope scope = scopeStr.equalsIgnoreCase("MANDATORY") ? EventScope.MANDATORY : EventScope.OPTIONAL;
        System.out.print("Enter status (PENDING/APPROVED/CANCELLED): ");
        String statusStr = scanner.nextLine();
        EventStatus status = statusStr.equalsIgnoreCase("PENDING") ? EventStatus.PENDING : statusStr.equalsIgnoreCase("APPROVED") ? EventStatus.APPROVED : EventStatus.CANCELLED;
        System.out.print("Enter participation type (INDIVIDUAL/TEAM): ");
        String partStr = scanner.nextLine();
        ParticipationType participationType = partStr.equalsIgnoreCase("INDIVIDUAL") ? ParticipationType.INDIVIDUAL : ParticipationType.TEAM;
        System.out.print("Enter capacity: ");
        int capacity = scanner.nextInt();
        scanner.nextLine(); // consume newline

        eventManager.createEvent(title, description, scope, status, participationType, capacity);
        System.out.println("Event created successfully: " + title);
        coordinatorAdminMenu();
    }

    private static void assignRoom() {
        System.out.println("=== Assign Room ===");
        List<Event> events = eventManager.getAllEvents();
        System.out.println("Select event:");
        for (int i = 0; i < events.size(); i++) {
            System.out.println((i + 1) + ". " + events.get(i).getTitle());
        }
        System.out.println("0. Cancel");

        int choice = scanner.nextInt();
        scanner.nextLine();

        if (choice > 0 && choice <= events.size()) {
            Event selected = events.get(choice - 1);
            System.out.print("Enter room ID: ");
            String roomId = scanner.nextLine();
            System.out.print("Enter room type (CLASSROOM/LABORATORY/AUDITORIUM): ");
            String typeStr = scanner.nextLine();
            RoomType type = typeStr.equalsIgnoreCase("CLASSROOM") ? RoomType.CLASSROOM : typeStr.equalsIgnoreCase("LABORATORY") ? RoomType.LABORATORY : RoomType.AUDITORIUM;
            System.out.print("Enter capacity: ");
            int capacity = scanner.nextInt();
            scanner.nextLine();

            roomManager.addRoom(new Room(roomId, type, capacity));
            System.out.println("Room " + roomId + " assigned to event " + selected.getTitle());
        }

        coordinatorAdminMenu();
    }

    private static void assignRoomAndSpeaker() {
        System.out.println("=== Assign Room & Speaker ===");
        System.out.println("This feature is under development.");
        coordinatorAdminMenu();
    }

    private static void manageParticipants() {
        System.out.println("=== Manage Participants ===");
        System.out.println("This feature is under development.");
        coordinatorAdminMenu();
    }

    private static void recordAttendance() {
        System.out.println("=== Record Attendance ===");
        System.out.print("Enter registration ID: ");
        String regId = scanner.nextLine();
        System.out.print("Enter attendance status (PRESENT/ABSENT/EXCUSED): ");
        String statusStr = scanner.nextLine();
        AttendanceStatus status = statusStr.equalsIgnoreCase("PRESENT") ? AttendanceStatus.PRESENT : statusStr.equalsIgnoreCase("ABSENT") ? AttendanceStatus.ABSENT : AttendanceStatus.EXCUSED;

        registrationManager.markAttendance(regId, status);
        System.out.println("Attendance recorded for registration " + regId + " as " + status);
        coordinatorAdminMenu();
    }

    // Helper method to get events by scope (used in setup)
    public static List<Event> getEventsByScope(EventScope scope) {
        return eventManager.getEventsByScope(scope);
    }
}
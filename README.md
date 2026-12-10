# SITogether – Campus Event Management System

## About the Project

**SITogether** is a Java-based campus event management system designed for **Shaggar Institute of Technology (SIT)**.

The system helps students and staff find and manage campus events in one place. Students can view events, register for optional activities, and be automatically enrolled in mandatory events.

Coordinators and administrators can create events, manage participants, assign rooms and guest speakers, handle waitlists, and record attendance.

## The Problem We Want to Solve

At SIT, event information is mainly shared through Telegram announcements and groups. Sometimes students miss important announcements, and managing registrations, available seats, waitlists, and attendance through separate messages can be difficult.

SITogether aims to make this process easier by providing one central system for campus event management.

## Main Features

- **Graphical user interface (JavaFX):** a welcome screen with one entry point per role (Student, Staff Member, Coordinator/Instructor, Administrator).
- **Event Management:** create, edit and cancel campus events with a form.
- **Different Event Types:** support seminars, workshops, and club gatherings.
- **Student and Staff Management:** manage student and staff information.
- **Event Audience Management:** set which departments, academic years, or staff roles can attend an event.
- **Event Registration:** allow participants to register for optional events.
- **Mandatory Enrollment:** automatically enroll eligible participants in mandatory events.
- **Waitlist Management:** add participants to a waitlist when an event is full and promote them (first in, first out) when a seat becomes available.
- **Room Management:** manage rooms and assign them to events without creating scheduling conflicts.
- **Guest Speaker Management:** add and manage guest speaker information (contact details stay private).
- **Attendance Tracking:** record participant attendance per event.
- **Event Status:** track whether an event is upcoming, completed, or cancelled.
- **Permanent data storage (SQLite):** everything is saved in a `sitogether.db` file and is still there after restarting the application.

## Technologies Used

- **Java 17+** – Main programming language.
- **JavaFX** – Graphical user interface (tables, forms, buttons; no FXML needed).
- **SQLite (JDBC)** – Permanent storage in a single database file, accessed with simple DAO classes.
- **Maven** – Build tool and dependency management.
- **Object-Oriented Programming (OOP)** – Inheritance (Event → Seminar/Workshop/ClubGathering, Participant → Student/Staff), abstract classes, enums, and encapsulation.

## Project Structure

The project is organized into different packages to keep the code easy to understand and maintain.

```text
SITogether/
│
├── pom.xml                      Maven build file (JavaFX + SQLite dependencies)
├── README.md
├── CHANGES.md                   What was changed in this upgrade
├── DATABASE_DESIGN.md           SQLite tables and design decisions
│
└── src/main/
    ├── resources/
    │   └── sitogether.css       The SITogether color scheme and control styles
    │
    └── java/com/sitogether/
        ├── app/
        │   ├── SitogetherApp.java    JavaFX entry point (opens the window)
        │   └── AppContext.java       Shared data + managers + database saving
        │
        ├── dao/
        │   ├── DatabaseConnection.java  Opens the database, creates the tables
        │   ├── StudentDAO.java          Loads and saves students
        │   ├── StaffDAO.java            Loads and saves staff members
        │   ├── RoomDAO.java             Loads and saves rooms
        │   ├── EventDAO.java            Loads and saves events (+ guest speakers)
        │   ├── RegistrationDAO.java     Loads and saves registrations/waitlists
        │   └── SampleDataSeeder.java    Fills an empty database with sample data
        │
        ├── gui/
        │   ├── UITheme.java            Colors, buttons, labels, cards
        │   ├── DialogHelper.java       Popups: messages, questions, staff form
        │   ├── EventDetails.java       Event information blocks (shared)
        │   ├── WelcomeScreen.java      Main screen with the four role buttons
        │   ├── ParticipantScreen.java  Student and staff portal
        │   ├── EventFormPane.java      Create / edit event form (coordinator)
        │   ├── ParticipantsPane.java   Participants, waitlist, attendance
        │   ├── CoordinatorScreen.java  Coordinator workplace (3 tabs)
        │   └── AdminScreen.java        Administrator overview (4 tabs)
        │
        ├── enums/
        │   ├── EventScope.java
        │   ├── EventStatus.java
        │   ├── ParticipationType.java
        │   ├── StaffRole.java
        │   ├── RoomType.java
        │   ├── RegistrationStatus.java
        │   └── AttendanceStatus.java
        │
        ├── model/
        │   ├── Participant.java
        │   ├── Student.java
        │   ├── Staff.java
        │   ├── Event.java
        │   ├── Seminar.java
        │   ├── Workshop.java
        │   ├── ClubGathering.java
        │   ├── Room.java
        │   ├── GuestSpeaker.java
        │   └── Registration.java
        │
        └── service/
            ├── EventManager.java
            ├── RegistrationManager.java
            └── RoomManager.java
```

### What Do These Packages Do?

- **app:** Starts the JavaFX application and holds the shared `AppContext` (the lists, the managers and the database saving in one place).
- **dao:** The database classes. Each DAO reads and writes one table with prepared statements. No business rules live here.
- **gui:** The screens of the application. Each screen only shows information and calls `AppContext`; all rules stay in the service classes.
- **enums:** Contains predefined values used throughout the system.
- **model:** Contains the main classes representing students, staff, events, rooms, and registrations (unchanged from the console version).
- **service:** Contains the classes responsible for the business rules: registering, waitlists, mandatory enrollment, and room conflict checks (unchanged from the console version).

## How to Run the Project

You need:
1. A **JDK** (Java 17 or newer, for example Temurin 17/21) – `java -version` should work.
2. **Maven** – `mvn -version` should work. (Maven downloads JavaFX and SQLite automatically on the first run.)

### 1. Download and open the project

```bash
cd SITogether
```

### 2. Run the application

```bash
mvn clean javafx:run
```

The first run downloads the dependencies, creates `sitogether.db` in the project folder, fills it with the sample data and opens the SITogether window.

### 3. Try the sample logins

- Student: any valid SIT student ID (for example `SIT-ST-2029-00145`). An unknown ID with the correct format creates a new profile.
- Staff: `SIT-SF-0001` ... `SIT-SF-0006` (staff profiles are created by a coordinator or administrator).
- Coordinator / Administrator: no login needed in this version (the same as the console version).

### Useful commands

```bash
mvn clean compile    # compile without running
mvn clean javafx:run # compile and start the application
```

The database file `sitogether.db` is created where you start the command (normally the project root). Delete the file to get a fresh database with sample data again.

## Current Project Status

The current version is a **desktop application with a JavaFX graphical interface** and **permanent SQLite storage**. All event management, registration, waitlist, room, and attendance operations from the console version work with the database behind them.

Known limitations and improvement ideas are listed in `CHANGES.md`.

## Group Members

This project was developed by a group of six students:

- **Amanuel Birhanu** – Repository Setup, Core Enums, and Main Application Entry Point.
- **Amanuel Gizachew** – Student and Staff Models and Participant Menus.
- **Saron Fiseha** – Room and Guest Speaker Models and Room Management.
- **Ahlam Abate** – Event Model and Event Types.
- **Suud Abrar** – Registration and Attendance Management.
- **Beki Damtew** – Event Management and Coordinator/Admin Menus.

## GitHub Repository

Source code and future updates:

https://github.com/Aman-byte1/SITogether

---

**SITogether – Bringing SIT Campus Events Together.**

# SITogether – Campus Event Management System

**GitHub Repository:** https://github.com/Aman-byte1/SITogether

**Project:** Campus Event Management System

**Language:** Java 17

**Technologies:** JavaFX, SQLite, JDBC, Maven, JUnit 5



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
- **JUnit 5** – Automated tests for the business rules, the utilities and the database.
- **Java concepts** – Generics, custom exception handling, the Collection Framework (List/Set/Map/Queue), recursion (recursive binary search) and sorting/searching algorithms, integrated into the existing code (see `JAVA_CONCEPTS.md`).
- **Object-Oriented Programming (OOP)** – Inheritance (Event → Seminar/Workshop/ClubGathering, Participant → Student/Staff), abstract classes, enums, and encapsulation.

## Project Structure

The project is organized into different packages to keep the code easy to understand and maintain.

```text
SITogether/
│
├── pom.xml                      Maven build file (JavaFX + SQLite + JUnit 5)
├── README.md
├── JAVA_CONCEPTS.md             How the six new Java concepts are used
├── CHANGES.md                   What was changed in this upgrade
├── VERIFICATION.md              Which commands were executed and their real results
├── DATABASE_DESIGN.md           SQLite tables and design decisions
│
├── docs/screenshots/            Screenshots of the application
│
├── src/main/
│   ├── resources/
│   │   └── sitogether.css       The SITogether color scheme and control styles
│   │
│   └── java/com/sitogether/
│       ├── app/
│       │   ├── SitogetherApp.java    JavaFX entry point (opens the window)
│       │   └── AppContext.java       Shared data + managers + database saving
│       │
│       ├── dao/
│       │   ├── DatabaseConnection.java  Opens the database, creates the tables
│       │   ├── StudentDAO.java          Loads and saves students
│       │   ├── StaffDAO.java            Loads and saves staff members
│       │   ├── RoomDAO.java             Loads and saves rooms
│       │   ├── EventDAO.java            Loads and saves events (+ guest speakers)
│       │   ├── RegistrationDAO.java     Loads and saves registrations/waitlists
│       │   └── SampleDataSeeder.java    Fills an empty database with sample data
│       │
│       ├── exception/
│       │   ├── SitogetherException.java     Common parent of our exceptions
│       │   ├── RegistrationException.java   Registration rule violated
│       │   ├── EventNotFoundException.java  Unknown event ID
│       │   ├── RoomConflictException.java   Room already booked
│       │   └── DatabaseException.java       SQLite operation failed
│       │
│       ├── util/
│       │   ├── CollectionSearchUtil.java    Generic search: findFirst/findAll, binary + recursive binary search
│       │   ├── CollectionSortUtil.java      Insertion sort + date/name production sorting
│       │   └── EventIdComparator.java       Numeric event-ID ordering (E2 before E10)
│       │
│       ├── gui/
│       │   ├── UITheme.java            Colors, buttons, labels, cards
│       │   ├── DialogHelper.java       Popups: messages, questions, staff form
│       │   ├── EventDetails.java       Event information blocks (shared)
│       │   ├── WelcomeScreen.java      Main screen with the four role buttons
│       │   ├── ParticipantScreen.java  Student and staff portal
│       │   ├── EventFormPane.java      Create / edit event form (coordinator)
│       │   ├── ParticipantsPane.java   Participants, waitlist, attendance
│       │   ├── CoordinatorScreen.java  Coordinator workplace (3 tabs)
│       │   └── AdminScreen.java        Administrator overview (4 tabs)
│       │
│       ├── enums/  (EventScope, EventStatus, ParticipationType, StaffRole,
│       │            RoomType, RegistrationStatus, AttendanceStatus)
│       │
│       ├── model/
│       │   ├── Participant.java  Student.java  Staff.java
│       │   ├── Event.java  Seminar.java  Workshop.java  ClubGathering.java
│       │   ├── Room.java  GuestSpeaker.java  Registration.java
│       │
│       └── service/
│           ├── EventManager.java
│           ├── RegistrationManager.java
│           └── RoomManager.java
│
└── src/test/java/com/sitogether/       JUnit 5 tests (mvn clean test)
    ├── testutil/TestData.java
    ├── service/RegistrationManagerTest.java   RoomManagerTest.java
    ├── util/CollectionSearchUtilTest.java     SearchAlgorithmsTest.java
    │        CollectionSortUtilTest.java
    ├── exception/CustomExceptionsTest.java
    ├── dao/DatabaseIntegrationTest.java
    └── gui/GuiInteractionTest.java   (needs a display; see Testing)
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

### 4. Run the automated tests

```bash
mvn clean test
```

This compiles the project and runs all 104 JUnit 5 tests: registration rules
(duplicates, eligibility, capacity, FIFO waitlist, promotion), room
availability and conflicts, the generic search utilities, the sorting and
searching algorithms, the custom exceptions and the complete database
integration (saving, loading, restarting).

The tests use their own temporary database files (JUnit `@TempDir`) - the
application's `sitogether.db` is never touched by tests.

#### GUI tests (need a display)

`com.sitogether.gui.GuiInteractionTest` drives the real JavaFX screens, so
it needs a display. It is tagged `gui` and skipped by the default build. On
a computer with a normal desktop run:

```bash
mvn clean test -Pgui-tests
```

On a headless Linux machine (server/CI) run it inside a virtual display:

```bash
xvfb-run -a mvn clean test -Pgui-tests
```

### Useful commands

```bash
mvn clean compile    # compile without running
mvn clean test       # compile and run all automated tests
mvn clean javafx:run # compile and start the application
```

The database file `sitogether.db` is created where you start the command (normally the project root). Delete the file to get a fresh database with sample data again.

## Current Project Status

The current version is a **desktop application with a JavaFX graphical interface**, **permanent SQLite storage** and **104 automated JUnit 5 tests** (plus 6 GUI tests behind the `gui-tests` profile). All event management, registration, waitlist, room, and attendance operations from the console version work with the database behind them, and the six newly studied Java concepts (generics, exception handling, JUnit, collections, recursion, sorting/searching) are integrated into the real code - see `JAVA_CONCEPTS.md`.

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

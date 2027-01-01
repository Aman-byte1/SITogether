# SITogether

**A Java-based campus event management system for the Singapore Institute of Technology (SIT).**

SITogether is a desktop application designed to simplify campus event management by bringing student registration, event coordination, attendance tracking, resource allocation, and scheduling into one system.

The project was developed using Java and object-oriented programming principles, with a JavaFX graphical user interface and an SQLite database for persistent data storage.

**GitHub Repository:** https://github.com/Aman-byte1/SITogether

---

## 1. Project Overview

Managing campus events involves more than publishing event information. Students need a way to discover and register for events, coordinators need tools to manage registrations and attendance, and administrators need to manage the resources and schedules required to run events.

SITogether provides these functions through a single desktop application.

The system supports different user roles and provides functionality for managing events, registrations, waitlists, attendance, rooms, resources, and scheduling.

### Main Objectives

- Provide a centralized platform for campus event management.
- Allow students to browse events and manage their registrations.
- Support automatic waitlist promotion when a confirmed registration is cancelled.
- Help coordinators manage events and record attendance.
- Support mandatory events and automatic enrollment.
- Manage campus rooms and other event resources.
- Improve resource allocation and event scheduling.
- Store application data persistently using SQLite.

---

## 2. Main Features

### User and Role Management

The application supports different user roles with role-specific functionality:

- **Students:** Browse events, register for optional events, cancel registrations, and view relevant event information.
- **Staff:** Access staff-related functionality according to their assigned role.
- **Coordinators:** Manage events, monitor registrations, and record attendance.
- **Administrators:** Access administrative functionality for managing the system.

### Event Management

- Create and manage campus events.
- View available event information.
- Support mandatory and optional events.
- Manage event capacity and registration availability.
- Organize events using campus rooms and resources.

### Registration and Waitlist Management

- Allow students to register for optional events.
- Prevent registrations beyond an event's available capacity.
- Support registration cancellation.
- Automatically promote eligible waitlisted students when a confirmed registration is cancelled.
- Maintain a FIFO (First-In, First-Out) waitlist order.

### Mandatory Event Management

- Support mandatory campus events.
- Automatically enroll eligible students in mandatory events.
- Manage attendance for mandatory events.

### Attendance Management

- Allow coordinators to record student attendance.
- Maintain attendance records for campus events.
- Support attendance tracking for event management and reporting.

### Resource Management

- Manage resources required for campus events.
- Support resource requests and allocations.
- Track resource allocation information.
- Provide functionality for coordinating resources with event requirements.

### Scheduling Management

- Support event scheduling and resource coordination.
- Help manage scheduling requirements for campus activities.
- Integrate resource allocation functionality into the overall event management system.

### Database Persistence

- Store application information in an SQLite database.
- Use JDBC for database communication.
- Maintain persistent records for application data.
- Organize database access through dedicated data access classes.

---

## 3. Technologies Used

| Technology | Purpose |
|---|---|
| Java 17 | Main programming language |
| JavaFX 21 | Desktop graphical user interface |
| SQLite | Persistent database storage |
| JDBC | Database connectivity |
| Maven | Project build and dependency management |
| JUnit 5 | Unit and automated testing |
| Maven Surefire | Automated test execution |
| Maven Javadoc Plugin | API documentation generation |

---

## 4. Object-Oriented Programming Concepts

SITogether applies object-oriented programming concepts to organize the application into manageable and reusable components.

### Encapsulation

Classes manage their own data and expose functionality through methods. This helps protect object state and control how application data is accessed and modified.

### Inheritance

Related classes share common functionality through inheritance where appropriate. This reduces unnecessary code duplication and supports a structured class hierarchy.

### Polymorphism

The application uses polymorphism where appropriate to allow related objects to be handled through common types and interfaces.

### Abstraction

The application separates high-level operations from implementation details. For example, services coordinate application logic while data access classes handle database operations.

### Interfaces and Separation of Responsibilities

The project separates responsibilities across models, services, data access objects, controllers, and user interface components. This makes the code easier to maintain, test, and extend.

---

## 5. Project Structure

The project follows a Maven directory structure.

```text
SITogether/
│
├── docs/
│   ├── javadoc/
│   │   └── index.html
│   │
│   └── screenshots/
│
├── src/
│   ├── main/
│   │   ├── java/
│   │   │   └── com/
│   │   │       └── sitogether/
│   │   │           ├── app/
│   │   │           ├── dao/
│   │   │           ├── enums/
│   │   │           ├── models/
│   │   │           ├── services/
│   │   │           └── ...
│   │   │
│   │   └── resources/
│   │
│   └── test/
│       └── java/
│
├── DATABASE_DESIGN.md
├── README.md
├── pom.xml
└── .gitignore
```

### Important Directories and Files

| Path | Description |
|---|---|
| `src/main/java/` | Main Java application source code |
| `src/main/resources/` | Application resources |
| `src/test/java/` | Automated test classes |
| `docs/javadoc/` | Generated Java API documentation |
| `docs/screenshots/` | Project screenshots |
| `DATABASE_DESIGN.md` | Database design documentation |
| `pom.xml` | Maven configuration and dependencies |
| `README.md` | Project overview and instructions |
| `.gitignore` | Files and directories excluded from Git |

The package structure separates application components according to their responsibilities.

---

## 6. Database Design

SITogether uses SQLite to store application data.

The application communicates with the database through JDBC, with dedicated Data Access Object (DAO) classes responsible for database operations.

The database supports the information required for:

- User and role management.
- Campus events.
- Student registrations.
- Waitlist management.
- Attendance records.
- Campus rooms and resources.
- Resource requests and allocations.
- Event scheduling.

For more information about the database structure and design, see:

**[DATABASE_DESIGN.md](DATABASE_DESIGN.md)**

---

## 7. Requirements

To build and run SITogether, the following software is required:

- Java Development Kit (JDK) 17 or later.
- Apache Maven.
- A compatible operating system capable of running JavaFX desktop applications.

The project is configured to compile against Java 17.

Maven manages the required project dependencies, including JavaFX, SQLite JDBC, and JUnit 5.

---

## 8. Installation and Setup

### Step 1: Clone the Repository

```bash
git clone https://github.com/Aman-byte1/SITogether.git
```

### Step 2: Open the Project Directory

```bash
cd SITogether
```

### Step 3: Build the Project

```bash
mvn clean compile
```

This command cleans previous build output and compiles the application source code.

### Step 4: Run the Application

The project includes a JavaFX application launcher.

Run the application using the configured Maven JavaFX setup:

```bash
mvn javafx:run
```

If your local Maven configuration does not provide the JavaFX run goal, use the IDE's Maven integration and run the configured application launcher:

```text
com.sitogether.app.Launcher
```

---

## 9. Testing

SITogether includes automated tests using JUnit 5.

The tests cover application functionality and important business logic, including database operations, event management, registrations, waitlists, resource management, and related application components.

### Run the Standard Test Suite

```bash
mvn clean test
```

**Latest recorded standard test result:**

- Tests run: 145
- Failures: 0
- Errors: 0
- Skipped: 0
- Build status: SUCCESS

### GUI Tests

The project also includes GUI-specific tests configured through the `gui-tests` Maven profile.

Run the GUI test profile using:

```bash
mvn -Pgui-tests test
```

The separately recorded GUI verification completed successfully:

- GUI tests: 6 passed.
- Multi-instance GUI verification: 1 passed.

These results represent the recorded test runs; results may vary if the code or execution environment changes.

---

## 10. Code Documentation

The project includes generated Javadoc documentation.

Javadocs provide descriptions of documented classes, methods, constructors, and other API elements.

The generated documentation is included in:

```text
docs/javadoc/
```

To open the documentation locally, open:

```text
docs/javadoc/index.html
```

To regenerate the Javadocs using Maven:

```bash
mvn javadoc:javadoc
```

The database documentation is available separately in:

```text
DATABASE_DESIGN.md
```

---

## 11. Future Improvements

Possible future improvements include:

- More advanced reporting and analytics.
- Additional notification functionality.
- Improved scheduling and resource optimization.
- More comprehensive administrative controls.
- Additional automated integration and GUI tests.
- Further improvements to the user interface and accessibility.

---

## 12. Project Information

**Project Name:** SITogether

**Institution:** Singapore Institute of Technology (SIT)

**Project Type:** Java Desktop Application

**Primary Language:** Java

**Database:** SQLite

**User Interface:** JavaFX

**Build Tool:** Maven

**Testing Framework:** JUnit 5

**Source Code:** https://github.com/Aman-byte1/SITogether

---

## 13. Contributors

This project was developed collaboratively as a group project.

Please refer to the GitHub repository's contributor history for the recorded contributions.

---

**SITogether — Bringing campus event management together.**

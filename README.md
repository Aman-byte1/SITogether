# SITogether — Campus Event Management System

**SITogether** is a Java-based campus event management system designed for **Shaggar Institute of Technology (SIT)**. It provides a centralized platform where students and staff can discover campus events, register for optional activities, and be automatically enrolled in mandatory events. Coordinators and administrators can create and manage events, assign rooms and guest speakers, manage participants and waitlists, and record attendance.

## Problem Statement
Relying primarily on Telegram announcements makes it easy for students and staff to miss important event updates, while tracking registrations, available seats, waitlists, and attendance across scattered messages is error-prone. SITogether centralizes these workflows into one structured console application, with plans for a graphical user interface (GUI) and database integration in future iterations.

## Project Structure
- `com.sitogether.enums` — Core enumerations (`EventScope`, `EventStatus`, `ParticipationType`, `StaffRole`, `RoomType`, `RegistrationStatus`, `AttendanceStatus`)
- `com.sitogether.model` — Domain models (`Participant`, `Student`, `Staff`, `Room`, `GuestSpeaker`, `Event`, `ClubGathering`, `Seminar`, `Workshop`, `Registration`)
- `com.sitogether.service` — Business logic managers (`RoomManager`, `EventManager`, `RegistrationManager`)
- `com.sitogether.app` — Console user interface and entry point (`Main`)

## How to Compile & Run
```bash
mkdir -p out
javac -d out $(find src/main/java -name "*.java")
java -cp out com.sitogether.app.Main
```
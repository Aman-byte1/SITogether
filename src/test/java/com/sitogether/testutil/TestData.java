package com.sitogether.testutil;

import com.sitogether.enums.EventScope;
import com.sitogether.enums.ParticipationType;
import com.sitogether.enums.RoomType;
import com.sitogether.enums.StaffRole;
import com.sitogether.model.ClubGathering;
import com.sitogether.model.Event;
import com.sitogether.model.Room;
import com.sitogether.model.Seminar;
import com.sitogether.model.Staff;
import com.sitogether.model.Student;
import com.sitogether.model.Workshop;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;

// TestData builds small model objects for the JUnit tests.
//
// All sample events are dated in the future (today + a few days), so the
// tests never depend on the calendar date they run on, and the room
// bookings of different tests never collide with each other.
public final class TestData {

    private TestData() {
        // no objects of this class
    }

    public static Room room(String name, int capacity) {
        return new Room(name, capacity, RoomType.CLASSROOM);
    }

    public static Student student(String id, String name) {
        return new Student(id, name, "AI", 2);
    }

    public static Student studentOf(String id, String name, String department, int year) {
        return new Student(id, name, department, year);
    }

    public static Staff staff(String id, String name) {
        return new Staff(id, name, StaffRole.LIBRARIAN);
    }

    // An optional workshop that is open to ALL students (everybody can register).
    public static Workshop workshop(String id, String title, int daysFromToday,
                                    int capacity, Room room) {
        return new Workshop(id, title, "Test event: " + title,
                LocalDate.now().plusDays(daysFromToday),
                LocalTime.of(10, 0), LocalTime.of(12, 0), capacity,
                ParticipationType.OPTIONAL, EventScope.ALL_STUDENTS, "", 0,
                new ArrayList<>(), room, null);
    }

    // A seminar with a freely selectable audience - used for eligibility tests.
    public static Seminar seminar(String id, String title, int daysFromToday,
                                  int capacity, Room room, ParticipationType participation,
                                  EventScope scope, String department, int year) {
        return new Seminar(id, title, "Test event: " + title,
                LocalDate.now().plusDays(daysFromToday),
                LocalTime.of(14, 0), LocalTime.of(16, 0), capacity,
                participation, scope, department, year,
                new ArrayList<>(), room, null);
    }

    // A club gathering - the third event type, used to show that the
    // generic utilities work with every Event subclass.
    public static ClubGathering gathering(String id, String title, int daysFromToday,
                                          int capacity, Room room) {
        return new ClubGathering(id, title, "Test event: " + title,
                LocalDate.now().plusDays(daysFromToday),
                LocalTime.of(18, 0), LocalTime.of(19, 0), capacity,
                ParticipationType.OPTIONAL, EventScope.ALL_STUDENTS, "", 0,
                new ArrayList<>(), room, null);
    }

    // An event that only one department and year can attend.
    public static Event studentsOnlyEvent(String id, String title, String department,
                                          int year, int daysFromToday, int capacity, Room room) {
        return seminar(id, title, daysFromToday, capacity, room,
                ParticipationType.OPTIONAL, EventScope.SELECTED_STUDENTS, department, year);
    }
}

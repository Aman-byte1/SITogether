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

/**
 * Builds small model objects for the JUnit tests.
 *
 * <p>All sample events are dated in the future (today plus a few days),
 * so the tests never depend on the calendar date they run on, and the
 * room bookings of different tests never collide with each other.
 */
public final class TestData {

    private TestData() {
        // no objects of this class
    }

    /**
     * Creates a classroom with the given name and capacity.
     *
     * @param name the room name used by the test
     * @param capacity the number of seats
     * @return a classroom of type {@code CLASSROOM}
     */
    public static Room room(String name, int capacity) {
        return new Room(name, capacity, RoomType.CLASSROOM);
    }

    /**
     * Creates a student of the AI department, year 2.
     *
     * @param id the student ID used by the test
     * @param name the full name
     * @return the student
     */
    public static Student student(String id, String name) {
        return new Student(id, name, "AI", 2);
    }

    /**
     * Creates a student with a freely chosen department and year.
     *
     * @param id the student ID used by the test
     * @param name the full name
     * @param department the department code
     * @param year the academic year
     * @return the student
     */
    public static Student studentOf(String id, String name, String department, int year) {
        return new Student(id, name, department, year);
    }

    /**
     * Creates a staff member with the librarian role.
     *
     * @param id the staff ID used by the test
     * @param name the full name
     * @return the staff member
     */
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

    /**
     * Creates a seminar with a freely selectable audience, booked
     * 14:00-16:00 - used for the eligibility tests.
     *
     * @param id the event ID used by the test
     * @param title the event title
     * @param daysFromToday days between today and the event date
     * @param capacity the maximum number of participants
     * @param room the room the seminar takes place in
     * @param participation the participation type of the seminar
     * @param scope the audience scope of the seminar
     * @param department the target department for selected students
     * @param year the target academic year, {@code 0} for any year
     * @return the seminar
     */
    public static Seminar seminar(String id, String title, int daysFromToday,
                                  int capacity, Room room, ParticipationType participation,
                                  EventScope scope, String department, int year) {
        return new Seminar(id, title, "Test event: " + title,
                LocalDate.now().plusDays(daysFromToday),
                LocalTime.of(14, 0), LocalTime.of(16, 0), capacity,
                participation, scope, department, year,
                new ArrayList<>(), room, null);
    }

    /**
     * Creates a club gathering, the third event type, booked 18:00-19:00
     * - used to show that the generic utilities work with every event
     * subclass.
     *
     * @param id the event ID used by the test
     * @param title the event title
     * @param daysFromToday days between today and the event date
     * @param capacity the maximum number of participants
     * @param room the room the gathering takes place in
     * @return the club gathering
     */
    public static ClubGathering gathering(String id, String title, int daysFromToday,
                                          int capacity, Room room) {
        return new ClubGathering(id, title, "Test event: " + title,
                LocalDate.now().plusDays(daysFromToday),
                LocalTime.of(18, 0), LocalTime.of(19, 0), capacity,
                ParticipationType.OPTIONAL, EventScope.ALL_STUDENTS, "", 0,
                new ArrayList<>(), room, null);
    }

    /**
     * Creates an optional seminar that only one department and academic
     * year can attend.
     *
     * @param id the event ID used by the test
     * @param title the event title
     * @param department the department allowed to attend
     * @param year the academic year allowed to attend
     * @param daysFromToday days between today and the event date
     * @param capacity the maximum number of participants
     * @param room the room the event takes place in
     * @return the students-only event
     */
    public static Event studentsOnlyEvent(String id, String title, String department,
                                          int year, int daysFromToday, int capacity, Room room) {
        return seminar(id, title, daysFromToday, capacity, room,
                ParticipationType.OPTIONAL, EventScope.SELECTED_STUDENTS, department, year);
    }
}

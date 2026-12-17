package com.sitogether.util;

import com.sitogether.model.Event;
import com.sitogether.model.Room;
import com.sitogether.model.Student;
import com.sitogether.testutil.TestData;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Tests for the generic search utility (concept 1: Generics).
//
// The same findFirst / findAll methods are executed here with three
// DIFFERENT object types (Event, Student, Room) and three different
// Predicate<T> conditions. That is the proof that one generic method
// serves the whole project with full type safety.
class CollectionSearchUtilTest {

    // ---------- findFirst with events ----------

    @Test
    @DisplayName("findFirst finds the first event matching a Predicate<Event>")
    void findFirstFindsMatchingEvent() {
        List<Event> events = new ArrayList<>();
        events.add(TestData.workshop("E1", "Java Basics Workshop", 3, 30, TestData.room("R1", 40)));
        events.add(TestData.workshop("E2", "Advanced Java Workshop", 4, 30, TestData.room("R2", 40)));
        events.add(TestData.gathering("E3", "AI Club Gathering", 5, 20, TestData.room("R3", 40)));

        // Arrange: the condition is a Predicate<Event>, so only events can
        // be passed to test() - the compiler guarantees the types.
        Predicate<Event> titleMentionsJava = event -> event.getTitle().contains("Java");

        // Act
        Event firstJavaEvent = CollectionSearchUtil.findFirst(events, titleMentionsJava);

        // Assert: the FIRST matching element is returned, not a later one.
        assertEquals("E1", firstJavaEvent.getEventId());
    }

    @Test
    @DisplayName("findFirst returns null when no event matches")
    void findFirstReturnsNullWhenNotFound() {
        List<Event> events = new ArrayList<>();
        events.add(TestData.workshop("E1", "Java Basics Workshop", 3, 30, TestData.room("R1", 40)));

        Event result = CollectionSearchUtil.findFirst(events,
                event -> event.getTitle().contains("Database"));

        assertNull(result);
    }

    @Test
    @DisplayName("findFirst on an empty list returns null")
    void findFirstOnEmptyListReturnsNull() {
        List<Event> events = new ArrayList<>();

        assertNull(CollectionSearchUtil.findFirst(events, event -> true));
    }

    // ---------- findFirst with students (same method, other type) ----------

    @Test
    @DisplayName("findFirst works with students and a Predicate<Student>")
    void findFirstWorksWithStudents() {
        List<Student> students = new ArrayList<>();
        students.add(TestData.student("SIT-ST-2029-00145", "Abel Bekele"));
        students.add(TestData.studentOf("SIT-ST-2030-00025", "Mekdes Alemu", "EE", 1));

        Student electricalStudent = CollectionSearchUtil.findFirst(students,
                student -> student.getDepartment().equals("EE"));

        assertEquals("SIT-ST-2030-00025", electricalStudent.getParticipantId());
    }

    // ---------- findFirst with rooms (third type) ----------

    @Test
    @DisplayName("findFirst works with rooms and a Predicate<Room>")
    void findFirstWorksWithRooms() {
        List<Room> rooms = new ArrayList<>();
        rooms.add(TestData.room("Small Room", 20));
        rooms.add(TestData.room("Big Room", 120));

        Room bigEnough = CollectionSearchUtil.findFirst(rooms, room -> room.getCapacity() >= 100);

        assertEquals("Big Room", bigEnough.getRoomName());
    }

    // ---------- findAll ----------

    @Test
    @DisplayName("findAll returns every event whose title contains the keyword")
    void findAllReturnsAllMatches() {
        List<Event> events = new ArrayList<>();
        events.add(TestData.workshop("E1", "Java Basics Workshop", 3, 30, TestData.room("R1", 40)));
        events.add(TestData.workshop("E2", "Advanced Java Workshop", 4, 30, TestData.room("R2", 40)));
        events.add(TestData.gathering("E3", "AI Club Gathering", 5, 20, TestData.room("R3", 40)));

        List<Event> javaEvents = CollectionSearchUtil.findAll(events,
                event -> event.getTitle().toLowerCase().contains("java"));

        assertEquals(2, javaEvents.size());
        assertEquals("E1", javaEvents.get(0).getEventId());
        assertEquals("E2", javaEvents.get(1).getEventId());
    }

    @Test
    @DisplayName("findAll returns an empty list when nothing matches")
    void findAllReturnsEmptyListWhenNothingMatches() {
        List<Event> events = new ArrayList<>();
        events.add(TestData.workshop("E1", "Java Basics Workshop", 3, 30, TestData.room("R1", 40)));

        List<Event> result = CollectionSearchUtil.findAll(events,
                event -> event.getTitle().contains("Quantum Physics"));

        assertTrue(result.isEmpty());
    }
}

package com.sitogether.util;

import com.sitogether.model.Event;
import com.sitogether.model.Room;
import com.sitogether.model.Student;
import com.sitogether.service.EventManager;
import com.sitogether.service.RegistrationManager;
import com.sitogether.testutil.TestData;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the searching and sorting algorithms.
 *
 * <p>Covered here:
 * <ul>
 *   <li>linear search for partial event-title matching (built on the
 *       generic {@code findAll} utility),</li>
 *   <li>binary search (iterative AND recursive) for exact event-ID
 *       lookup,</li>
 *   <li>the {@link com.sitogether.util.EventIdComparator} ordering that
 *       binary search depends on,</li>
 *   <li>empty collections and "not found" cases for every search.</li>
 * </ul>
 */
class SearchAlgorithmsTest {

    // Builds E1, E2, ... E12 in natural order so the list is sorted for
    // binary search (sort order and search order must use the SAME
    // comparator - EventIdComparator).
    private List<Event> sortedEventsById() {
        List<Event> events = new ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            events.add(TestData.workshop("E" + i, "Event number " + i, i, 30,
                    TestData.room("Room " + i, 40)));
        }
        return events;
    }

    // ---------- EventIdComparator ----------

    @Test
    @DisplayName("Event ID order is numeric: E2 comes before E10")
    void eventIdOrderIsNumeric() {
        Event e2 = TestData.workshop("E2", "Two", 3, 10, TestData.room("R", 40));
        Event e10 = TestData.workshop("E10", "Ten", 4, 10, TestData.room("R", 40));

        Comparator<Event> comparator = new EventIdComparator();

        assertTrue(comparator.compare(e2, e10) < 0, "E2 must sort before E10");
        assertTrue(comparator.compare(e10, e2) > 0, "E10 must sort after E2");
        assertEquals(0, comparator.compare(e2, TestData.workshop("E2", "Other title", 5, 10,
                TestData.room("R", 40))), "same ID compares as equal");
    }

    // ---------- iterative binary search ----------

    @Test
    @DisplayName("Iterative binary search finds an event by exact ID")
    void iterativeBinarySearchFindsEvent() {
        List<Event> events = sortedEventsById();

        int index = CollectionSearchUtil.binarySearchIterative(events,
                events.get(6), new EventIdComparator()); // E7

        assertEquals(6, index);
        assertEquals("E7", events.get(index).getEventId());
    }

    @Test
    @DisplayName("Iterative binary search returns -1 when the ID is not present")
    void iterativeBinarySearchNotFound() {
        List<Event> events = sortedEventsById();
        Event missing = TestData.workshop("E99", "Missing", 9, 10, TestData.room("R", 40));

        assertEquals(-1, CollectionSearchUtil.binarySearchIterative(events, missing,
                new EventIdComparator()));
    }

    @Test
    @DisplayName("Iterative binary search on an empty list returns -1")
    void iterativeBinarySearchOnEmptyList() {
        List<Event> events = new ArrayList<>();

        assertEquals(-1, CollectionSearchUtil.binarySearchIterative(events,
                TestData.workshop("E1", "X", 3, 10, TestData.room("R", 40)),
                new EventIdComparator()));
    }

    // ---------- recursive binary search ----------

    @Test
    @DisplayName("Recursive binary search finds an event by exact ID")
    void recursiveBinarySearchFindsEvent() {
        List<Event> events = sortedEventsById();

        int index = CollectionSearchUtil.binarySearchRecursive(events,
                events.get(3), new EventIdComparator()); // E4

        assertEquals(3, index);
        assertEquals("E4", events.get(index).getEventId());
    }

    @Test
    @DisplayName("Recursive binary search returns -1 when the ID is not present")
    void recursiveBinarySearchNotFound() {
        List<Event> events = sortedEventsById();
        Event missing = TestData.workshop("E50", "Missing", 9, 10, TestData.room("R", 40));

        assertEquals(-1, CollectionSearchUtil.binarySearchRecursive(events, missing,
                new EventIdComparator()));
    }

    @Test
    @DisplayName("Recursive binary search handles empty collections")
    void recursiveBinarySearchOnEmptyList() {
        List<Event> events = new ArrayList<>();

        assertEquals(-1, CollectionSearchUtil.binarySearchRecursive(events,
                TestData.workshop("E1", "X", 3, 10, TestData.room("R", 40)),
                new EventIdComparator()));
    }

    @Test
    @DisplayName("Recursive binary search works on a long list (100 events)")
    void recursiveBinarySearchOnLongList() {
        List<Event> events = new ArrayList<>();
        for (int i = 1; i <= 100; i++) {
            events.add(TestData.workshop("E" + i, "Event " + i, i, 10, TestData.room("R", 40)));
        }
        events.sort(new EventIdComparator());

        Event searched = events.get(76); // E77
        int index = CollectionSearchUtil.binarySearchRecursive(events, searched,
                new EventIdComparator());

        assertEquals(76, index);
        assertEquals("E77", events.get(index).getEventId());
    }

    // ---------- linear search: partial title matching ----------

    @Test
    @DisplayName("Linear search finds events by a partial, case-insensitive title")
    void linearSearchFindsPartialTitle() {
        List<Event> events = new ArrayList<>();
        events.add(TestData.workshop("E1", "Java Programming Workshop", 3, 30, TestData.room("R1", 40)));
        events.add(TestData.gathering("E2", "SIT AI Club Gathering", 4, 20, TestData.room("R2", 40)));
        events.add(TestData.seminar("E3", "Database Fundamentals Seminar", 5, 50, TestData.room("R3", 60),
                com.sitogether.enums.ParticipationType.OPTIONAL,
                com.sitogether.enums.EventScope.ALL_STUDENTS, "", 0));

        EventManager manager = new EventManager(events, new ArrayList<>(), new ArrayList<>(),
                new RegistrationManager());

        List<Event> matches = manager.searchEventsByTitle("club");

        assertEquals(1, matches.size());
        assertEquals("E2", matches.get(0).getEventId());
    }

    @Test
    @DisplayName("Empty keyword returns all events (the Show all button)")
    void emptyKeywordReturnsAllEvents() {
        List<Event> events = new ArrayList<>();
        events.add(TestData.workshop("E1", "Java Workshop", 3, 30, TestData.room("R1", 40)));
        events.add(TestData.gathering("E2", "AI Club", 4, 20, TestData.room("R2", 40)));

        EventManager manager = new EventManager(events, new ArrayList<>(), new ArrayList<>(),
                new RegistrationManager());

        assertEquals(2, manager.searchEventsByTitle("").size());
        assertEquals(2, manager.searchEventsByTitle(null).size());
    }

    @Test
    @DisplayName("Linear search with no match returns an empty list")
    void linearSearchNoMatchReturnsEmptyList() {
        List<Event> events = new ArrayList<>();
        events.add(TestData.workshop("E1", "Java Workshop", 3, 30, TestData.room("R1", 40)));

        EventManager manager = new EventManager(events, new ArrayList<>(), new ArrayList<>(),
                new RegistrationManager());

        assertTrue(manager.searchEventsByTitle("quantum").isEmpty());
    }

    // ---------- participant search through the generic utility ----------

    @Test
    @DisplayName("Student and staff lookup ignore case (generic findFirst)")
    void participantLookupIgnoresCase() {
        List<Student> students = new ArrayList<>();
        students.add(TestData.student("SIT-ST-2029-00145", "Abel Bekele"));

        EventManager manager = new EventManager(new ArrayList<>(), students, new ArrayList<>(),
                new RegistrationManager());

        assertEquals("Abel Bekele", manager.findStudent("sit-st-2029-00145").getFullName());
        assertNull(manager.findStudent("SIT-ST-9999-99999"));
        assertNull(manager.findStaff("SIT-SF-0001"));
    }

    // ---------- sorting correctness for the search precondition ----------

    @Test
    @DisplayName("Rooms sort by capacity with the hand-written insertion sort")
    void roomsSortByCapacity() {
        List<Room> rooms = new ArrayList<>();
        rooms.add(TestData.room("Hall", 500));
        rooms.add(TestData.room("Small", 25));
        rooms.add(TestData.room("Middle", 60));

        List<Room> sorted = CollectionSortUtil.roomsSortedByCapacity(rooms);

        assertEquals(25, sorted.get(0).getCapacity());
        assertEquals(60, sorted.get(1).getCapacity());
        assertEquals(500, sorted.get(2).getCapacity());
    }
}

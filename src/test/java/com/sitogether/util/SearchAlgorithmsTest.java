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
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Tests for the searching and sorting algorithms (concept 6).
//
// Covered here:
// - linear search for partial event-title matching (EventManager.searchEventsByTitle,
//   built on the generic findAll utility),
// - binary search (iterative AND recursive) for exact event-ID lookup,
// - the EventIdComparator ordering that binary search depends on,
// - empty collections and "not found" cases for every search.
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

    @Test
    @DisplayName("Numeric IDs sort before every non-numeric ID (two fixed groups)")
    void numericIdsSortBeforeNonNumericIds() {
        Event e2 = TestData.workshop("E2", "Two", 3, 10, TestData.room("R", 40));
        Event e10 = TestData.workshop("E10", "Ten", 4, 10, TestData.room("R", 40));
        // "Ezz" is E + letters: NOT a numeric ID.
        Event textId = TestData.workshop("Ezz", "Text ID", 5, 10, TestData.room("R", 40));

        Comparator<Event> comparator = new EventIdComparator();

        assertTrue(comparator.compare(e2, e10) < 0, "numeric: E2 before E10");
        assertTrue(comparator.compare(e10, textId) < 0,
                "every numeric ID sorts before every text ID");
        assertTrue(comparator.compare(e2, textId) < 0,
                "the groups stay consistent for any pair");
    }

    @Test
    @DisplayName("Malformed IDs (empty, prefix only, mixed, wrong prefix) sort as text without crashing")
    void malformedEventIdsSortAsTextWithoutCrashing() {
        Comparator<Event> comparator = new EventIdComparator();

        // All of these do NOT follow the E + digits pattern, so all of them
        // land in the text group - none of them may throw an exception.
        Event empty = TestData.workshop("", "Empty", 3, 10, TestData.room("R", 40));
        Event prefixOnly = TestData.workshop("E", "Prefix only", 3, 10, TestData.room("R", 40));
        Event mixed = TestData.workshop("E12a", "Letters after number", 3, 10, TestData.room("R", 40));
        Event negative = TestData.workshop("E-5", "Minus sign", 3, 10, TestData.room("R", 40));
        Event wrongPrefix = TestData.workshop("X5", "Wrong prefix", 3, 10, TestData.room("R", 40));
        Event hugeNumber = TestData.workshop("E99999999999999", "Too big for int", 3, 10,
                TestData.room("R", 40));

        // Pairs that must be text-ordered (asserting one direction is enough
        // here; the mixed-list test below checks the complete order).
        assertTrue(comparator.compare(mixed, hugeNumber) < 0,
                "'E12a' vs the huge number: both text IDs, compared as text");
        assertTrue(comparator.compare(negative, wrongPrefix) < 0,
                "'E-5' vs 'X5': compared as text");

        // A numeric ID still sorts before every malformed one.
        assertTrue(comparator.compare(TestData.workshop("E1", "One", 3, 10,
                TestData.room("R", 40)), empty) < 0);
        assertTrue(comparator.compare(TestData.workshop("E1", "One", 3, 10,
                TestData.room("R", 40)), prefixOnly) < 0);
    }

    @Test
    @DisplayName("A mixed numeric/text/malformed list sorts into ONE consistent order")
    void mixedIdListSortsIntoOneConsistentOrder() {
        List<Event> events = new ArrayList<>();
        for (String id : new String[] {"E12", "E1", "Ezz", "E3", "E20", "E100",
                "E2x", "E5", "", "E", "X7", "E44", "E7", "e6", "E2"}) {
            events.add(TestData.workshop(id, "Event " + id, 3, 10, TestData.room("R", 40)));
        }

        events.sort(new EventIdComparator());

        // Numeric group first (by number: E2 before E10), then the text
        // group (case-insensitive). This exact expectation also guards the
        // old transitivity trap: E9 < E10, E10 < E1z, but E9 > E1z can no
        // longer happen because numeric and text IDs never mix inside one
        // comparison chain.
        String[] expected = {"E1", "E2", "E3", "E5", "e6", "E7", "E12", "E20",
                "E44", "E100", "", "E", "E2x", "Ezz", "X7"};
        assertEquals(expected.length, events.size());
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], events.get(i).getEventId(), "position " + i);
        }
    }

    @Test
    @DisplayName("A null event ID sorts last without crashing")
    void nullEventIdSortsLastWithoutCrashing() {
        Event normal = TestData.workshop("E1", "Normal", 3, 10, TestData.room("R", 40));
        Event noId = TestData.workshop(null, "No ID", 3, 10, TestData.room("R", 40));

        Comparator<Event> comparator = new EventIdComparator();

        assertTrue(comparator.compare(normal, noId) < 0, "a real ID sorts before null");
        assertEquals(0, comparator.compare(noId, TestData.workshop(null, "Also no ID", 3, 10,
                TestData.room("R", 40))), "two null IDs compare as equal");

        // Sorting a list that contains a null ID must not throw.
        List<Event> events = new ArrayList<>();
        events.add(noId);
        events.add(normal);
        events.sort(new EventIdComparator());
        assertEquals("E1", events.get(0).getEventId());
        assertNull(events.get(1).getEventId());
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

    @Test
    @DisplayName("Binary search finds the FIRST and the LAST element of the sorted list")
    void binarySearchFindsFirstAndLastElement() {
        List<Event> events = sortedEventsById(); // E1 ... E12

        Event first = events.get(0);      // E1
        Event last = events.get(11);      // E12

        assertEquals(0, CollectionSearchUtil.binarySearchIterative(events, first,
                new EventIdComparator()));
        assertEquals(11, CollectionSearchUtil.binarySearchIterative(events, last,
                new EventIdComparator()));
        assertEquals(0, CollectionSearchUtil.binarySearchRecursive(events, first,
                new EventIdComparator()));
        assertEquals(11, CollectionSearchUtil.binarySearchRecursive(events, last,
                new EventIdComparator()));
    }

    @Test
    @DisplayName("Binary search works on a single-element list")
    void binarySearchOnSingleElementList() {
        Event only = TestData.workshop("E1", "Only event", 3, 10, TestData.room("R", 40));
        List<Event> events = new ArrayList<>();
        events.add(only);

        assertEquals(0, CollectionSearchUtil.binarySearchIterative(events, only,
                new EventIdComparator()));
        assertEquals(0, CollectionSearchUtil.binarySearchRecursive(events, only,
                new EventIdComparator()));

        Event missing = TestData.workshop("E2", "Not inside", 4, 10, TestData.room("R", 40));
        assertEquals(-1, CollectionSearchUtil.binarySearchIterative(events, missing,
                new EventIdComparator()));
        assertEquals(-1, CollectionSearchUtil.binarySearchRecursive(events, missing,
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

    @Test
    @DisplayName("Sort and binary search use the SAME comparator instance (mixed IDs)")
    void sortAndBinarySearchShareOneComparatorInstance() {
        // A deliberately mixed set of ID shapes - the hardest case, because
        // numeric and text IDs are interleaved after shuffling.
        List<Event> events = new ArrayList<>();
        for (String id : new String[] {"E12", "E1", "Ezz", "E3", "E20", "E100",
                "E2x", "E5", "", "E", "X7", "E44", "E7", "e6", "E2"}) {
            events.add(TestData.workshop(id, "Event " + id, 3, 10, TestData.room("R", 40)));
        }
        Collections.shuffle(events, new Random(42)); // deterministic shuffle

        // ONE comparator instance does the sorting AND the searching -
        // exactly the precondition the binary search utilities document.
        Comparator<Event> comparator = new EventIdComparator();
        events.sort(comparator);

        // Every event must be found again, at the index its ID belongs to.
        for (int i = 0; i < events.size(); i++) {
            Event event = events.get(i);
            int iterative = CollectionSearchUtil.binarySearchIterative(events, event, comparator);
            int recursive = CollectionSearchUtil.binarySearchRecursive(events, event, comparator);
            assertEquals(i, iterative, "iterative search for " + event.getEventId());
            assertEquals(i, recursive, "recursive search for " + event.getEventId());
        }

        // A missing ID is reported as not found with the same comparator.
        Event missing = TestData.workshop("E999", "Missing", 3, 10, TestData.room("R", 40));
        assertEquals(-1, CollectionSearchUtil.binarySearchIterative(events, missing, comparator));
        assertEquals(-1, CollectionSearchUtil.binarySearchRecursive(events, missing, comparator));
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

package com.sitogether.util;

import com.sitogether.model.Event;
import com.sitogether.model.Room;
import com.sitogether.model.Staff;
import com.sitogether.model.Student;
import com.sitogether.testutil.TestData;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Tests for the sorting utility (concept 6, sorting part).
//
// The hand-written insertion sort is checked for correctness AND stability
// (equal elements keep their original order). The production helpers
// (events by date, participants alphabetically) are checked with realistic
// SITogether data.
class CollectionSortUtilTest {

    // ---------- the explicitly implemented insertion sort ----------

    @Test
    @DisplayName("Insertion sort orders rooms from smallest to largest capacity")
    void insertionSortOrdersRooms() {
        List<Room> rooms = new ArrayList<>();
        rooms.add(TestData.room("Hall", 500));
        rooms.add(TestData.room("Small", 25));
        rooms.add(TestData.room("Middle", 60));
        rooms.add(TestData.room("Tiny", 10));

        CollectionSortUtil.insertionSort(rooms,
                (first, second) -> Integer.compare(first.getCapacity(), second.getCapacity()));

        assertEquals(10, rooms.get(0).getCapacity());
        assertEquals(25, rooms.get(1).getCapacity());
        assertEquals(60, rooms.get(2).getCapacity());
        assertEquals(500, rooms.get(3).getCapacity());
    }

    @Test
    @DisplayName("Insertion sort is stable: equal capacities keep their campus order")
    void insertionSortIsStable() {
        List<Room> rooms = new ArrayList<>();
        rooms.add(TestData.room("Classroom 001", 40));
        rooms.add(TestData.room("Classroom 100", 40));
        rooms.add(TestData.room("Classroom 200", 40));
        rooms.add(TestData.room("Hall", 500));

        CollectionSortUtil.insertionSort(rooms,
                (first, second) -> Integer.compare(first.getCapacity(), second.getCapacity()));

        // All classrooms have capacity 40, so their original order is kept.
        assertEquals("Classroom 001", rooms.get(0).getRoomName());
        assertEquals("Classroom 100", rooms.get(1).getRoomName());
        assertEquals("Classroom 200", rooms.get(2).getRoomName());
        assertEquals("Hall", rooms.get(3).getRoomName());
    }

    @Test
    @DisplayName("Insertion sort handles empty and single-element lists")
    void insertionSortHandlesSmallLists() {
        List<Room> empty = new ArrayList<>();
        CollectionSortUtil.insertionSort(empty,
                (first, second) -> Integer.compare(first.getCapacity(), second.getCapacity()));
        assertTrue(empty.isEmpty());

        List<Room> single = new ArrayList<>();
        single.add(TestData.room("Only", 30));
        CollectionSortUtil.insertionSort(single,
                (first, second) -> Integer.compare(first.getCapacity(), second.getCapacity()));
        assertEquals(1, single.size());
    }

    @Test
    @DisplayName("roomsSortedByCapacity returns a sorted copy and keeps the input list")
    void roomsSortedByCapacityKeepsInput() {
        List<Room> rooms = new ArrayList<>();
        rooms.add(TestData.room("Hall", 500));
        rooms.add(TestData.room("Small", 25));

        List<Room> sorted = CollectionSortUtil.roomsSortedByCapacity(rooms);

        assertEquals(25, sorted.get(0).getCapacity());
        assertEquals(500, rooms.get(0).getCapacity(), "the input list is not changed");
    }

    // ---------- production sorting: events by date ----------

    @Test
    @DisplayName("Events sort by date, then by start time")
    void eventsSortByDateThenTime() {
        List<Event> events = new ArrayList<>();
        events.add(TestData.workshop("E1", "Later", 5, 10, TestData.room("R1", 40)));
        events.add(TestData.workshop("E2", "Earliest", 2, 10, TestData.room("R2", 40)));
        // Same day as E2 but later start time -> E4 must come after E2.
        Event sameDayLate = new com.sitogether.model.Seminar("E3", "Same day late", "desc",
                LocalDate.now().plusDays(2), LocalTime.of(15, 0), LocalTime.of(17, 0), 10,
                com.sitogether.enums.ParticipationType.OPTIONAL,
                com.sitogether.enums.EventScope.ALL_STUDENTS, "", 0,
                new ArrayList<>(), TestData.room("R3", 40), null);
        events.add(sameDayLate);

        List<Event> sorted = CollectionSortUtil.eventsSortedByDate(events);

        assertEquals("E2", sorted.get(0).getEventId());
        assertEquals("E3", sorted.get(1).getEventId());
        assertEquals("E1", sorted.get(2).getEventId());
    }

    // ---------- production sorting: participants alphabetically ----------

    @Test
    @DisplayName("Students sort alphabetically, case-insensitive")
    void studentsSortAlphabetically() {
        List<Student> students = new ArrayList<>();
        students.add(TestData.student("SIT-ST-1", "zack"));
        students.add(TestData.student("SIT-ST-2", "Abel"));
        students.add(TestData.student("SIT-ST-3", "Berta"));

        List<Student> sorted = CollectionSortUtil.participantsSortedByName(students);

        assertEquals("Abel", sorted.get(0).getFullName());
        assertEquals("Berta", sorted.get(1).getFullName());
        assertEquals("zack", sorted.get(2).getFullName());
    }

    @Test
    @DisplayName("The same sort works for staff members (Participant subclasses)")
    void staffSortAlphabetically() {
        List<Staff> staff = new ArrayList<>();
        staff.add(TestData.staff("SIT-SF-2", "Tolosa"));
        staff.add(TestData.staff("SIT-SF-1", "Almaz"));

        List<Staff> sorted = CollectionSortUtil.participantsSortedByName(staff);

        assertEquals("Almaz", sorted.get(0).getFullName());
        assertEquals("Tolosa", sorted.get(1).getFullName());
    }

    @Test
    @DisplayName("Sorting an empty participant list returns an empty list")
    void emptyParticipantListSortsToEmpty() {
        List<Student> students = new ArrayList<>();

        assertTrue(CollectionSortUtil.participantsSortedByName(students).isEmpty());
    }
}

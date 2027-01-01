package com.sitogether.service;

import com.sitogether.enums.EventPriority;
import com.sitogether.enums.EventStatus;
import com.sitogether.model.Event;
import com.sitogether.model.Room;
import com.sitogether.testutil.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for the priority-based scheduling suggestions (professor's
 * comment 2). All rooms here are small campus rooms plus two lecture
 * halls, so the "200 participants but both lecture halls are occupied"
 * scenario can be reproduced.
 */
class SchedulingManagerTest {

    private Room lectureHall1;    // capacity 500
    private Room lectureHall2;    // capacity 500
    private Room classroom100;    // capacity 100
    private List<Room> rooms;
    private List<Event> events;
    private SchedulingManager schedulingManager;
    private final LocalDate date = LocalDate.now().plusDays(5);

    @BeforeEach
    void setUp() {
        lectureHall1 = TestData.room("Lecture Hall 1", 500);
        lectureHall2 = TestData.room("Lecture Hall 2", 500);
        classroom100 = TestData.room("Classroom 100", 100);
        Room classroom101 = TestData.room("Classroom 101", 60);
        Room classroom102 = TestData.room("Classroom 102", 60);
        rooms = new ArrayList<>(List.of(lectureHall1, lectureHall2, classroom100, classroom101, classroom102));
        events = new ArrayList<>();
        schedulingManager = new SchedulingManager(rooms, events);
    }

    // Books one room with an upcoming event (10:00-12:00 by default).
    private Event bookRoom(String eventId, Room room, int daysFromToday, int participants) {
        Event event = TestData.workshop(eventId, "Booked " + eventId, daysFromToday,
                participants, room);
        event.setDate(date);
        event.setStartTime(LocalTime.of(10, 0));
        event.setEndTime(LocalTime.of(12, 0));
        events.add(event);
        return event;
    }

    // ---------- 1. normal room recommendations still work ----------

    @Test
    @DisplayName("The scheduling manager still recommends free rooms, smallest first")
    void normalRoomRecommendationsStillWork() {
        SchedulingManager.SchedulePlan plan = schedulingManager.planSchedule(date,
                LocalTime.of(9, 0), LocalTime.of(10, 0), 30, null, EventPriority.NORMAL);

        assertTrue(plan.hasSingleRoom());
        assertEquals(5, plan.getAvailableSingleRooms().size());
        assertEquals(60, plan.getAvailableSingleRooms().get(0).getCapacity(),
                "smallest suitable room first");
        assertEquals(500, plan.getAvailableSingleRooms().get(4).getCapacity());
        assertFalse(plan.hasMultiRoom(), "a single room fits, so no multi-room suggestion");
    }

    // ---------- 2./3. priority is stored and defaults to NORMAL ----------

    @Test
    @DisplayName("A new event defaults to NORMAL priority and can be changed")
    void eventPriorityDefaultsToNormal() {
        Event event = TestData.workshop("E1", "Priority Test", 5, 10,
                TestData.room("Classroom 001", 40));
        assertEquals(EventPriority.NORMAL, event.getPriority(), "default priority is NORMAL");
        event.setPriority(EventPriority.HIGH);
        assertEquals(EventPriority.HIGH, event.getPriority());
        event.setPriority(null);
        assertEquals(EventPriority.NORMAL, event.getPriority(), "null falls back to NORMAL");
    }

    // ---------- 4. a booked room is rejected ----------

    @Test
    @DisplayName("A room already booked by another event is not offered and is reported as a conflict")
    void bookedRoomIsRejected() {
        bookRoom("E1", classroom100, 5, 20);

        SchedulingManager.SchedulePlan plan = schedulingManager.planSchedule(date,
                LocalTime.of(11, 0), LocalTime.of(13, 0), 30, null, EventPriority.NORMAL);

        assertFalse(plan.getAvailableSingleRooms().contains(classroom100),
                "the booked room is not recommended");
        assertEquals(1, plan.getConflicts().size());
        assertEquals(classroom100, plan.getConflicts().get(0).getRoom());
        assertEquals("E1", plan.getConflicts().get(0).getEvent().getEventId());
        assertTrue(plan.getConflicts().get(0).describe().contains("Normal priority"),
                "the conflict report includes the priority of the blocking event");
    }

    // ---------- 5. a large event gets alternative suggestions ----------

    @Test
    @DisplayName("A 200-participant event with both lecture halls occupied receives alternatives")
    void largeEventReceivesAlternativeSuggestions() {
        bookRoom("E1", lectureHall1, 5, 400);
        bookRoom("E2", lectureHall2, 5, 400);

        SchedulingManager.SchedulePlan plan = schedulingManager.planSchedule(date,
                LocalTime.of(10, 0), LocalTime.of(12, 0), 200, null, EventPriority.NORMAL);

        assertFalse(plan.hasSingleRoom(), "no single room fits 200 participants");
        assertTrue(plan.hasMultiRoom(),
                "the arrangement of free rooms is suggested instead of just 'no room'");
        assertTrue(plan.getMultiRoomTotalCapacity() >= 200,
                "the arrangement fits all participants");
        assertFalse(plan.getConflicts().isEmpty(),
                "the booked lecture halls are reported with their blocking events");

        // Alternative times are offered too.
        assertTrue(plan.hasAlternatives(), "alternative time slots are suggested");
    }

    // ---------- 6. multi-room capacity is calculated correctly ----------

    @Test
    @DisplayName("The multi-room arrangement fits and its capacity is the sum of the rooms")
    void multiRoomCapacityIsCalculatedCorrectly() {
        bookRoom("E1", lectureHall1, 5, 400);
        bookRoom("E2", lectureHall2, 5, 400);

        SchedulingManager.SchedulePlan plan = schedulingManager.planSchedule(date,
                LocalTime.of(10, 0), LocalTime.of(12, 0), 200, null, EventPriority.NORMAL);

        List<Room> arrangement = plan.getMultiRoomArrangement();
        int sum = 0;
        for (Room room : arrangement) {
            sum += room.getCapacity();
        }
        assertEquals(sum, plan.getMultiRoomTotalCapacity());
        assertTrue(sum >= 200, "the combined capacity fits 200 participants");
        assertTrue(arrangement.size() >= 2, "a multi-room arrangement uses several rooms");
        assertTrue(arrangement.size() <= SchedulingManager.MAX_MULTI_ROOMS,
                "at most five rooms are combined (operationally reasonable)");
        // Largest rooms first, so the audience is split across few rooms.
        assertEquals(100, arrangement.get(0).getCapacity());
    }

    @Test
    @DisplayName("No multi-room arrangement is suggested when the free rooms together are too small")
    void noImpossibleMultiRoomSuggestion() {
        // Only the two small classrooms are free: 40 + 40 < 200.
        bookRoom("E1", lectureHall1, 5, 400);
        bookRoom("E2", lectureHall2, 5, 400);
        bookRoom("E3", classroom100, 5, 20);

        SchedulingManager.SchedulePlan plan = schedulingManager.planSchedule(date,
                LocalTime.of(10, 0), LocalTime.of(12, 0), 200, null, EventPriority.NORMAL);

        assertFalse(plan.hasSingleRoom());
        assertFalse(plan.hasMultiRoom(), "80 free seats can never fit 200 participants");
        assertTrue(plan.hasAlternatives(),
                "instead, alternative times are the practical suggestion");
    }

    // ---------- 7. a room cannot be assigned to overlapping events ----------

    @Test
    @DisplayName("Overlapping bookings of the same room are rejected, back-to-back is allowed")
    void overlappingAssignmentsAreRejected() {
        bookRoom("E1", classroom100, 5, 20);

        // Overlapping (10:00-12:00 booking, asking 11:00-13:00): rejected.
        assertFalse(schedulingManager.recommendRooms(date, LocalTime.of(11, 0),
                LocalTime.of(13, 0), 30, null).contains(classroom100),
                "an overlapping assignment is never offered");

        // Back-to-back (12:00 start) is allowed.
        assertTrue(schedulingManager.recommendRooms(date, LocalTime.of(12, 0),
                LocalTime.of(14, 0), 30, null).contains(classroom100));
    }

    // ---------- 8. existing bookings are never displaced ----------

    @Test
    @DisplayName("A CRITICAL priority event never moves or cancels an existing booking")
    void existingEventsAreNeverDisplaced() {
        Event bookedEvent = bookRoom("E1", lectureHall1, 5, 400);

        // Even a CRITICAL event of the same size only gets a report.
        SchedulingManager.SchedulePlan plan = schedulingManager.planSchedule(date,
                LocalTime.of(10, 0), LocalTime.of(12, 0), 400, null, EventPriority.CRITICAL);

        assertEquals(EventStatus.UPCOMING, bookedEvent.getStatus(),
                "the existing booking is untouched");
        assertFalse(plan.getAvailableSingleRooms().contains(lectureHall1),
                "the booked room is not silently re-assigned");
        assertEquals("E1", plan.getConflicts().get(0).getEvent().getEventId(),
                "the conflict is reported so the coordinator can act");
        assertTrue(plan.getConflicts().get(0).describe().contains("Normal priority"),
                "the report shows the priority of the blocking event");
        assertEquals(EventPriority.CRITICAL, plan.getPriority(),
                "the requested priority is echoed in the plan");
    }

    // ---------- 9. cancelling releases the room ----------

    @Test
    @DisplayName("After cancelling the blocking event its room is recommended again")
    void cancellingReleasesRooms() {
        Event bookedEvent = bookRoom("E1", classroom100, 5, 20);

        assertFalse(schedulingManager.recommendRooms(date, LocalTime.of(11, 0),
                LocalTime.of(13, 0), 30, null).contains(classroom100));

        bookedEvent.setStatus(EventStatus.CANCELLED);
        assertTrue(schedulingManager.recommendRooms(date, LocalTime.of(11, 0),
                LocalTime.of(13, 0), 30, null).contains(classroom100),
                "the cancelled event frees its room slot");
    }

    // ---------- priority widens the alternative search ----------

    @Test
    @DisplayName("NORMAL priority searches the same day only; CRITICAL also searches following days")
    void priorityInfluencesTheAlternativeSearch() {
        // One campus room, busy the whole scheduling day.
        Room bigRoom = TestData.room("Auditorium", 500);
        rooms.clear();
        rooms.add(bigRoom);
        schedulingManager = new SchedulingManager(rooms, events);
        bookRoom("E1", bigRoom, 5, 400)
                .setStartTime(LocalTime.of(7, 0));
        // Extend the booking to cover the whole day (07:00-22:00).
        events.get(0).setEndTime(LocalTime.of(22, 0));

        SchedulingManager.SchedulePlan normalPlan = schedulingManager.planSchedule(date,
                LocalTime.of(10, 0), LocalTime.of(12, 0), 200, null, EventPriority.NORMAL);
        assertFalse(normalPlan.hasAlternatives(),
                "NORMAL events are only searched on the requested day, which is fully booked");

        SchedulingManager.SchedulePlan criticalPlan = schedulingManager.planSchedule(date,
                LocalTime.of(10, 0), LocalTime.of(12, 0), 200, null, EventPriority.CRITICAL);
        assertTrue(criticalPlan.hasAlternatives(),
                "CRITICAL events also search the following days");
        assertEquals(date.plusDays(1), criticalPlan.getAlternativeSlots().get(0).getDate(),
                "the first alternative is the same time on the next free day");
    }

    // ---------- editing ignores the event's own bookings ----------

    @Test
    @DisplayName("While editing, the event's own bookings are ignored like in the RoomManager")
    void editingIgnoresOwnBooking() {
        Event ownEvent = bookRoom("E1", classroom100, 5, 20);

        SchedulingManager.SchedulePlan plan = schedulingManager.planSchedule(date,
                LocalTime.of(10, 0), LocalTime.of(12, 0), 30, ownEvent, EventPriority.NORMAL);

        assertTrue(plan.getAvailableSingleRooms().contains(classroom100),
                "the event's own booking is not treated as a conflict");
    }
}

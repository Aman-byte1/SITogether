package com.sitogether.service;

import com.sitogether.enums.EventStatus;
import com.sitogether.exception.RoomConflictException;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Unit tests for room availability, conflict detection and the sorted
// room recommendations (concept 3: JUnit; concept 6: sorting + searching).
//
// All events in this class are placed on the same future date and use
// overlapping or non-overlapping times to test the conflict rule.
class RoomManagerTest {

    private Room lectureHall;   // capacity 500
    private Room classroom;     // capacity 40
    private List<Event> events;
    private RoomManager manager;
    private final LocalDate date = LocalDate.now().plusDays(5);

    @BeforeEach
    void setUp() {
        lectureHall = TestData.room("Lecture Hall 1", 500);
        classroom = TestData.room("Classroom 001", 40);
        events = new ArrayList<>();
        manager = new RoomManager(new ArrayList<>(List.of(lectureHall, classroom)), events);
    }

    private Event bookedEvent(String id, LocalTime start, LocalTime end, Room room, EventStatus status) {
        Event event = TestData.workshop(id, "Booked " + id, 5, 10, room);
        event.setStatus(status);
        // The helper books 10:00-12:00; shift the times as requested.
        event.setDate(date);
        event.setStartTime(start);
        event.setEndTime(end);
        return event;
    }

    // ---------- availability ----------

    @Test
    @DisplayName("A room without bookings is available")
    void freeRoomIsAvailable() {
        assertTrue(manager.isAvailable(classroom, date, LocalTime.of(9, 0), LocalTime.of(10, 0), null));
    }

    @Test
    @DisplayName("A room is not available when times overlap an existing event")
    void overlappingTimeIsNotAvailable() {
        events.add(bookedEvent("E1", LocalTime.of(10, 0), LocalTime.of(12, 0), classroom,
                EventStatus.UPCOMING));

        assertFalse(manager.isAvailable(classroom, date, LocalTime.of(11, 0), LocalTime.of(13, 0), null));
    }

    @Test
    @DisplayName("Back-to-back bookings do not conflict (12:00 end = 12:00 start)")
    void touchingTimesDoNotConflict() {
        events.add(bookedEvent("E1", LocalTime.of(10, 0), LocalTime.of(12, 0), classroom,
                EventStatus.UPCOMING));

        assertTrue(manager.isAvailable(classroom, date, LocalTime.of(12, 0), LocalTime.of(14, 0), null));
    }

    @Test
    @DisplayName("Different rooms and different dates never conflict")
    void differentRoomOrDateIsFree() {
        events.add(bookedEvent("E1", LocalTime.of(10, 0), LocalTime.of(12, 0), classroom,
                EventStatus.UPCOMING));

        assertTrue(manager.isAvailable(lectureHall, date, LocalTime.of(11, 0), LocalTime.of(13, 0), null),
                "same time, other room");
        assertTrue(manager.isAvailable(classroom, date.plusDays(1), LocalTime.of(11, 0),
                        LocalTime.of(13, 0), null),
                "same room, other date");
    }

    @Test
    @DisplayName("Completed and cancelled events free their room slot")
    void finishedEventsDoNotBlockRooms() {
        events.add(bookedEvent("E1", LocalTime.of(10, 0), LocalTime.of(12, 0), classroom,
                EventStatus.COMPLETED));
        events.add(bookedEvent("E2", LocalTime.of(10, 0), LocalTime.of(12, 0), classroom,
                EventStatus.CANCELLED));

        assertTrue(manager.isAvailable(classroom, date, LocalTime.of(11, 0), LocalTime.of(13, 0), null));
    }

    @Test
    @DisplayName("An event does not conflict with its own booking (eventToIgnore)")
    void eventIgnoresItsOwnBooking() {
        Event event = bookedEvent("E1", LocalTime.of(10, 0), LocalTime.of(12, 0), classroom,
                EventStatus.UPCOMING);
        events.add(event);

        assertTrue(manager.isAvailable(classroom, date, LocalTime.of(10, 0), LocalTime.of(12, 0), event),
                "the event's own booking is ignored");
    }

    // ---------- room conflict exception ----------

    @Test
    @DisplayName("validateAvailable throws RoomConflictException for a booked slot")
    void validateAvailableThrowsOnConflict() {
        events.add(bookedEvent("E1", LocalTime.of(10, 0), LocalTime.of(12, 0), classroom,
                EventStatus.UPCOMING));

        RoomConflictException exception = assertThrows(RoomConflictException.class,
                () -> manager.validateAvailable(classroom, date,
                        LocalTime.of(11, 0), LocalTime.of(13, 0), null));

        assertTrue(exception.getMessage().contains("Classroom 001"));
    }

    @Test
    @DisplayName("validateAvailable does not throw for a free slot")
    void validateAvailablePassesForFreeSlot() {
        events.add(bookedEvent("E1", LocalTime.of(10, 0), LocalTime.of(12, 0), classroom,
                EventStatus.UPCOMING));

        // No exception expected here.
        manager.validateAvailable(classroom, date, LocalTime.of(12, 0), LocalTime.of(14, 0), null);
        manager.validateAvailable(lectureHall, date, LocalTime.of(11, 0), LocalTime.of(13, 0), null);
    }

    // ---------- recommendations (insertion sort by capacity) ----------

    @Test
    @DisplayName("recommendRooms sorts free rooms from smallest to largest capacity")
    void recommendationsAreSortedByCapacity() {
        Room middle = TestData.room("Classroom 100", 100);
        manager = new RoomManager(new ArrayList<>(List.of(lectureHall, classroom, middle)), events);

        List<Room> recommended = manager.recommendRooms(date,
                LocalTime.of(9, 0), LocalTime.of(10, 0), 30, null);

        assertEquals(3, recommended.size());
        assertEquals(40, recommended.get(0).getCapacity());
        assertEquals(100, recommended.get(1).getCapacity());
        assertEquals(500, recommended.get(2).getCapacity());
    }

    @Test
    @DisplayName("recommendRooms only returns rooms big enough for the expected participants")
    void recommendationsRespectCapacity() {
        Room middle = TestData.room("Classroom 100", 100);
        manager = new RoomManager(new ArrayList<>(List.of(lectureHall, classroom, middle)), events);

        List<Room> recommended = manager.recommendRooms(date,
                LocalTime.of(9, 0), LocalTime.of(10, 0), 60, null);

        assertEquals(2, recommended.size());
        assertEquals(100, recommended.get(0).getCapacity());
        assertEquals(500, recommended.get(1).getCapacity());
    }

    @Test
    @DisplayName("A booked room is not recommended again (conflict detection)")
    void bookedRoomIsNotRecommended() {
        events.add(bookedEvent("E1", LocalTime.of(10, 0), LocalTime.of(12, 0), classroom,
                EventStatus.UPCOMING));

        List<Room> recommended = manager.recommendRooms(date,
                LocalTime.of(11, 0), LocalTime.of(13, 0), 10, null);

        assertEquals(1, recommended.size());
        assertEquals("Lecture Hall 1", recommended.get(0).getRoomName());
    }

    @Test
    @DisplayName("recommendRooms with no suitable room returns an empty list")
    void noSuitableRoomReturnsEmptyList() {
        List<Room> recommended = manager.recommendRooms(date,
                LocalTime.of(9, 0), LocalTime.of(10, 0), 1000, null);

        assertTrue(recommended.isEmpty());
    }

    @Test
    @DisplayName("recommendRooms on an empty room list returns an empty list")
    void emptyRoomListReturnsEmptyRecommendations() {
        RoomManager emptyManager = new RoomManager(new ArrayList<>(), events);

        assertTrue(emptyManager.recommendRooms(date,
                LocalTime.of(9, 0), LocalTime.of(10, 0), 10, null).isEmpty());
    }
}

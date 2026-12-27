package com.sitogether.service;

import com.sitogether.enums.EventStatus;
import com.sitogether.exception.RoomConflictException;
import com.sitogether.model.Event;
import com.sitogether.model.Room;
import com.sitogether.util.CollectionSortUtil;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

// RoomManager knows all rooms and checks which room can be recommended
// for an event without creating a time conflict.
//
// The recommendation list is ordered with the insertion sort WE implemented
// (CollectionSortUtil.insertionSort) - it is our explicit sorting-algorithm
// demonstration and at the same time the real production order of the
// "Find available rooms" list.
public class RoomManager {
    private final List<Room> rooms;
    private final List<Event> events;

    public RoomManager(List<Room> rooms, List<Event> events) {
        this.rooms = rooms;
        this.events = events;
    }

    public List<Room> getRooms() { return rooms; }

    // Returns all free rooms that are big enough, sorted from the smallest
    // to the largest room, so the first suggestion is the best one.
    // eventToIgnore is used when updating an event: the event's own booking
    // must not be treated as a conflict.
    public List<Room> recommendRooms(LocalDate date, LocalTime start, LocalTime end,
                                     int expectedParticipants, Event eventToIgnore) {
        List<Room> suitableRooms = new ArrayList<>();
        for (Room room : rooms) {
            if (room.getCapacity() >= expectedParticipants
                    && isAvailable(room, date, start, end, eventToIgnore)) {
                suitableRooms.add(room);
            }
        }
        // Our own insertion sort: smallest capacity first. The sort is
        // stable, so rooms with equal capacity stay in campus order.
        CollectionSortUtil.insertionSort(suitableRooms,
                (first, second) -> Integer.compare(first.getCapacity(), second.getCapacity()));
        return suitableRooms;
    }

    // A room is available when no other event uses it at an overlapping
    // time on the same date. Two events overlap when one starts before
    // the other one ends. Only upcoming events block a room: completed
    // and cancelled events free their room slot for new bookings.
    public boolean isAvailable(Room room, LocalDate date, LocalTime start, LocalTime end,
                               Event eventToIgnore) {
        for (Event event : events) {
            if (eventToIgnore != null
                    && (event == eventToIgnore
                    || event.getEventId().equalsIgnoreCase(eventToIgnore.getEventId()))) {
                continue; // ignore the event being updated
            }
            if (event.getStatus() != EventStatus.UPCOMING) continue; // finished or cancelled
            if (event.getRoom() != room
                    && !event.getRoom().getRoomName().equals(room.getRoomName())) {
                continue; // different room, no problem
            }
            if (!event.getDate().equals(date)) continue;    // different date, no problem

            boolean overlaps = start.isBefore(event.getEndTime())
                    && event.getStartTime().isBefore(end);
            if (overlaps) return false;
        }
        return true;
    }

    // Same check as isAvailable, but for callers that cannot continue with
    // a conflicted room: instead of a boolean it throws the custom
    // RoomConflictException with a readable message. AppContext calls this
    // before every event save, so a booking conflict can never reach the
    // database, even if a screen forgets to check first.
    // (The exception is unchecked; the "throws" clause documents the intent.)
    public void validateAvailable(Room room, LocalDate date, LocalTime start, LocalTime end,
                                  Event eventToIgnore) throws RoomConflictException {
        if (!isAvailable(room, date, start, end, eventToIgnore)) {
            throw new RoomConflictException(room.getRoomName()
                    + " is already booked on " + date + " between " + start
                    + " and " + end + " by another event. Choose a different room or time.");
        }
    }
}

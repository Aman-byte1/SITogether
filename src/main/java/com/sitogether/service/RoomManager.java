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

/**
 * Knows all campus rooms and checks which room can be recommended for
 * an event without creating a time conflict.
 *
 * <p>The recommendation list is ordered with the insertion sort
 * implemented in {@link CollectionSortUtil#insertionSort(List,
 * java.util.Comparator)} - the explicit sorting-algorithm demonstration
 * and at the same time the real production order of the "Find available
 * rooms" list. The conflict rules treat every room of an event as
 * reserved, including the additional rooms of a multi-room event.
 *
 * <p>Like all managers this class works on the in-memory lists that
 * {@link com.sitogether.app.AppContext} loads fresh from SQLite inside
 * each write transaction; it contains no SQL.
 */
public class RoomManager {
    private final List<Room> rooms;
    private final List<Event> events;

    /**
     * Creates a room manager working on the given room and event lists.
     *
     * @param rooms the campus rooms used for the recommendations
     * @param events the events whose bookings block their rooms
     */
    public RoomManager(List<Room> rooms, List<Event> events) {
        this.rooms = rooms;
        this.events = events;
    }

    /**
     * Returns the campus rooms this manager works with.
     *
     * @return the list of campus rooms
     */
    public List<Room> getRooms() { return rooms; }

    /**
     * Returns all free rooms that are big enough for the expected
     * participants, sorted from the smallest to the largest room, so
     * the first suggestion is the best one.
     *
     * @param date the requested date
     * @param start the requested start time
     * @param end the requested end time
     * @param expectedParticipants the number of seats needed
     * @param eventToIgnore used when updating an event: the event's own
     *                      booking must not be treated as a conflict;
     *                      {@code null} for a new event
     * @return the free and big-enough rooms, sorted by ascending capacity
     */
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

    /**
     * Checks whether one room is free at the requested date and time.
     *
     * <p>A room is available when no other event uses it at an
     * overlapping time on the same date. Two events overlap when one
     * starts before the other one ends (back-to-back bookings are
     * allowed). Only upcoming events block a room: completed and
     * cancelled events free their room slot for new bookings. A
     * multi-room event blocks EVERY room it reserved (main +
     * additional).
     *
     * @param room the room to check
     * @param date the requested date
     * @param start the requested start time
     * @param end the requested end time
     * @param eventToIgnore the event being updated (its own booking is
     *                      not a conflict), or {@code null} for a new event
     * @return {@code true} when the room is free for the requested slot
     */
    public boolean isAvailable(Room room, LocalDate date, LocalTime start, LocalTime end,
                               Event eventToIgnore) {
        for (Event event : events) {
            if (eventToIgnore != null
                    && (event == eventToIgnore
                    || event.getEventId().equalsIgnoreCase(eventToIgnore.getEventId()))) {
                continue; // ignore the event being updated
            }
            if (event.getStatus() != EventStatus.UPCOMING) continue; // finished or cancelled
            if (!usesRoom(event, room)) continue;      // different room, no problem
            if (!event.getDate().equals(date)) continue;    // different date, no problem

            boolean overlaps = start.isBefore(event.getEndTime())
                    && event.getStartTime().isBefore(end);
            if (overlaps) return false;
        }
        return true;
    }

    /**
     * Checks a whole list of rooms at once (multi-room arrangements):
     * every room must be free, otherwise the arrangement does not work.
     *
     * @param roomList the rooms to check, all at the same date and time
     * @param date the requested date
     * @param start the requested start time
     * @param end the requested end time
     * @param eventToIgnore the event being updated (its own bookings are
     *                      not a conflict), or {@code null} for a new event
     * @return {@code true} only when every room of the list is free
     */
    public boolean isAvailable(List<Room> roomList, LocalDate date, LocalTime start,
                               LocalTime end, Event eventToIgnore) {
        for (Room room : roomList) {
            if (!isAvailable(room, date, start, end, eventToIgnore)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Validates a whole list of rooms for a requested slot and throws
     * the custom {@link RoomConflictException} naming the first
     * conflicted room.
     *
     * <p>Used by {@link com.sitogether.app.AppContext} before every
     * event save, so a booking conflict can never reach the database,
     * even if a caller forgot to check availability first - also for
     * the additional rooms of a multi-room event.
     *
     * @param roomList the rooms to validate, all at the same date and time
     * @param date the requested date
     * @param start the requested start time
     * @param end the requested end time
     * @param eventToIgnore the event being updated (its own bookings are
     *                      not a conflict), or {@code null} for a new event
     * @throws RoomConflictException when any room of the list is booked
     *         at an overlapping time
     */
    public void validateAvailable(List<Room> roomList, LocalDate date, LocalTime start,
                                  LocalTime end, Event eventToIgnore) throws RoomConflictException {
        for (Room room : roomList) {
            validateAvailable(room, date, start, end, eventToIgnore);
        }
    }

    // True when the event reserves the given room, either as its main room
    // or as one of the additional rooms of a multi-room arrangement.
    private boolean usesRoom(Event event, Room room) {
        for (Room eventRoom : event.getRooms()) {
            if (eventRoom == room || eventRoom.getRoomName().equals(room.getRoomName())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Validates one room for a requested slot and throws the custom
     * {@link RoomConflictException} with a readable message when the
     * room is booked.
     *
     * <p>Instead of only returning a boolean this version is used by
     * callers that cannot continue with a conflicted room; the
     * exception is unchecked, the {@code throws} clause documents the
     * intent.
     *
     * @param room the room to validate
     * @param date the requested date
     * @param start the requested start time
     * @param end the requested end time
     * @param eventToIgnore the event being updated (its own booking is
     *                      not a conflict), or {@code null} for a new event
     * @throws RoomConflictException when the room is booked at an overlapping time
     */
    public void validateAvailable(Room room, LocalDate date, LocalTime start, LocalTime end,
                                  Event eventToIgnore) throws RoomConflictException {
        if (!isAvailable(room, date, start, end, eventToIgnore)) {
            throw new RoomConflictException(room.getRoomName()
                    + " is already booked on " + date + " between " + start
                    + " and " + end + " by another event. Choose a different room or time.");
        }
    }
}

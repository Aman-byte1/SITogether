package com.sitogether.service;

import com.sitogether.enums.EventStatus;
import com.sitogether.model.Event;
import com.sitogether.model.Room;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;

// RoomManager knows all rooms and checks which room can be recommended
// for an event without creating a time conflict.
public class RoomManager {
    private ArrayList<Room> rooms;
    private ArrayList<Event> events;

    public RoomManager(ArrayList<Room> rooms, ArrayList<Event> events) {
        this.rooms = rooms;
        this.events = events;
    }

    public ArrayList<Room> getRooms() { return rooms; }

    // Returns all free rooms that are big enough, sorted from the smallest
    // to the largest room, so the first suggestion is the best one.
    // eventToIgnore is used when updating an event: the event's own booking
    // must not be treated as a conflict.
    public ArrayList<Room> recommendRooms(LocalDate date, LocalTime start, LocalTime end,
                                          int expectedParticipants, Event eventToIgnore) {
        ArrayList<Room> suitableRooms = new ArrayList<>();
        for (Room room : rooms) {
            if (room.getCapacity() >= expectedParticipants
                    && isAvailable(room, date, start, end, eventToIgnore)) {
                // Insert the room at the right position so the list stays
                // sorted by capacity (simple insertion, smallest first).
                int position = 0;
                while (position < suitableRooms.size()
                        && suitableRooms.get(position).getCapacity() <= room.getCapacity()) {
                    position++;
                }
                suitableRooms.add(position, room);
            }
        }
        return suitableRooms;
    }

    // A room is available when no other event uses it at an overlapping
    // time on the same date. Two events overlap when one starts before
    // the other one ends. Only upcoming events block a room: completed
    // and cancelled events free their room slot for new bookings.
    public boolean isAvailable(Room room, LocalDate date, LocalTime start, LocalTime end,
                               Event eventToIgnore) {
        for (Event event : events) {
            if (event == eventToIgnore) continue;           // ignore the event being updated
            if (event.getStatus() != EventStatus.UPCOMING) continue; // finished or cancelled
            if (event.getRoom() != room) continue;          // different room, no problem
            if (!event.getDate().equals(date)) continue;    // different date, no problem

            boolean overlaps = start.isBefore(event.getEndTime())
                    && event.getStartTime().isBefore(end);
            if (overlaps) return false;
        }
        return true;
    }
}

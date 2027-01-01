package com.sitogether.model;

import com.sitogether.enums.RoomType;

/**
 * One physical campus room that events can be booked into.
 *
 * <p>Rooms are the fixed campus inventory (two lecture halls and the
 * classrooms 001-008, 100-108 and 200-208) and are loaded once; they
 * are never created through the GUI. Each {@link Event} holds a
 * reference to the <em>shared</em> {@code Room} object of its room
 * name, so the conflict checks of the {@link
 * com.sitogether.service.RoomManager} compare the same objects that
 * the rest of the application sees. A multi-room event additionally
 * reserves the rooms returned by {@link Event#getRooms()}.
 */
public class Room {
    private String roomName;
    private int capacity;
    private RoomType roomType;

    /**
     * Creates a room with its name, capacity and type.
     *
     * @param roomName the unique name of the room, for example {@code "Lecture Hall 1"}
     * @param capacity the number of seats in the room
     * @param roomType the type describing how the room is normally used
     */
    public Room(String roomName, int capacity, RoomType roomType) {
        this.roomName = roomName;
        this.capacity = capacity;
        this.roomType = roomType;
    }

    /**
     * Returns the unique name of this room.
     *
     * @return the room name
     */
    public String getRoomName() { return roomName; }

    /**
     * Returns the number of seats in this room.
     *
     * @return the room capacity
     */
    public int getCapacity() { return capacity; }

    /**
     * Returns the type describing how this room is normally used.
     *
     * @return the room type
     */
    public RoomType getRoomType() { return roomType; }

    /**
     * Returns a readable one-line description used by the room ComboBoxes.
     *
     * @return the name, type and capacity in one line
     */
    @Override
    public String toString() {
        return roomName + " | " + roomType + " | Capacity: " + capacity;
    }
}

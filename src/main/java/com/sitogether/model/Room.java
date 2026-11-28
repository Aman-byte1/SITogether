package com.sitogether.model;

import com.sitogether.enums.RoomType;

public class Room {
    private String roomName;
    private int capacity;
    private RoomType roomType;

    public Room(String roomName, int capacity, RoomType roomType) {
        this.roomName = roomName;
        this.capacity = capacity;
        this.roomType = roomType;
    }

    public String getRoomName() { return roomName; }
    public int getCapacity() { return capacity; }
    public RoomType getRoomType() { return roomType; }

    @Override
    public String toString() {
        return roomName + " | " + roomType + " | Capacity: " + capacity;
    }
}

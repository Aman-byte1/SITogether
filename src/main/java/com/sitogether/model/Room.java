package com.sitogether.model;

import com.sitogether.enums.RoomType;

public class Room {
    private String roomId;
    private RoomType type;
    private int capacity;

    public Room(String roomId, RoomType type, int capacity) {
        this.roomId = roomId;
        this.type = type;
        this.capacity = capacity;
    }

    public String getRoomId() {
        return roomId;
    }

    public RoomType getType() {
        return type;
    }

    public int getCapacity() {
        return capacity;
    }
}
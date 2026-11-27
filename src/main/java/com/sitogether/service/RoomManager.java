package com.sitogether.service;

import com.sitogether.model.Room;
import com.sitogether.enums.RoomType;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class RoomManager {
    private List<Room> rooms;

    public RoomManager() {
        this.rooms = new ArrayList<>();
    }

    public void addRoom(Room room) {
        rooms.add(room);
    }

    public Optional<Room> getRoomById(String roomId) {
        return rooms.stream()
                .filter(room -> room.getRoomId().equals(roomId))
                .findFirst();
    }

    public List<Room> getRoomsByType(RoomType type) {
        List<Room> matchingRooms = new ArrayList<>();
        for (Room room : rooms) {
            if (room.getType() == type) {
                matchingRooms.add(room);
            }
        }
        return matchingRooms;
    }

    public int getTotalCapacity(RoomType type) {
        return getRoomsByType(type).stream()
                .mapToInt(Room::getCapacity)
                .sum();
    }

    public boolean hasAvailableRoom(int requiredCapacity, RoomType type) {
        return getRoomsByType(type).stream()
                .anyMatch(room -> room.getCapacity() >= requiredCapacity);
    }

    public int getTotalRoomCount() {
        return rooms.size();
    }

    public int getAvailableRoomCount(int requiredCapacity) {
        int count = 0;
        for (Room room : rooms) {
            if (room.getCapacity() >= requiredCapacity) {
                count++;
            }
        }
        return count;
    }
}
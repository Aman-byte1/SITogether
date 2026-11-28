package com.sitogether.model;

import com.sitogether.enums.RoomType;

public class RoomSummaryTest {
    public static void main(String[] args) {
        Room room = new Room("Lab 1", 30, RoomType.LABORATORY);
        String expected = "Lab 1 | LABORATORY | Capacity: 30";

        if (!expected.equals(room.toString())) {
            throw new AssertionError("Room summary did not match expected text");
        }
    }
}

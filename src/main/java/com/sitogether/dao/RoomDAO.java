package com.sitogether.dao;

import com.sitogether.enums.RoomType;
import com.sitogether.model.Room;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;

// RoomDAO loads and saves rooms. Rooms are only inserted once (they are the
// fixed campus rooms); after that the table is only read.
public class RoomDAO {
    private final DatabaseConnection database;

    public RoomDAO(DatabaseConnection db) {
        this.database = db;
    }

    public ArrayList<Room> loadAll() {
        return database.withReadLock("Could not load the rooms from the database", this::loadAll);
    }

    public ArrayList<Room> loadAll(Connection connection) throws SQLException {
        ArrayList<Room> rooms = new ArrayList<>();
        // rowid keeps the rooms in the order they were first saved.
        String sql = "SELECT room_name, capacity, room_type FROM rooms ORDER BY rowid";
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                rooms.add(new Room(
                        result.getString("room_name"),
                        result.getInt("capacity"),
                        RoomType.valueOf(result.getString("room_type"))));
            }
        }
        return rooms;
    }

    public void insert(Room room) {
        database.runInWriteTransaction(
                "Could not save the room " + room.getRoomName() + " in the database",
                connection -> insert(connection, room));
    }

    public void insert(Connection connection, Room room) throws SQLException {
        String sql = "INSERT OR REPLACE INTO rooms (room_name, capacity, room_type) VALUES (?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, room.getRoomName());
            statement.setInt(2, room.getCapacity());
            statement.setString(3, room.getRoomType().name());
            statement.executeUpdate();
        }
    }
}

package com.sitogether.dao;

import com.sitogether.enums.RoomType;
import com.sitogether.model.Room;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;

/**
 * Loads and saves rooms in the {@code rooms} table.
 *
 * <p>Rooms are only inserted once (they are the fixed campus rooms);
 * after that the table is only read. Any {@link java.sql.SQLException}
 * is wrapped into a {@link com.sitogether.exception.DatabaseException}
 * with a readable message by the {@link DatabaseConnection} transaction
 * helpers.
 */
public class RoomDAO {
    private final DatabaseConnection database;

    /**
     * Creates a room DAO for the given database connection holder.
     *
     * @param db the shared SQLite connection of the application
     */
    public RoomDAO(DatabaseConnection db) {
        this.database = db;
    }

    /**
     * Loads all campus rooms from the {@code rooms} table using the
     * shared connection, in the order they were first saved.
     *
     * @return all campus rooms
     * @throws com.sitogether.exception.DatabaseException when the read fails
     */
    public ArrayList<Room> loadAll() {
        return database.withReadLock("Could not load the rooms from the database", this::loadAll);
    }

    /**
     * Loads all campus rooms using the given connection, so the read
     * runs inside the caller's transaction and sees a consistent snapshot.
     *
     * @param connection the connection of the caller's transaction
     * @return all campus rooms
     * @throws SQLException when the read fails
     */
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

    /**
     * Inserts a room in its own write transaction. Used when the
     * application is set up; the fixed campus rooms are not edited
     * afterwards.
     *
     * @param room the room to save
     * @throws com.sitogether.exception.DatabaseException when the write fails
     */
    public void insert(Room room) {
        database.runInWriteTransaction(
                "Could not save the room " + room.getRoomName() + " in the database",
                connection -> insert(connection, room));
    }

    /**
     * Inserts a room using the given connection, so the write runs
     * inside the caller's transaction. An existing room with the same
     * name is replaced.
     *
     * @param connection the connection of the caller's transaction
     * @param room the room to save
     * @throws SQLException when the write fails
     */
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

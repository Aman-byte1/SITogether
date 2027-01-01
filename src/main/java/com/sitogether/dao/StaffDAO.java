package com.sitogether.dao;

import com.sitogether.enums.StaffRole;
import com.sitogether.model.Staff;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;

/**
 * Loads and saves staff members in the {@code staff} table.
 *
 * <p>Like all DAOs it only moves data; the eligibility rules stay in
 * the service classes. Any {@link java.sql.SQLException} is wrapped
 * into a {@link com.sitogether.exception.DatabaseException} with a
 * readable message by the {@link DatabaseConnection} transaction
 * helpers.
 */
public class StaffDAO {
    private final DatabaseConnection database;

    /**
     * Creates a staff DAO for the given database connection holder.
     *
     * @param db the shared SQLite connection of the application
     */
    public StaffDAO(DatabaseConnection db) {
        this.database = db;
    }

    /**
     * Loads all staff members from the {@code staff} table using the
     * shared connection, sorted by staff ID.
     *
     * @return all staff members currently stored in the database
     * @throws com.sitogether.exception.DatabaseException when the read fails
     */
    public ArrayList<Staff> loadAll() {
        return database.withReadLock("Could not load the staff members from the database", this::loadAll);
    }

    /**
     * Loads all staff members using the given connection, so the read
     * runs inside the caller's transaction and sees a consistent snapshot.
     *
     * @param connection the connection of the caller's transaction
     * @return all staff members currently stored in the database
     * @throws SQLException when the read fails
     */
    public ArrayList<Staff> loadAll(Connection connection) throws SQLException {
        ArrayList<Staff> staffMembers = new ArrayList<>();
        String sql = "SELECT staff_id, full_name, role FROM staff ORDER BY staff_id";
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                staffMembers.add(new Staff(
                        result.getString("staff_id"),
                        result.getString("full_name"),
                        StaffRole.valueOf(result.getString("role"))));
            }
        }
        return staffMembers;
    }

    /**
     * Inserts a staff member in its own write transaction.
     *
     * @param staff the staff member to save
     * @throws com.sitogether.exception.DatabaseException when the write fails
     */
    public void insert(Staff staff) {
        database.runInWriteTransaction(
                "Could not save the staff member " + staff.getParticipantId() + " in the database",
                connection -> insert(connection, staff));
    }

    /**
     * Inserts a staff member using the given connection, so the write
     * runs inside the caller's transaction. An existing staff member
     * with the same ID is replaced.
     *
     * @param connection the connection of the caller's transaction
     * @param staff the staff member to save
     * @throws SQLException when the write fails
     */
    public void insert(Connection connection, Staff staff) throws SQLException {
        String sql = "INSERT OR REPLACE INTO staff (staff_id, full_name, role) VALUES (?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, staff.getParticipantId());
            statement.setString(2, staff.getFullName());
            statement.setString(3, staff.getRole().name());
            statement.executeUpdate();
        }
    }
}

package com.sitogether.dao;

import com.sitogether.enums.StaffRole;
import com.sitogether.model.Staff;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;

// StaffDAO loads and saves staff members in the staff table.
public class StaffDAO {
    private final DatabaseConnection database;

    public StaffDAO(DatabaseConnection db) {
        this.database = db;
    }

    public ArrayList<Staff> loadAll() {
        return database.withReadLock("Could not load the staff members from the database", this::loadAll);
    }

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

    public void insert(Staff staff) {
        database.runInWriteTransaction(
                "Could not save the staff member " + staff.getParticipantId() + " in the database",
                connection -> insert(connection, staff));
    }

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

package com.sitogether.dao;

import com.sitogether.enums.StaffRole;
import com.sitogether.exception.DatabaseException;
import com.sitogether.model.Staff;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;

// StaffDAO loads and saves staff members in the staff table.
public class StaffDAO {
    private final Connection connection;

    public StaffDAO(DatabaseConnection db) {
        this.connection = db.getConnection();
    }

    public ArrayList<Staff> loadAll() {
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
        } catch (SQLException e) {
            throw new DatabaseException("Could not load the staff members from the database: " + e.getMessage(), e);
        }
        return staffMembers;
    }

    public void insert(Staff staff) {
        String sql = "INSERT OR REPLACE INTO staff (staff_id, full_name, role) VALUES (?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, staff.getParticipantId());
            statement.setString(2, staff.getFullName());
            statement.setString(3, staff.getRole().name());
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new DatabaseException("Could not save the staff member " + staff.getParticipantId()
                    + " in the database: " + e.getMessage(), e);
        }
    }
}

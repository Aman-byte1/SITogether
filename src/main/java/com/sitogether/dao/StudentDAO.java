package com.sitogether.dao;

import com.sitogether.exception.DatabaseException;
import com.sitogether.model.Student;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;

// StudentDAO loads and saves students in the students table.
// It only moves data between the database and Student objects;
// all rules (eligibility, enrollment...) stay in the service classes.
public class StudentDAO {
    private final Connection connection;

    public StudentDAO(DatabaseConnection db) {
        this.connection = db.getConnection();
    }

    public ArrayList<Student> loadAll() {
        ArrayList<Student> students = new ArrayList<>();
        String sql = "SELECT student_id, full_name, department, year FROM students ORDER BY student_id";
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                students.add(new Student(
                        result.getString("student_id"),
                        result.getString("full_name"),
                        result.getString("department"),
                        result.getInt("year")));
            }
        } catch (SQLException e) {
            throw new DatabaseException("Could not load the students from the database: " + e.getMessage(), e);
        }
        return students;
    }

    public void insert(Student student) {
        String sql = "INSERT OR REPLACE INTO students (student_id, full_name, department, year) "
                + "VALUES (?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, student.getParticipantId());
            statement.setString(2, student.getFullName());
            statement.setString(3, student.getDepartment());
            statement.setInt(4, student.getYear());
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new DatabaseException("Could not save the student " + student.getParticipantId()
                    + " in the database: " + e.getMessage(), e);
        }
    }
}

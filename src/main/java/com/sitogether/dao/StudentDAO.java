package com.sitogether.dao;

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
    private final DatabaseConnection database;

    public StudentDAO(DatabaseConnection db) {
        this.database = db;
    }

    public ArrayList<Student> loadAll() {
        return database.withReadLock("Could not load the students from the database", this::loadAll);
    }

    public ArrayList<Student> loadAll(Connection connection) throws SQLException {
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
        }
        return students;
    }

    public void insert(Student student) {
        database.runInWriteTransaction(
                "Could not save the student " + student.getParticipantId() + " in the database",
                connection -> insert(connection, student));
    }

    public void insert(Connection connection, Student student) throws SQLException {
        String sql = "INSERT OR REPLACE INTO students (student_id, full_name, department, year) "
                + "VALUES (?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, student.getParticipantId());
            statement.setString(2, student.getFullName());
            statement.setString(3, student.getDepartment());
            statement.setInt(4, student.getYear());
            statement.executeUpdate();
        }
    }
}

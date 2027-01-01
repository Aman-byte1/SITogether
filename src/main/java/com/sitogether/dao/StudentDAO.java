package com.sitogether.dao;

import com.sitogether.model.Student;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;

/**
 * Loads and saves students in the {@code students} table.
 *
 * <p>It only moves data between the database and {@link Student}
 * objects; all rules (eligibility, enrollment...) stay in the service
 * classes. Any {@link java.sql.SQLException} is wrapped into a {@link
 * com.sitogether.exception.DatabaseException} with a readable message
 * by the {@link DatabaseConnection} transaction helpers.
 */
public class StudentDAO {
    private final DatabaseConnection database;

    /**
     * Creates a student DAO for the given database connection holder.
     *
     * @param db the shared SQLite connection of the application
     */
    public StudentDAO(DatabaseConnection db) {
        this.database = db;
    }

    /**
     * Loads all students from the {@code students} table using the
     * shared connection, sorted by student ID.
     *
     * @return all students currently stored in the database
     * @throws com.sitogether.exception.DatabaseException when the read fails
     */
    public ArrayList<Student> loadAll() {
        return database.withReadLock("Could not load the students from the database", this::loadAll);
    }

    /**
     * Loads all students using the given connection, so the read runs
     * inside the caller's transaction and sees a consistent snapshot.
     *
     * @param connection the connection of the caller's transaction
     * @return all students currently stored in the database
     * @throws SQLException when the read fails
     */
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

    /**
     * Inserts a student in its own write transaction.
     *
     * @param student the student to save
     * @throws com.sitogether.exception.DatabaseException when the write fails
     */
    public void insert(Student student) {
        database.runInWriteTransaction(
                "Could not save the student " + student.getParticipantId() + " in the database",
                connection -> insert(connection, student));
    }

    /**
     * Inserts a student using the given connection, so the write runs
     * inside the caller's transaction. An existing student with the
     * same ID is replaced.
     *
     * @param connection the connection of the caller's transaction
     * @param student the student to save
     * @throws SQLException when the write fails
     */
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

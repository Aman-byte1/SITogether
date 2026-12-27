package com.sitogether.dao;

import com.sitogether.enums.AttendanceStatus;
import com.sitogether.enums.RegistrationStatus;
import com.sitogether.model.Event;
import com.sitogether.model.Participant;
import com.sitogether.model.Registration;
import com.sitogether.model.Staff;
import com.sitogether.model.Student;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

// RegistrationDAO loads and saves the registrations of an event.
//
// Registrations are saved as rows with an auto-incrementing reg_id. The
// rows are always written in the order they appear in the event's
// registration list, and loaded again with ORDER BY reg_id. This is how
// the FIFO waitlist order stays correct after closing and restarting
// the application and across multiple running instances.
public class RegistrationDAO {
    private final DatabaseConnection database;

    public RegistrationDAO(DatabaseConnection db) {
        this.database = db;
    }

    // Loads all registrations and attaches them to their events.
    // students and staffMembers are needed to connect each registration
    // with its participant object.
    public void loadAll(List<Event> events, List<Student> students,
                        List<Staff> staffMembers) {
        database.withReadLock("Could not load the registrations from the database", connection -> {
            loadAll(connection, events, students, staffMembers);
            return null;
        });
    }

    public void loadAll(Connection connection, List<Event> events, List<Student> students,
                        List<Staff> staffMembers) throws SQLException {
        for (Event event : events) {
            event.getRegistrations().clear();
        }
        String sql = "SELECT reg_id, event_id, participant_id, status, attendance "
                + "FROM registrations ORDER BY reg_id";
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                Event event = findEvent(events, result.getString("event_id"));
                Participant participant = findParticipant(students, staffMembers,
                        result.getString("participant_id"));
                if (event == null || participant == null) continue; // incomplete row: skip it

                Registration registration = new Registration(participant,
                        RegistrationStatus.valueOf(result.getString("status")));
                registration.setAttendanceStatus(
                        AttendanceStatus.valueOf(result.getString("attendance")));
                event.getRegistrations().add(registration);
            }
        }
    }

    // Replaces all stored registrations of one event with the given list,
    // preserving exact FIFO order. Runs inside one BEGIN IMMEDIATE transaction.
    public void saveAllForEvent(Event event) {
        database.runInWriteTransaction(
                "Could not save the registrations of event " + event.getEventId(),
                connection -> saveAllForEvent(connection, event));
    }

    public void saveAllForEvent(Connection connection, Event event) throws SQLException {
        try (PreparedStatement delete = connection.prepareStatement(
                "DELETE FROM registrations WHERE event_id = ?")) {
            delete.setString(1, event.getEventId());
            delete.executeUpdate();
        }

        String insert = "INSERT INTO registrations (event_id, participant_id, status, attendance) "
                + "VALUES (?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(insert)) {
            for (Registration registration : event.getRegistrations()) {
                statement.setString(1, event.getEventId());
                statement.setString(2, registration.getParticipant().getParticipantId());
                statement.setString(3, registration.getStatus().name());
                statement.setString(4, registration.getAttendanceStatus().name());
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    // Updates attendance for a single confirmed registration without rewriting
    // unrelated rows or disturbing reg_id FIFO ordering.
    // Returns the number of rows updated (0 if the participant is no longer confirmed).
    public int updateAttendance(Connection connection, String eventId, String participantId,
                                AttendanceStatus status) throws SQLException {
        String sql = "UPDATE registrations SET attendance = ? "
                + "WHERE event_id = ? AND UPPER(participant_id) = UPPER(?) AND status = 'CONFIRMED'";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, status.name());
            statement.setString(2, eventId);
            statement.setString(3, participantId);
            return statement.executeUpdate();
        }
    }

    // ---------- helpers ----------

    private Event findEvent(List<Event> events, String eventId) {
        for (Event event : events) {
            if (event.getEventId().equals(eventId)) return event;
        }
        return null;
    }

    // A participant can be a student or a staff member; the ID prefixes
    // (SIT-ST-... / SIT-SF-...) never overlap.
    private Participant findParticipant(List<Student> students,
                                        List<Staff> staffMembers, String participantId) {
        for (Student student : students) {
            if (student.getParticipantId().equals(participantId)) return student;
        }
        for (Staff staff : staffMembers) {
            if (staff.getParticipantId().equals(participantId)) return staff;
        }
        return null;
    }
}

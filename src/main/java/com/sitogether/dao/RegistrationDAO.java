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

/**
 * Loads and saves the registrations of an event.
 *
 * <p>Registrations are saved as rows with an auto-incrementing
 * {@code reg_id}. The rows are always written in the order they appear
 * in the event's registration list, and loaded again with {@code ORDER
 * BY reg_id}. This is how the FIFO waitlist order stays correct after
 * closing and restarting the application and across multiple running
 * instances.
 */
public class RegistrationDAO {
    private final DatabaseConnection database;

    /**
     * Creates a registration DAO for the given database connection holder.
     *
     * @param db the shared SQLite connection of the application
     */
    public RegistrationDAO(DatabaseConnection db) {
        this.database = db;
    }

    /**
     * Loads all registrations and attaches them to their events using
     * the shared connection.
     *
     * <p>The students and staff members are needed to connect each
     * registration with its participant object; incomplete rows (event
     * or participant no longer exists) are skipped.
     *
     * @param events the events the registrations are attached to
     * @param students the students for the participant lookups
     * @param staffMembers the staff members for the participant lookups
     * @throws com.sitogether.exception.DatabaseException when the read fails
     */
    public void loadAll(List<Event> events, List<Student> students,
                        List<Staff> staffMembers) {
        database.withReadLock("Could not load the registrations from the database", connection -> {
            loadAll(connection, events, students, staffMembers);
            return null;
        });
    }

    /**
     * Loads all registrations using the given connection, so the read
     * runs inside the caller's transaction and sees a consistent
     * snapshot. Every event's registration list is cleared and refilled
     * from the database in {@code reg_id} order.
     *
     * @param connection the connection of the caller's transaction
     * @param events the events the registrations are attached to
     * @param students the students for the participant lookups
     * @param staffMembers the staff members for the participant lookups
     * @throws SQLException when the read fails
     */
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

    /**
     * Replaces all stored registrations of one event with the given
     * list, preserving exact FIFO order, in its own write transaction.
     *
     * @param event the event whose registrations are saved
     * @throws com.sitogether.exception.DatabaseException when the write fails
     */
    public void saveAllForEvent(Event event) {
        database.runInWriteTransaction(
                "Could not save the registrations of event " + event.getEventId(),
                connection -> saveAllForEvent(connection, event));
    }

    /**
     * Replaces all stored registrations of one event using the given
     * connection: the old rows are deleted and the current
     * registration list is inserted in order (one batch), so the write
     * runs atomically inside the caller's transaction.
     *
     * @param connection the connection of the caller's transaction
     * @param event the event whose registrations are saved
     * @throws SQLException when the write fails
     */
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

    /**
     * Updates the attendance record of one confirmed registration
     * without rewriting unrelated rows or disturbing the {@code reg_id}
     * FIFO ordering.
     *
     * @param connection the connection of the caller's transaction
     * @param eventId the ID of the event the participant is registered for
     * @param participantId the SIT ID of the participant (case-insensitive)
     * @param status the new attendance status
     * @return the number of rows updated ({@code 0} if the participant
     *         is no longer confirmed in this event)
     * @throws SQLException when the write fails
     */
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

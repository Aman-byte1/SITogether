package com.sitogether.dao;

import com.sitogether.exception.DatabaseException;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

// DatabaseConnection opens the single SQLite file used by SITogether and
// creates all tables the first time the application runs.
//
// The whole application shares ONE connection (SITogether is a single-user
// desktop program, so one connection is simple and safe). Every DAO asks
// this class for the connection instead of opening its own.
public class DatabaseConnection {
    // The database file is created in the folder the application is started
    // from. For tests another file can be chosen with the system property
    // sitogether.db. The property is read when the FIRST connection is
    // opened (not when the class is loaded), so a test can point each test
    // class to its own temporary database file.
    private static DatabaseConnection instance;
    private final Connection connection;

    private DatabaseConnection() {
        this(System.getProperty("sitogether.db", "sitogether.db"));
    }

    // Opens (or creates) the database file at the given path and creates
    // the tables. Used by getInstance(); tests use it for temporary files.
    DatabaseConnection(String dbFile) {
        try {
            // Make sure the folder for the database file exists (only relevant
            // when a custom path with folders is given).
            File file = new File(dbFile);
            if (file.getParentFile() != null) {
                file.getParentFile().mkdirs();
            }

            connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile);
            createTables();
        } catch (SQLException e) {
            throw new DatabaseException(
                    "Could not open the SITogether database (" + dbFile + "): " + e.getMessage(), e);
        }
    }

    // All parts of the application use this one shared connection.
    public static synchronized DatabaseConnection getInstance() {
        if (instance == null) {
            instance = new DatabaseConnection();
        }
        return instance;
    }

    public Connection getConnection() {
        return connection;
    }

    // Called when the application closes so the database file is
    // released cleanly. The instance is reset, so a later call of
    // getInstance() (for example in tests or a restart inside the same
    // JVM) opens a fresh connection.
    public void close() {
        try {
            if (connection != null && !connection.isClosed()) {
                connection.close();
            }
            instance = null;
        } catch (SQLException e) {
            System.err.println("Warning: the database connection could not be closed cleanly: "
                    + e.getMessage());
        }
    }

    // Creates the five tables if they do not exist yet. IF NOT EXISTS makes
    // this safe to call on every start. Enum values (status, scope, roles...)
    // are stored as their TEXT names, dates and times as ISO text
    // (2026-12-02 and 14:00), which keeps the design easy to read.
    private void createTables() throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(
                    "CREATE TABLE IF NOT EXISTS students (" +
                    "  student_id  TEXT PRIMARY KEY," +
                    "  full_name   TEXT NOT NULL," +
                    "  department  TEXT NOT NULL," +
                    "  year        INTEGER NOT NULL)");

            statement.execute(
                    "CREATE TABLE IF NOT EXISTS staff (" +
                    "  staff_id    TEXT PRIMARY KEY," +
                    "  full_name   TEXT NOT NULL," +
                    "  role        TEXT NOT NULL)");

            statement.execute(
                    "CREATE TABLE IF NOT EXISTS rooms (" +
                    "  room_name   TEXT PRIMARY KEY," +
                    "  capacity    INTEGER NOT NULL," +
                    "  room_type   TEXT NOT NULL)");

            statement.execute(
                    "CREATE TABLE IF NOT EXISTS events (" +
                    "  event_id            TEXT PRIMARY KEY," +
                    "  event_type          TEXT NOT NULL," +   // Seminar / Workshop / Club Gathering
                    "  title               TEXT NOT NULL," +
                    "  description         TEXT NOT NULL," +
                    "  date                TEXT NOT NULL," +   // YYYY-MM-DD
                    "  start_time          TEXT NOT NULL," +   // HH:MM
                    "  end_time            TEXT NOT NULL," +
                    "  capacity            INTEGER NOT NULL," +
                    "  participation       TEXT NOT NULL," +   // MANDATORY / OPTIONAL
                    "  scope               TEXT NOT NULL," +   // EventScope name
                    "  target_department   TEXT," +
                    "  target_year         INTEGER," +
                    "  target_staff_roles  TEXT," +            // comma separated StaffRole names
                    "  room_name           TEXT NOT NULL," +
                    "  speaker_name        TEXT," +            // guest speaker, null when none
                    "  speaker_org         TEXT," +
                    "  speaker_topic       TEXT," +
                    "  speaker_contact     TEXT," +
                    "  status              TEXT NOT NULL)");   // UPCOMING / COMPLETED / CANCELLED

            statement.execute(
                    "CREATE TABLE IF NOT EXISTS registrations (" +
                    "  reg_id          INTEGER PRIMARY KEY AUTOINCREMENT," +
                    "  event_id        TEXT NOT NULL," +
                    "  participant_id  TEXT NOT NULL," +
                    "  status          TEXT NOT NULL," +   // CONFIRMED / WAITLISTED / CANCELLED
                    "  attendance      TEXT NOT NULL)");   // NOT_RECORDED / PRESENT / ABSENT
        }
    }
}

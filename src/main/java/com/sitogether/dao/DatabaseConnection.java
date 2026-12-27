package com.sitogether.dao;

import com.sitogether.exception.DatabaseException;
import org.sqlite.SQLiteConfig;
import org.sqlite.SQLiteErrorCode;

import java.io.File;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Objects;

// DatabaseConnection opens the single SQLite file used by SITogether and
// creates all tables the first time the application runs.
//
// Each running JVM instance shares one connection guarded by dbLock so
// background auto-refresh polling and foreground actions never interleave
// statements or transactions. Across multiple running instances on the
// same PC, SQLite WAL mode, busy_timeout, and BEGIN IMMEDIATE write
// transactions coordinate concurrent reads and writes safely.
public class DatabaseConnection {
    private static final int BUSY_TIMEOUT_MS = 5000;
    private static final int MAX_BUSY_RETRIES = 5;
    private static final long RETRY_BACKOFF_MS = 40;
    private static final String DEFAULT_DB_FILENAME = "sitogether.db";

    private static DatabaseConnection instance;
    private final Path databasePath;
    private final Connection connection;
    private final Object dbLock = new Object();

    @FunctionalInterface
    public interface SqlSupplier<T> {
        T get(Connection connection) throws SQLException;
    }

    @FunctionalInterface
    public interface SqlAction {
        void run(Connection connection) throws SQLException;
    }

    private DatabaseConnection() {
        this(resolveConfiguredDatabasePath());
    }

    // Opens (or creates) the database file at the given path and creates
    // the tables. Used by getInstance(); tests use it for temporary files.
    DatabaseConnection(String dbFile) {
        this(normalizePath(dbFile));
    }

    private DatabaseConnection(Path resolvedPath) {
        this.databasePath = resolvedPath.toAbsolutePath().normalize();
        try {
            Path parent = databasePath.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }

            SQLiteConfig config = new SQLiteConfig();
            config.setBusyTimeout(BUSY_TIMEOUT_MS);
            config.setJournalMode(SQLiteConfig.JournalMode.WAL);
            config.setSynchronous(SQLiteConfig.SynchronousMode.NORMAL);

            connection = DriverManager.getConnection(
                    "jdbc:sqlite:" + databasePath.toString(), config.toProperties());
            configureConnection();
            createTables();
        } catch (SQLException | java.io.IOException e) {
            throw new DatabaseException(
                    "Could not open the SITogether database (" + databasePath + "): " + e.getMessage(), e);
        }
    }

    // Opens an independent connection to the specified database file.
    // Useful for automated tests simulating multiple SITogether instances
    // against the same SQLite database file.
    public static DatabaseConnection openFile(Path dbFile) {
        return new DatabaseConnection(Objects.requireNonNull(dbFile, "dbFile must not be null"));
    }

    // Resolves the absolute path of the SQLite database file.
    // 1. If -Dsitogether.db is explicitly provided, normalize it to an absolute path.
    // 2. Otherwise anchor sitogether.db to the application/project directory so
    //    launching from different working directories never creates split DB files.
    public static Path resolveConfiguredDatabasePath() {
        String configured = System.getProperty("sitogether.db");
        if (configured != null && !configured.trim().isEmpty()) {
            return normalizePath(configured.trim());
        }
        return resolveDefaultDatabasePath();
    }

    public static Path resolveDefaultDatabasePath() {
        try {
            Path codeLocation = Paths.get(
                    DatabaseConnection.class.getProtectionDomain().getCodeSource().getLocation().toURI())
                    .toAbsolutePath().normalize();
            if (Files.isDirectory(codeLocation)) {
                // Maven build layout: <project>/target/classes
                if (codeLocation.getFileName() != null
                        && "classes".equals(codeLocation.getFileName().toString())
                        && codeLocation.getParent() != null
                        && "target".equals(codeLocation.getParent().getFileName().toString())
                        && codeLocation.getParent().getParent() != null) {
                    return codeLocation.getParent().getParent()
                            .resolve(DEFAULT_DB_FILENAME).toAbsolutePath().normalize();
                }
                return codeLocation.resolve(DEFAULT_DB_FILENAME).toAbsolutePath().normalize();
            } else {
                Path jarDir = codeLocation.getParent();
                if (jarDir != null) {
                    // Maven package layout: <project>/target/sitogether-*.jar
                    if (jarDir.getFileName() != null
                            && "target".equals(jarDir.getFileName().toString())
                            && jarDir.getParent() != null) {
                        return jarDir.getParent()
                                .resolve(DEFAULT_DB_FILENAME).toAbsolutePath().normalize();
                    }
                    return jarDir.resolve(DEFAULT_DB_FILENAME).toAbsolutePath().normalize();
                }
            }
        } catch (URISyntaxException | SecurityException | IllegalArgumentException ignored) {
            // Fall back to user.dir if the code source location is unavailable.
        }
        return normalizePath(DEFAULT_DB_FILENAME);
    }

    private static Path normalizePath(String dbFile) {
        return new File(dbFile).getAbsoluteFile().toPath().toAbsolutePath().normalize();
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

    public Path getDatabasePath() {
        return databasePath;
    }

    public Object getLock() {
        return dbLock;
    }

    // Runs a read-only operation while holding the per-connection lock.
    // Returns the supplier result; wraps SQLExceptions in DatabaseException.
    public <T> T withReadLock(String errorContext, SqlSupplier<T> work) {
        synchronized (dbLock) {
            try {
                return work.get(connection);
            } catch (SQLException e) {
                throw new DatabaseException(errorContext + ": " + e.getMessage(), e);
            }
        }
    }

    // Runs a multi-statement read inside a single consistent SQLite snapshot.
    public <T> T withReadTransaction(String errorContext, SqlSupplier<T> work) {
        synchronized (dbLock) {
            boolean started = false;
            try {
                executePragmaOrTx("BEGIN DEFERRED");
                started = true;
                T result = work.get(connection);
                executePragmaOrTx("COMMIT");
                started = false;
                return result;
            } catch (SQLException e) {
                if (started) {
                    rollbackQuietly();
                }
                throw new DatabaseException(errorContext + ": " + e.getMessage(), e);
            } catch (RuntimeException e) {
                if (started) {
                    rollbackQuietly();
                }
                throw e;
            }
        }
    }

    // Runs a write operation inside a SQLite BEGIN IMMEDIATE transaction.
    // BEGIN IMMEDIATE acquires the write lock up front so concurrent writers
    // from separate instances serialize cleanly via busy_timeout instead of
    // hitting a read-to-write upgrade deadlock.
    public <T> T withWriteTransaction(String errorContext, SqlSupplier<T> work) {
        int attempt = 0;
        while (true) {
            synchronized (dbLock) {
                boolean started = false;
                try {
                    executePragmaOrTx("BEGIN IMMEDIATE");
                    started = true;
                    T result = work.get(connection);
                    executePragmaOrTx("COMMIT");
                    started = false;
                    return result;
                } catch (SQLException e) {
                    if (started) {
                        rollbackQuietly();
                    }
                    if (isBusyOrLocked(e) && attempt < MAX_BUSY_RETRIES) {
                        attempt++;
                        // Retry after a short backoff outside the lock.
                    } else {
                        throw new DatabaseException(errorContext + ": " + e.getMessage(), e);
                    }
                } catch (RuntimeException e) {
                    if (started) {
                        rollbackQuietly();
                    }
                    throw e;
                }
            }
            sleepBeforeRetry(attempt);
        }
    }

    public void runInWriteTransaction(String errorContext, SqlAction work) {
        withWriteTransaction(errorContext, conn -> {
            work.run(conn);
            return null;
        });
    }

    // Reads SQLite's PRAGMA data_version counter. SQLite increments this
    // integer whenever another database connection commits a write.
    public long readDataVersion() {
        return withReadLock("Could not check database version", conn -> {
            try (Statement statement = conn.createStatement();
                 ResultSet rs = statement.executeQuery("PRAGMA data_version")) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        });
    }

    public boolean isClosed() {
        synchronized (dbLock) {
            try {
                return connection == null || connection.isClosed();
            } catch (SQLException e) {
                return true;
            }
        }
    }

    // Called when the application closes so the database file is
    // released cleanly. The singleton reference is reset only if this
    // object is the current singleton instance.
    public void close() {
        synchronized (dbLock) {
            try {
                if (connection != null && !connection.isClosed()) {
                    connection.close();
                }
            } catch (SQLException e) {
                System.err.println("Warning: the database connection could not be closed cleanly: "
                        + e.getMessage());
            }
        }
        synchronized (DatabaseConnection.class) {
            if (instance == this) {
                instance = null;
            }
        }
    }

    private void configureConnection() throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA busy_timeout = " + BUSY_TIMEOUT_MS);
            try {
                statement.execute("PRAGMA journal_mode = WAL");
                statement.execute("PRAGMA synchronous = NORMAL");
            } catch (SQLException e) {
                // WAL may be unavailable on some network/read-only filesystems;
                // busy_timeout and BEGIN IMMEDIATE still protect concurrent writes.
            }
        }
    }

    private void executePragmaOrTx(String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private void rollbackQuietly() {
        try (Statement statement = connection.createStatement()) {
            statement.execute("ROLLBACK");
        } catch (SQLException ignored) {
            // Original exception is more informative.
        }
    }

    private boolean isBusyOrLocked(SQLException e) {
        int code = e.getErrorCode();
        if (code == SQLiteErrorCode.SQLITE_BUSY.code
                || code == SQLiteErrorCode.SQLITE_LOCKED.code) {
            return true;
        }
        String msg = e.getMessage();
        return msg != null && (msg.contains("SQLITE_BUSY")
                || msg.contains("SQLITE_LOCKED")
                || msg.toLowerCase().contains("database is locked"));
    }

    private void sleepBeforeRetry(int attempt) {
        try {
            Thread.sleep(RETRY_BACKOFF_MS * attempt);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    // Creates the five tables if they do not exist yet. IF NOT EXISTS makes
    // this safe to call on every start. Enum values (status, scope, roles...)
    // are stored as their TEXT names, dates and times as ISO text
    // (2026-12-02 and 14:00), which keeps the design easy to read.
    private void createTables() throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE IF NOT EXISTS students (" +
                    "  student_id  TEXT PRIMARY KEY," +
                    "  full_name   TEXT NOT NULL," +
                    "  department  TEXT NOT NULL," +
                    "  year        INTEGER NOT NULL)");

            statement.execute("CREATE TABLE IF NOT EXISTS staff (" +
                    "  staff_id    TEXT PRIMARY KEY," +
                    "  full_name   TEXT NOT NULL," +
                    "  role        TEXT NOT NULL)");

            statement.execute("CREATE TABLE IF NOT EXISTS rooms (" +
                    "  room_name   TEXT PRIMARY KEY," +
                    "  capacity    INTEGER NOT NULL," +
                    "  room_type   TEXT NOT NULL)");

            statement.execute("CREATE TABLE IF NOT EXISTS events (" +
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

            statement.execute("CREATE TABLE IF NOT EXISTS registrations (" +
                    "  reg_id          INTEGER PRIMARY KEY AUTOINCREMENT," +
                    "  event_id        TEXT NOT NULL," +
                    "  participant_id  TEXT NOT NULL," +
                    "  status          TEXT NOT NULL," +   // CONFIRMED / WAITLISTED / CANCELLED
                    "  attendance      TEXT NOT NULL)");   // NOT_RECORDED / PRESENT / ABSENT

            // Prevent duplicate active (CONFIRMED/WAITLISTED) registrations for
            // the same participant and event even under race conditions, while
            // still allowing a participant to re-register after cancelling.
            statement.execute("CREATE UNIQUE INDEX IF NOT EXISTS idx_reg_active_unique " +
                    "ON registrations (event_id, participant_id) WHERE status != 'CANCELLED'");
        }
    }
}

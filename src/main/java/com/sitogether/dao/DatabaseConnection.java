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

/**
 * Opens the single SQLite file used by SITogether and creates all
 * tables the first time the application runs.
 *
 * <p>Each running JVM instance shares one connection guarded by
 * {@code dbLock} so background auto-refresh polling and foreground
 * actions never interleave statements or transactions. Across multiple
 * running instances on the same PC, SQLite WAL mode, {@code
 * busy_timeout}, and {@code BEGIN IMMEDIATE} write transactions
 * coordinate concurrent reads and writes safely.
 *
 * <p>The database file is located once at startup: either the path
 * given in the {@code sitogether.db} system property (used by the
 * tests for their temporary databases) or, by default, the
 * {@code sitogether.db} file anchored next to the compiled classes so
 * launching from different working directories never creates split
 * database files.
 */
public class DatabaseConnection {
    private static final int BUSY_TIMEOUT_MS = 5000;
    private static final int MAX_BUSY_RETRIES = 5;
    private static final long RETRY_BACKOFF_MS = 40;
    private static final String DEFAULT_DB_FILENAME = "sitogether.db";

    private static DatabaseConnection instance;
    private final Path databasePath;
    private final Connection connection;
    private final Object dbLock = new Object();

    /**
     * A function that runs against the shared connection and returns a
     * result, used as the body of the transaction helpers.
     *
     * @param <T> the result type of the operation
     */
    @FunctionalInterface
    public interface SqlSupplier<T> {
        /**
         * Runs the operation against the given connection.
         *
         * @param connection the shared connection inside the transaction
         * @return the result of the operation
         * @throws SQLException when the database operation fails
         */
        T get(Connection connection) throws SQLException;
    }

    /**
     * An operation without a result that runs against the shared
     * connection, used as the body of {@link
     * #runInWriteTransaction(String, SqlAction)}.
     */
    @FunctionalInterface
    public interface SqlAction {
        /**
         * Runs the operation against the given connection.
         *
         * @param connection the shared connection inside the transaction
         * @throws SQLException when the database operation fails
         */
        void run(Connection connection) throws SQLException;
    }

    private DatabaseConnection() {
        this(resolveConfiguredDatabasePath());
    }

    /**
     * Opens (or creates) the database file at the given path and
     * creates the tables. Used by {@link #getInstance()}; tests use it
     * for temporary files.
     *
     * @param dbFile the path of the SQLite database file
     */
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

    /**
     * Opens an independent connection to the specified database file.
     *
     * <p>Useful for automated tests simulating multiple SITogether
     * instances against the same SQLite database file.
     *
     * @param dbFile the path of the database file to open, must not be {@code null}
     * @return a new connection to the given file
     */
    public static DatabaseConnection openFile(Path dbFile) {
        return new DatabaseConnection(Objects.requireNonNull(dbFile, "dbFile must not be null"));
    }

    // Resolves the absolute path of the SQLite database file.
    // 1. If -Dsitogether.db is explicitly provided, normalize it to an absolute path.
    // 2. Otherwise anchor sitogether.db to the application/project directory so
    //    launching from different working directories never creates split DB files.
    /**
     * Resolves the absolute path of the SQLite database file.
     *
     * <p>If the {@code sitogether.db} system property is explicitly
     * provided it is normalized to an absolute path; otherwise the
     * default path next to the compiled classes or JAR is used (see
     * {@link #resolveDefaultDatabasePath()}).
     *
     * @return the absolute path of the database file
     */
    public static Path resolveConfiguredDatabasePath() {
        String configured = System.getProperty("sitogether.db");
        if (configured != null && !configured.trim().isEmpty()) {
            return normalizePath(configured.trim());
        }
        return resolveDefaultDatabasePath();
    }

    /**
     * Resolves the default database path from the location of the
     * compiled classes: the Maven layout {@code <project>/target/classes}
     * anchors the file to the project directory, a packaged JAR anchors
     * it next to the JAR, so launching from different working
     * directories never creates split database files.
     *
     * @return the absolute default path of {@code sitogether.db}
     */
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

    /**
     * Returns the one shared database connection of this JVM instance.
     *
     * <p>All parts of the application use this one connection; the
     * first call opens the database and creates the tables. Tests point
     * the connection to a temporary file with the {@code sitogether.db}
     * system property <em>before</em> the first call.
     *
     * @return the shared {@code DatabaseConnection}
     */
    public static synchronized DatabaseConnection getInstance() {
        if (instance == null) {
            instance = new DatabaseConnection();
        }
        return instance;
    }

    /**
     * Returns the single shared JDBC connection to the SQLite file.
     *
     * @return the shared connection
     */
    public Connection getConnection() {
        return connection;
    }

    /**
     * Returns the absolute path of the opened database file.
     *
     * @return the database path
     */
    public Path getDatabasePath() {
        return databasePath;
    }

    /**
     * Returns the lock object guarding the shared connection.
     *
     * <p>Exposed for the rare callers that must run several reads as
     * one atomic unit outside a transaction.
     *
     * @return the per-connection lock object
     */
    public Object getLock() {
        return dbLock;
    }

    /**
     * Runs a read-only operation while holding the per-connection lock.
     *
     * @param <T> the result type of the operation
     * @param errorContext a readable description of the operation used
     *                     in the exception message
     * @param work the operation to run; it receives the shared connection
     * @return the result of the operation
     * @throws com.sitogether.exception.DatabaseException wrapping the
     *         {@link java.sql.SQLException} when the read fails
     */
    public <T> T withReadLock(String errorContext, SqlSupplier<T> work) {
        synchronized (dbLock) {
            try {
                return work.get(connection);
            } catch (SQLException e) {
                throw new DatabaseException(errorContext + ": " + e.getMessage(), e);
            }
        }
    }

    /**
     * Runs a multi-statement read inside a single consistent SQLite
     * snapshot ({@code BEGIN DEFERRED} ... {@code COMMIT}), so no
     * concurrent writer can change the data between the statements.
     *
     * @param <T> the result type of the operation
     * @param errorContext a readable description of the operation used
     *                     in the exception message
     * @param work the operation to run; it receives the shared connection
     * @return the result of the operation
     * @throws com.sitogether.exception.DatabaseException wrapping the
     *         {@link java.sql.SQLException} when the read fails; the
     *         transaction is rolled back first
     */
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

    /**
     * Runs a write operation inside a SQLite {@code BEGIN IMMEDIATE}
     * transaction, with a short retry loop when the database is busy.
     *
     * <p>{@code BEGIN IMMEDIATE} acquires the write lock up front so
     * concurrent writers from separate instances serialize cleanly via
     * {@code busy_timeout} instead of hitting a read-to-write upgrade
     * deadlock. The transaction is rolled back before the exception
     * leaves, so a failed operation never leaves half-written data.
     *
     * @param <T> the result type of the operation
     * @param errorContext a readable description of the operation used
     *                     in the exception message
     * @param work the operation to run; it receives the shared connection
     * @return the result of the operation
     * @throws com.sitogether.exception.DatabaseException wrapping the
     *         {@link java.sql.SQLException} when the write keeps failing
     */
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

    /**
     * Runs a write operation without a result inside a {@code BEGIN
     * IMMEDIATE} transaction (convenience variant of
     * {@link #withWriteTransaction(String, SqlSupplier)}).
     *
     * @param errorContext a readable description of the operation used
     *                     in the exception message
     * @param work the operation to run; it receives the shared connection
     * @throws com.sitogether.exception.DatabaseException wrapping the
     *         {@link java.sql.SQLException} when the write fails
     */
    public void runInWriteTransaction(String errorContext, SqlAction work) {
        withWriteTransaction(errorContext, conn -> {
            work.run(conn);
            return null;
        });
    }

    /**
     * Reads SQLite's {@code PRAGMA data_version} counter.
     *
     * <p>SQLite increments this integer whenever <em>another</em>
     * database connection commits a write, so the auto-refresh
     * scheduler uses it to detect changes made by other running
     * instances without scanning any table.
     *
     * @return the current data version of the database
     */
    public long readDataVersion() {
        return withReadLock("Could not check database version", conn -> {
            try (Statement statement = conn.createStatement();
                 ResultSet rs = statement.executeQuery("PRAGMA data_version")) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        });
    }

    /**
     * Returns whether the shared connection is closed or unusable.
     *
     * @return {@code true} when the connection is no longer open
     */
    public boolean isClosed() {
        synchronized (dbLock) {
            try {
                return connection == null || connection.isClosed();
            } catch (SQLException e) {
                return true;
            }
        }
    }

    /**
     * Closes the shared connection when the application closes so the
     * database file is released cleanly.
     *
     * <p>The singleton reference is reset only if this object is the
     * current singleton instance, so tests that use
     * {@link #openFile(java.nio.file.Path)} connections do not disturb
     * the shared one.
     */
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

    /**
     * Creates the tables if they do not exist yet. {@code IF NOT EXISTS}
     * makes this safe to call on every start, so a database from an
     * older version is only extended, never reset. Enum values (status,
     * scope, roles, priority...) are stored as their TEXT names, dates
     * and times as ISO text ({@code 2026-12-02} and {@code 14:00}),
     * which keeps the design easy to read.
     *
     * @throws SQLException when the schema cannot be created
     */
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

            // ----- resource management (professor's comment 1) -----
            // One row per campus resource. UNIQUE(name) makes the resource
            // name a natural key (like room_name), and the CHECK constraints
            // make negative inventory quantities impossible at the lowest level.
            statement.execute("CREATE TABLE IF NOT EXISTS resources (" +
                    "  resource_id        INTEGER PRIMARY KEY AUTOINCREMENT," +
                    "  name               TEXT NOT NULL UNIQUE," +
                    "  category           TEXT NOT NULL," +   // EQUIPMENT / CONSUMABLE
                    "  description        TEXT," +
                    "  total_quantity     INTEGER NOT NULL," +
                    "  available_quantity INTEGER NOT NULL," +
                    "  CHECK (total_quantity >= 0 AND available_quantity >= 0))");

            // The REQUESTED resources of an event (one row per resource).
            // The requested quantity may be larger than what is available:
            // the shortage stays visible here.
            statement.execute("CREATE TABLE IF NOT EXISTS event_resources (" +
                    "  request_id  INTEGER PRIMARY KEY AUTOINCREMENT," +
                    "  event_id    TEXT NOT NULL," +
                    "  resource_id INTEGER NOT NULL," +
                    "  quantity    INTEGER NOT NULL," +
                    "  UNIQUE (event_id, resource_id)," +
                    "  CHECK (quantity > 0))");

            // The ACTUAL allocations: what could really be reserved for the
            // event. An event_resources row without a matching allocation row
            // (or with a smaller allocation) is a visible shortage.
            statement.execute("CREATE TABLE IF NOT EXISTS resource_allocations (" +
                    "  allocation_id INTEGER PRIMARY KEY AUTOINCREMENT," +
                    "  event_id      TEXT NOT NULL," +
                    "  resource_id   INTEGER NOT NULL," +
                    "  quantity      INTEGER NOT NULL," +
                    "  status        TEXT NOT NULL," +   // ALLOCATED / RELEASED / CONSUMED
                    "  UNIQUE (event_id, resource_id)," +
                    "  CHECK (quantity > 0))");

            // ----- priority scheduling (professor's comment 2) -----
            // Additional rooms of an event. The main room stays in the
            // events.room_name column (existing data keeps working);
            // event_rooms holds only the extra rooms of multi-room events.
            statement.execute("CREATE TABLE IF NOT EXISTS event_rooms (" +
                    "  event_id  TEXT NOT NULL," +
                    "  room_name TEXT NOT NULL," +
                    "  UNIQUE (event_id, room_name))");

            // Lookup indexes for the new tables.
            statement.execute("CREATE INDEX IF NOT EXISTS idx_event_resources_event " +
                    "ON event_resources (event_id)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_allocations_event " +
                    "ON resource_allocations (event_id)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_event_rooms_event " +
                    "ON event_rooms (event_id)");
        }
        addPriorityColumnIfMissing();
    }

    /**
     * Migration for databases created before the priority feature
     * existed: adds the {@code events.priority} column with the default
     * {@code NORMAL} without touching any existing row, so no data is
     * lost or reset. {@code CREATE TABLE IF NOT EXISTS} only helps
     * fresh databases; this check makes the upgrade work for an
     * existing {@code sitogether.db} too.
     *
     * @throws SQLException when the schema check or the change fails
     */
    private void addPriorityColumnIfMissing() throws SQLException {
        boolean hasPriorityColumn = false;
        try (Statement statement = connection.createStatement();
             ResultSet columns = statement.executeQuery("PRAGMA table_info(events)")) {
            while (columns.next()) {
                if ("priority".equalsIgnoreCase(columns.getString("name"))) {
                    hasPriorityColumn = true;
                }
            }
        }
        if (!hasPriorityColumn) {
            try (Statement statement = connection.createStatement()) {
                // SQLite allows ADD COLUMN with NOT NULL only together with a
                // default value, so every existing event becomes NORMAL.
                statement.executeUpdate(
                        "ALTER TABLE events ADD COLUMN priority TEXT NOT NULL DEFAULT 'NORMAL'");
            }
        }
    }
}

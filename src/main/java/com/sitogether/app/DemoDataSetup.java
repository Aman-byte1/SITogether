package com.sitogether.app;

import com.sitogether.dao.DatabaseConnection;
import com.sitogether.dao.DemoDataSeeder;
import com.sitogether.dao.RoomDAO;
import com.sitogether.model.Room;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Command-line utility for rebuilding or idempotently seeding the
 * SITogether presentation database ({@code sitogether-demo.db}) using
 * ONLY the original existing campus rooms.
 *
 * <p>Usage:
 * <ul>
 *   <li>{@code DemoDataSetup} - seeds {@code sitogether-demo.db}
 *       (idempotent, preserves rooms)</li>
 *   <li>{@code DemoDataSetup --reset} - backs up the demo database,
 *       resets the non-room tables while preserving the original campus
 *       rooms, then seeds fresh</li>
 *   <li>{@code DemoDataSetup --target <path>} - seeds the specified
 *       SQLite file (idempotent)</li>
 *   <li>{@code DemoDataSetup --target <path> --reset} - backs up and
 *       resets, ONLY if the filename contains "demo"</li>
 * </ul>
 */
public final class DemoDataSetup {

    /** The file name of the presentation database. */
    public static final String DEMO_DB_FILENAME = "sitogether-demo.db";
    private static final DateTimeFormatter BACKUP_TS = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private DemoDataSetup() {
    }

    /**
     * Resolves the default path of the demo database: the directory of
     * the application database plus the demo file name.
     *
     * @return the absolute default path of {@code sitogether-demo.db}
     */
    public static Path resolveDefaultDemoDatabasePath() {
        Path defaultDb = DatabaseConnection.resolveDefaultDatabasePath();
        Path parent = defaultDb.getParent();
        return (parent != null ? parent.resolve(DEMO_DB_FILENAME) : Paths.get(DEMO_DB_FILENAME))
                .toAbsolutePath().normalize();
    }

    /**
     * Runs the setup utility with the given arguments, seeds the demo
     * database and prints a summary of what was added.
     *
     * @param args optional {@code --reset} and {@code --target <path>}
     *             arguments
     * @throws IOException when the backup or the room copy fails
     * @throws IllegalArgumentException for unknown arguments or when a
     *         reset is attempted on a file without "demo" in its name
     */
    public static void main(String[] args) throws IOException {
        boolean reset = false;
        Path targetPath = null;

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--reset" -> reset = true;
                case "--target" -> {
                    if (i + 1 >= args.length) {
                        throw new IllegalArgumentException("--target requires a file path argument.");
                    }
                    targetPath = Paths.get(args[++i]).toAbsolutePath().normalize();
                }
                default -> throw new IllegalArgumentException("Unknown argument: " + args[i]);
            }
        }

        if (targetPath == null) {
            targetPath = resolveDefaultDemoDatabasePath();
        }

        Path backupPath = null;
        if (reset) {
            assertDemoDatabaseFilename(targetPath);
            if (Files.exists(targetPath)) {
                backupPath = createBackup(targetPath);
            }
            resetKeepingExistingRooms(targetPath, DatabaseConnection.resolveDefaultDatabasePath());
        } else {
            ensureRoomsPresent(targetPath, DatabaseConnection.resolveDefaultDatabasePath());
        }

        AppContext context = new AppContext(DatabaseConnection.openFile(targetPath), false);
        try {
            DemoDataSeeder.SeedSummary summary = DemoDataSeeder.seed(context);
            System.out.println("SITogether Presentation Database Setup complete.");
            System.out.println("Database: " + context.getDatabasePath());
            if (backupPath != null) {
                System.out.println("Backup:   " + backupPath);
            }
            System.out.println("Rooms:    " + context.getRooms().size() + " existing room(s) preserved.");
            System.out.println(summary);
        } finally {
            context.closeDatabase();
        }
    }

    /**
     * Creates a timestamped backup copy of the given database file
     * before a reset.
     *
     * @param targetPath the database file to back up
     * @return the path of the created backup copy
     * @throws IOException when the file cannot be copied
     */
    public static Path createBackup(Path targetPath) throws IOException {
        Path normalized = targetPath.toAbsolutePath().normalize();
        Path backupPath = Paths.get(normalized + ".backup-" + LocalDateTime.now().format(BACKUP_TS));
        Files.copy(normalized, backupPath, StandardCopyOption.REPLACE_EXISTING);
        return backupPath;
    }

    /**
     * Resets the demo database while keeping the original campus rooms
     * intact.
     *
     * <p>Only the records in {@code registrations}, {@code events},
     * {@code students} and {@code staff} are deleted (in foreign-key
     * safe order). If the target demo database is missing, empty, or
     * contains obsolete invented {@code "Demo "} rooms from an earlier
     * run, its rooms are copied verbatim from the original rooms in the
     * source rooms database.
     *
     * @param targetPath the demo database to reset
     * @param sourceRoomsDb the database holding the original campus rooms
     * @throws IOException when the reset or the room copy fails
     * @throws IllegalArgumentException when the filename does not
     *         contain "demo"
     */
    public static void resetKeepingExistingRooms(Path targetPath, Path sourceRoomsDb) throws IOException {
        Path normalized = targetPath.toAbsolutePath().normalize();
        assertDemoDatabaseFilename(normalized);

        boolean needsCleanRoomCopy = !Files.exists(normalized) || containsLegacyDemoRooms(normalized);
        if (needsCleanRoomCopy) {
            List<Room> originalRooms = loadOriginalRooms(sourceRoomsDb);
            if (originalRooms.isEmpty()) {
                throw new IllegalStateException("No original existing rooms found in " + sourceRoomsDb);
            }
            deleteDatabaseFiles(normalized);
            DatabaseConnection freshDb = DatabaseConnection.openFile(normalized);
            try {
                RoomDAO roomDAO = new RoomDAO(freshDb);
                freshDb.runInWriteTransaction("Copy original campus rooms", connection -> {
                    for (Room room : originalRooms) {
                        roomDAO.insert(connection, room);
                    }
                });
            } finally {
                freshDb.close();
            }
            return;
        }

        // Preserve the existing rooms table completely untouched and clear only
        // dependent user/event records in FK-safe order.
        DatabaseConnection db = DatabaseConnection.openFile(normalized);
        try {
            db.runInWriteTransaction("Reset presentation records", connection -> {
                try (Statement statement = connection.createStatement()) {
                    statement.executeUpdate("DELETE FROM registrations");
                    statement.executeUpdate("DELETE FROM events");
                    statement.executeUpdate("DELETE FROM students");
                    statement.executeUpdate("DELETE FROM staff");
                }
            });
        } finally {
            db.close();
        }
    }

    // Ensures a brand-new demo DB receives the original existing rooms if empty.
    private static void ensureRoomsPresent(Path targetPath, Path sourceRoomsDb) {
        if (Files.exists(targetPath)) {
            DatabaseConnection existing = DatabaseConnection.openFile(targetPath);
            try {
                if (!new RoomDAO(existing).loadAll().isEmpty()) {
                    return;
                }
            } finally {
                existing.close();
            }
        }
        List<Room> originalRooms = loadOriginalRooms(sourceRoomsDb);
        if (originalRooms.isEmpty()) {
            throw new IllegalStateException("No original existing rooms found in " + sourceRoomsDb);
        }
        DatabaseConnection db = DatabaseConnection.openFile(targetPath);
        try {
            RoomDAO roomDAO = new RoomDAO(db);
            db.runInWriteTransaction("Copy original campus rooms", connection -> {
                for (Room room : originalRooms) {
                    roomDAO.insert(connection, room);
                }
            });
        } finally {
            db.close();
        }
    }

    private static boolean containsLegacyDemoRooms(Path dbPath) {
        DatabaseConnection db = DatabaseConnection.openFile(dbPath);
        try {
            for (Room room : new RoomDAO(db).loadAll()) {
                if (room.getRoomName().startsWith("Demo ")) {
                    return true;
                }
            }
            return false;
        } finally {
            db.close();
        }
    }

    /**
     * Loads the original campus rooms from the given database, skipping
     * obsolete synthetic {@code "Demo "} rooms if present.
     *
     * @param sourceRoomsDb the database holding the original rooms
     * @return the original campus rooms
     * @throws IllegalStateException when the source database contains no rooms
     */
    public static List<Room> loadOriginalRooms(Path sourceRoomsDb) {
        DatabaseConnection source = DatabaseConnection.openFile(sourceRoomsDb);
        try {
            List<Room> rooms = new ArrayList<>();
            for (Room room : new RoomDAO(source).loadAll()) {
                // Skip legacy synthetic "Demo ..." rooms if present in an older DB.
                if (room.getRoomName().startsWith("Demo ")) {
                    continue;
                }
                rooms.add(room);
            }
            return rooms;
        } finally {
            source.close();
        }
    }

    /**
     * Deletes the demo database files (database, WAL and SHM side
     * files).
     *
     * <p>Safety guard: refuses any database whose filename does not
     * contain "demo".
     *
     * @param targetPath the demo database to delete
     * @throws IOException when the files cannot be deleted
     * @throws IllegalArgumentException when the filename does not
     *         contain "demo"
     */
    public static void resetDemoDatabaseFiles(Path targetPath) throws IOException {
        Path normalized = targetPath.toAbsolutePath().normalize();
        assertDemoDatabaseFilename(normalized);
        deleteDatabaseFiles(normalized);
    }

    private static void assertDemoDatabaseFilename(Path normalized) {
        String fileName = normalized.getFileName() == null
                ? "" : normalized.getFileName().toString().toLowerCase();
        if (!fileName.contains("demo")) {
            throw new IllegalArgumentException(
                    "Safety check refused to reset \"" + normalized
                            + "\": filename must contain \"demo\".");
        }
    }

    private static void deleteDatabaseFiles(Path normalized) throws IOException {
        Files.deleteIfExists(normalized);
        Files.deleteIfExists(Paths.get(normalized + "-wal"));
        Files.deleteIfExists(Paths.get(normalized + "-shm"));
    }
}

package com.sitogether.dao;

import com.sitogether.enums.ResourceCategory;
import com.sitogether.model.Resource;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Loads and saves the campus resource inventory (the {@code resources}
 * table).
 *
 * <p>Like {@link RoomDAO} it works with the <em>shared</em> {@link
 * Resource} objects of the application: every request and allocation
 * that is loaded references the same {@code Resource} object, so
 * quantity changes made by one part of the program are instantly
 * visible everywhere. Any {@link java.sql.SQLException} is wrapped
 * into a {@link com.sitogether.exception.DatabaseException} with a
 * readable message by the {@link DatabaseConnection} transaction
 * helpers.
 */
public class ResourceDAO {
    private final DatabaseConnection database;

    /**
     * Creates a resource DAO for the given database connection holder.
     *
     * @param db the shared SQLite connection of the application
     */
    public ResourceDAO(DatabaseConnection db) {
        this.database = db;
    }

    /**
     * Loads the whole resource inventory using the shared connection,
     * in the order the resources were created.
     *
     * @return all resources currently stored in the database
     * @throws com.sitogether.exception.DatabaseException when the read fails
     */
    public List<Resource> loadAll() {
        return database.withReadLock("Could not load the resources from the database",
                this::loadAll);
    }

    /**
     * Loads the whole resource inventory using the given connection, so
     * the read runs inside the caller's transaction and sees a
     * consistent snapshot.
     *
     * @param connection the connection of the caller's transaction
     * @return all resources currently stored in the database
     * @throws SQLException when the read fails
     */
    public List<Resource> loadAll(Connection connection) throws SQLException {
        ArrayList<Resource> resources = new ArrayList<>();
        // rowid keeps the resources in the order they were created.
        String sql = "SELECT resource_id, name, category, description, total_quantity, "
                + "available_quantity FROM resources ORDER BY rowid";
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                Resource resource = new Resource(
                        result.getInt("resource_id"),
                        result.getString("name"),
                        ResourceCategory.valueOf(result.getString("category")),
                        result.getString("description"),
                        result.getInt("total_quantity"),
                        result.getInt("available_quantity"));
                resources.add(resource);
            }
        }
        return resources;
    }

    /**
     * Inserts a new resource in its own write transaction.
     *
     * @param resource the resource to save
     * @throws com.sitogether.exception.DatabaseException when the write fails,
     *         for example when the name is already taken
     */
    public void insert(Resource resource) {
        database.runInWriteTransaction(
                "Could not save the resource " + resource.getName() + " in the database",
                connection -> insert(connection, resource));
    }

    /**
     * Inserts a new resource using the given connection and writes the
     * generated database ID back into the object, so the caller can use
     * it right away. The {@code UNIQUE(name)} constraint of the table
     * rejects duplicate resource names.
     *
     * @param connection the connection of the caller's transaction
     * @param resource the resource to save
     * @throws SQLException when the write fails
     */
    public void insert(Connection connection, Resource resource) throws SQLException {
        String sql = "INSERT INTO resources (name, category, description, total_quantity, "
                + "available_quantity) VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, resource.getName());
            statement.setString(2, resource.getCategory().name());
            statement.setString(3, resource.getDescription());
            statement.setInt(4, resource.getTotalQuantity());
            statement.setInt(5, resource.getAvailableQuantity());
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (keys.next()) {
                    resource.setResourceId(keys.getInt(1));
                }
            }
        }
    }

    /**
     * Updates the quantity columns of one resource using the given
     * connection, after an allocation, a release or a restock. The name
     * and category never change after creation.
     *
     * @param connection the connection of the caller's transaction
     * @param resource the resource whose quantities are saved
     * @throws SQLException when the write fails
     */
    public void update(Connection connection, Resource resource) throws SQLException {
        String sql = "UPDATE resources SET total_quantity = ?, available_quantity = ? "
                + "WHERE resource_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, resource.getTotalQuantity());
            statement.setInt(2, resource.getAvailableQuantity());
            statement.setInt(3, resource.getResourceId());
            statement.executeUpdate();
        }
    }

    /**
     * Reads one resource by ID directly from the database (used by
     * tests to check that a transaction really committed the quantities).
     *
     * @param connection the connection to read from
     * @param resourceId the database ID of the resource
     * @return a fresh copy of the resource, or {@code null} when no row matches
     * @throws SQLException when the read fails
     */
    public static Resource readById(Connection connection, int resourceId) throws SQLException {
        String sql = "SELECT resource_id, name, category, description, total_quantity, "
                + "available_quantity FROM resources WHERE resource_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, resourceId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) return null;
                return new Resource(
                        result.getInt("resource_id"),
                        result.getString("name"),
                        ResourceCategory.valueOf(result.getString("category")),
                        result.getString("description"),
                        result.getInt("total_quantity"),
                        result.getInt("available_quantity"));
            }
        }
    }

    /**
     * Reads one resource by name directly from the database; resource
     * names are unique.
     *
     * @param connection the connection to read from
     * @param name the exact name of the resource
     * @return a fresh copy of the resource, or {@code null} when no row matches
     * @throws SQLException when the read fails
     */
    public static Resource readByName(Connection connection, String name) throws SQLException {
        String sql = "SELECT resource_id FROM resources WHERE name = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, name);
            try (ResultSet result = statement.executeQuery()) {
                return result.next()
                        ? readById(connection, result.getInt("resource_id")) : null;
            }
        }
    }

    /**
     * Counts the rows of the {@code resources} table (used by tests).
     *
     * @param connection the connection to read from
     * @return the number of stored resources
     * @throws SQLException when the read fails
     */
    public static int count(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT COUNT(*) FROM resources")) {
            return result.next() ? result.getInt(1) : 0;
        }
    }
}

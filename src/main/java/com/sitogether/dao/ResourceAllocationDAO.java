package com.sitogether.dao;

import com.sitogether.enums.AllocationStatus;
import com.sitogether.model.Event;
import com.sitogether.model.Resource;
import com.sitogether.model.ResourceAllocation;
import com.sitogether.model.ResourceRequest;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/**
 * Loads and saves the resource <em>requests</em> of an event (the
 * {@code event_resources} table) and the real <em>allocations</em>
 * (the {@code resource_allocations} table).
 *
 * <p>The two tables let the database distinguish between what the
 * coordinator asked for and what could really be reserved: an
 * {@code event_resources} row without a matching allocation row (or
 * with a smaller allocation) is a visible shortage. Both tables are
 * always rewritten together for one event ({@link
 * #saveAllForEvent(Connection, Event)}), inside the write transaction
 * the caller opened, so requests and allocations can never drift out
 * of sync.
 */
public class ResourceAllocationDAO {
    private final DatabaseConnection database;

    /**
     * Creates a resource allocation DAO for the given database
     * connection holder.
     *
     * @param db the shared SQLite connection of the application
     */
    public ResourceAllocationDAO(DatabaseConnection db) {
        this.database = db;
    }

    /**
     * Loads all requests and allocations of all events and attaches
     * them to their events using the given connection, so the read runs
     * inside the caller's transaction.
     *
     * <p>Every request and allocation gets the <em>shared</em> {@link
     * Resource} object of the loaded inventory, exactly like events get
     * the shared {@link com.sitogether.model.Room} objects. Incomplete
     * rows (event or resource no longer exists) are skipped.
     *
     * @param connection the connection of the caller's transaction
     * @param events the events the requests are attached to
     * @param resources the shared inventory used for the resource lookups
     * @throws SQLException when the read fails
     */
    public void loadAll(Connection connection, List<Event> events,
                        List<Resource> resources) throws SQLException {
        for (Event event : events) {
            event.getResourceRequests().clear();
        }
        String sql = "SELECT request_id, event_id, resource_id, quantity "
                + "FROM event_resources ORDER BY request_id";
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                Event event = findEvent(events, result.getString("event_id"));
                Resource resource = findResource(resources, result.getInt("resource_id"));
                if (event == null || resource == null) continue; // incomplete row: skip it

                ResourceRequest request = new ResourceRequest(event.getEventId(),
                        resource, result.getInt("quantity"));
                event.getResourceRequests().add(request);
            }
        }
        loadAllocations(connection, events, resources);
    }

    /**
     * Loads the allocations and attaches each one to the matching
     * request of the same event and resource. A matching request always
     * exists because both tables are always written together.
     *
     * @param connection the connection of the caller's transaction
     * @param events the events the allocations belong to
     * @param resources the shared inventory used for the resource lookups
     * @throws SQLException when the read fails
     */
    private void loadAllocations(Connection connection, List<Event> events,
                                 List<Resource> resources) throws SQLException {
        String sql = "SELECT event_id, resource_id, quantity, status "
                + "FROM resource_allocations ORDER BY allocation_id";
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                Event event = findEvent(events, result.getString("event_id"));
                Resource resource = findResource(resources, result.getInt("resource_id"));
                if (event == null || resource == null) continue;

                ResourceAllocation allocation = new ResourceAllocation(event.getEventId(),
                        resource, result.getInt("quantity"),
                        AllocationStatus.valueOf(result.getString("status")));

                // Attach the allocation to the request of the same event
                // and resource. A matching request always exists because
                // both tables are always written together.
                for (ResourceRequest request : event.getResourceRequests()) {
                    if (request.getResource().getResourceId() == resource.getResourceId()) {
                        request.setAllocation(allocation);
                        break;
                    }
                }
            }
        }
    }

    /**
     * Replaces all stored requests and allocations of one event with
     * the lists currently attached to the event object, using the given
     * connection. Both tables are cleared and refilled in one batch, so
     * the write runs atomically inside the caller's transaction.
     *
     * @param connection the connection of the caller's transaction
     * @param event the event whose requests and allocations are saved
     * @throws SQLException when the write fails
     */
    public void saveAllForEvent(Connection connection, Event event) throws SQLException {
        try (PreparedStatement deleteRequests = connection.prepareStatement(
                "DELETE FROM event_resources WHERE event_id = ?")) {
            deleteRequests.setString(1, event.getEventId());
            deleteRequests.executeUpdate();
        }
        try (PreparedStatement deleteAllocations = connection.prepareStatement(
                "DELETE FROM resource_allocations WHERE event_id = ?")) {
            deleteAllocations.setString(1, event.getEventId());
            deleteAllocations.executeUpdate();
        }

        String insertRequest = "INSERT INTO event_resources (event_id, resource_id, quantity) "
                + "VALUES (?, ?, ?)";
        String insertAllocation = "INSERT INTO resource_allocations "
                + "(event_id, resource_id, quantity, status) VALUES (?, ?, ?, ?)";
        try (PreparedStatement requestStatement = connection.prepareStatement(insertRequest);
             PreparedStatement allocationStatement = connection.prepareStatement(insertAllocation)) {
            for (ResourceRequest request : event.getResourceRequests()) {
                requestStatement.setString(1, event.getEventId());
                requestStatement.setInt(2, request.getResource().getResourceId());
                requestStatement.setInt(3, request.getRequestedQuantity());
                requestStatement.executeUpdate();

                ResourceAllocation allocation = request.getAllocation();
                if (allocation != null) {
                    allocationStatement.setString(1, event.getEventId());
                    allocationStatement.setInt(2, allocation.getResource().getResourceId());
                    allocationStatement.setInt(3, allocation.getQuantity());
                    allocationStatement.setString(4, allocation.getStatus().name());
                    allocationStatement.executeUpdate();
                }
            }
        }
    }

    // ---------- helpers ----------

    /**
     * Finds the event with the given ID inside the loaded event list.
     *
     * @param events the events to search
     * @param eventId the exact event ID to find
     * @return the matching event, or {@code null} when none matches
     */
    private Event findEvent(List<Event> events, String eventId) {
        for (Event event : events) {
            if (event.getEventId().equals(eventId)) return event;
        }
        return null;
    }

    /**
     * Finds the resource with the given database ID inside the loaded
     * inventory.
     *
     * @param resources the inventory to search
     * @param resourceId the resource ID to find
     * @return the matching resource, or {@code null} when none matches
     */
    private Resource findResource(List<Resource> resources, int resourceId) {
        for (Resource resource : resources) {
            if (resource.getResourceId() == resourceId) return resource;
        }
        return null;
    }
}

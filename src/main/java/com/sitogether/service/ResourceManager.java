package com.sitogether.service;

import com.sitogether.enums.AllocationStatus;
import com.sitogether.enums.ResourceCategory;
import com.sitogether.exception.RegistrationException;
import com.sitogether.model.Event;
import com.sitogether.model.Resource;
import com.sitogether.model.ResourceAllocation;
import com.sitogether.model.ResourceRequest;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Contains the business rules of the campus resource inventory
 * (professor's comment 1: managing and allocating materials and
 * equipment for events).
 *
 * <p>Like {@link RoomManager} and {@link EventManager}, this class
 * works on the in-memory lists that AppContext loads fresh from SQLite
 * inside each write transaction. It contains no SQL - the database
 * changes are made by the
 * {@link com.sitogether.dao.ResourceDAO} and
 * {@link com.sitogether.dao.ResourceAllocationDAO} afterwards, so
 * allocation rules stay in the service layer and database operations
 * stay in the DAOs.
 *
 * <p>Main rules:
 * <ul>
 *   <li>a quantity is never allocated that the stock does not have (a
 *       shortage is returned and shown, never silently ignored),</li>
 *   <li>reusable equipment becomes available again when an event is
 *       cancelled or completed,</li>
 *   <li>consumable material stays deducted once it is allocated,</li>
 *   <li>inventory quantities can never become negative.</li>
 * </ul>
 */
public class ResourceManager {
    private final List<Resource> resources;

    /**
     * Creates a resource manager working on the given inventory list.
     *
     * @param resources the in-memory inventory used inside one transaction
     */
    public ResourceManager(List<Resource> resources) {
        this.resources = resources;
    }

    /**
     * Returns the inventory this manager works with.
     *
     * @return the list of resources
     */
    public List<Resource> getResources() { return resources; }

    /**
     * Finds a resource by its database ID.
     *
     * @param resourceId the database ID to look up
     * @return the matching resource, or {@code null} when the ID is unknown
     */
    public Resource findResource(int resourceId) {
        for (Resource resource : resources) {
            if (resource.getResourceId() == resourceId) return resource;
        }
        return null;
    }

    /**
     * Finds a resource by its name (case-insensitive). Resource names
     * are unique - the database has a {@code UNIQUE} constraint too -
     * and the case-insensitive comparison matches the other ID lookups.
     *
     * @param name the resource name to look up
     * @return the matching resource, or {@code null} when the name is unknown
     */
    public Resource findResourceByName(String name) {
        for (Resource resource : resources) {
            if (resource.getName().equalsIgnoreCase(name)) return resource;
        }
        return null;
    }

    // ---------- inventory management ----------

    /**
     * Adds a new resource to the in-memory inventory.
     *
     * <p>The caller ({@link com.sitogether.app.AppContext}) runs this
     * inside the write transaction and persists the resource through
     * the {@link com.sitogether.dao.ResourceDAO}. The input is
     * validated before anything is added, so a rejected call changes
     * nothing.
     *
     * @param name the unique resource name, must not be empty
     * @param category whether the resource is reusable equipment or consumable material
     * @param description a short description, may be empty
     * @param quantity the number of units, must not be negative
     * @return the created resource (not yet persisted, no database ID yet)
     * @throws com.sitogether.exception.RegistrationException when the
     *         name is empty or already taken, the category is missing
     *         or the quantity is negative
     */
    public Resource addResource(String name, ResourceCategory category,
                                String description, int quantity) {
        if (name == null || name.trim().isEmpty()) {
            throw new RegistrationException("Please enter a name for the resource.");
        }
        String trimmedName = name.trim();
        if (category == null) {
            throw new RegistrationException(
                    "Please choose whether the resource is reusable equipment or consumable material.");
        }
        if (quantity < 0) {
            throw new RegistrationException(
                    "The quantity cannot be negative. Enter 0 or more.");
        }
        if (findResourceByName(trimmedName) != null) {
            throw new RegistrationException("A resource named \"" + trimmedName
                    + "\" already exists. Add stock to the existing resource instead.");
        }
        Resource resource = new Resource(trimmedName, category, description, quantity);
        resources.add(resource);
        return resource;
    }

    /**
     * Adds newly bought or newly printed units to an existing resource.
     *
     * <p>Restocked units are unused, so both the total and the
     * available quantity grow.
     *
     * @param resource the resource that received new stock
     * @param additionalUnits the number of new units, at least 1
     * @throws com.sitogether.exception.RegistrationException when the
     *         amount is zero or negative
     */
    public void restock(Resource resource, int additionalUnits) {
        if (additionalUnits <= 0) {
            throw new RegistrationException(
                    "Enter a stock increase of at least 1.");
        }
        resource.setTotalQuantity(resource.getTotalQuantity() + additionalUnits);
        resource.setAvailableQuantity(resource.getAvailableQuantity() + additionalUnits);
    }

    // ---------- checking and allocating ----------

    /**
     * Checks which of the given requests cannot be fulfilled with the
     * current stock, without changing anything.
     *
     * <p>The coordinator form uses this BEFORE saving so shortages can
     * be shown and approved instead of failing silently.
     *
     * @param requests the requests to check
     * @return a list with one {@link Shortage} per unfulfilled request;
     *         empty when everything is available
     * @throws com.sitogether.exception.RegistrationException when the
     *         request list itself is invalid (see {@link #allocateForEvent(Event)})
     */
    public List<Shortage> checkAvailability(List<ResourceRequest> requests) {
        List<Shortage> shortages = new ArrayList<>();
        validateRequests(requests);
        for (ResourceRequest request : requests) {
            int available = request.getResource().getAvailableQuantity();
            if (request.getRequestedQuantity() > available) {
                shortages.add(new Shortage(request.getResource(),
                        request.getRequestedQuantity(), available));
            }
        }
        return shortages;
    }

    /**
     * Allocates as much of every request as the current stock allows
     * for the given event.
     *
     * <p>Each request receives {@code min(requestedQuantity,
     * availableQuantity)}:
     * <ul>
     *   <li>equipment: the units are reserved (the available quantity
     *       decreases) and stay reserved until the event is cancelled
     *       or completed,</li>
     *   <li>consumables: the units are deducted from the stock and
     *       never return.</li>
     * </ul>
     *
     * <p>The returned list reports every shortage so the caller can
     * show it - a shortage is never silently ignored. Invalid input
     * (duplicates, unknown resource, quantities below 1) throws BEFORE
     * anything is changed, so a failed allocation can never leave a
     * half-updated inventory. Runs inside the AppContext write
     * transaction; the caller persists the changed resources through
     * the {@link com.sitogether.dao.ResourceDAO}.
     *
     * @param event the event whose resource requests are allocated
     * @return a list with one {@link Shortage} per request that could
     *         not be fulfilled completely; empty when everything was allocated
     * @throws com.sitogether.exception.RegistrationException when the
     *         request list is invalid (duplicates, quantity below 1,
     *         unknown resource)
     */
    public List<Shortage> allocateForEvent(Event event) {
        List<ResourceRequest> requests = event.getResourceRequests();
        validateRequests(requests);

        // First pass: compute the plan without touching the stock.
        List<Integer> quantitiesToAllocate = new ArrayList<>();
        List<Shortage> shortages = new ArrayList<>();
        for (ResourceRequest request : requests) {
            int available = request.getResource().getAvailableQuantity();
            int quantity = Math.min(request.getRequestedQuantity(), available);
            quantitiesToAllocate.add(quantity);
            if (quantity < request.getRequestedQuantity()) {
                shortages.add(new Shortage(request.getResource(),
                        request.getRequestedQuantity(), available));
            }
        }

        // Second pass: apply the plan (stock decreases, allocations created).
        for (int i = 0; i < requests.size(); i++) {
            ResourceRequest request = requests.get(i);
            int quantity = quantitiesToAllocate.get(i);
            request.setAllocation(null);
            if (quantity > 0) {
                Resource resource = request.getResource();
                resource.setAvailableQuantity(resource.getAvailableQuantity() - quantity);
                request.setAllocation(new ResourceAllocation(event.getEventId(),
                        resource, quantity));
            }
        }
        return shortages;
    }

    /**
     * Releases everything an event currently holds, following the rules
     * of each resource type. Called when an event is cancelled or
     * completed:
     * <ul>
     *   <li>reusable equipment returns to the available stock (the
     *       allocation becomes {@code RELEASED}),</li>
     *   <li>consumable material stays deducted and is marked {@code
     *       CONSUMED}.</li>
     * </ul>
     *
     * @param event the event whose allocations are released
     */
    public void releaseForEvent(Event event) {
        for (ResourceRequest request : event.getResourceRequests()) {
            ResourceAllocation allocation = request.getAllocation();
            if (allocation == null || allocation.getStatus() != AllocationStatus.ALLOCATED) {
                continue; // nothing reserved for this request right now
            }
            if (allocation.getResource().getCategory().isReusable()) {
                Resource resource = allocation.getResource();
                resource.setAvailableQuantity(resource.getAvailableQuantity()
                        + allocation.getQuantity());
                allocation.setStatus(AllocationStatus.RELEASED);
            } else {
                allocation.setStatus(AllocationStatus.CONSUMED);
            }
        }
    }

    // ---------- validation helpers ----------

    /**
     * Validates the request list BEFORE any quantity is changed. This
     * is what makes a failed allocation atomic at the service level:
     * every problem is detected while the inventory is still untouched.
     *
     * @param requests the requests to validate
     * @throws com.sitogether.exception.RegistrationException when a
     *         request has no resource, a quantity below 1, an unknown
     *         resource, or when a resource is requested twice
     */
    private void validateRequests(List<ResourceRequest> requests) {
        if (requests == null || requests.isEmpty()) {
            return; // an event without resource requests is fine
        }
        Set<String> seenResourceNames = new HashSet<>();
        for (ResourceRequest request : requests) {
            if (request == null || request.getResource() == null) {
                throw new RegistrationException(
                        "A resource request has no resource. Please remove it and try again.");
            }
            if (request.getRequestedQuantity() <= 0) {
                throw new RegistrationException("The requested quantity for "
                        + request.getResource().getName() + " must be at least 1.");
            }
            if (request.getResource().getResourceId() <= 0
                    && findResourceByName(request.getResource().getName()) == null) {
                throw new RegistrationException("The resource "
                        + request.getResource().getName()
                        + " is not in the inventory anymore.");
            }
            if (!seenResourceNames.add(request.getResource().getName().toLowerCase())) {
                throw new RegistrationException("The resource "
                        + request.getResource().getName()
                        + " is requested twice. Please combine the requests into one.");
            }
        }
    }

    /**
     * One unfulfilled part of a request: the coordinator asked for more
     * than the current stock allows. Carries all numbers the GUI needs
     * to explain the shortage.
     */
    public static class Shortage {
        private final Resource resource;
        private final int requestedQuantity;
        private final int availableQuantity;

        /**
         * Creates a shortage record for one resource.
         *
         * @param resource the resource that is (partly) unavailable
         * @param requestedQuantity the quantity the coordinator asked for
         * @param availableQuantity the quantity currently in stock
         */
        public Shortage(Resource resource, int requestedQuantity, int availableQuantity) {
            this.resource = resource;
            this.requestedQuantity = requestedQuantity;
            this.availableQuantity = availableQuantity;
        }

        /**
         * Returns the resource that is (partly) unavailable.
         *
         * @return the resource of the shortage
         */
        public Resource getResource() { return resource; }

        /**
         * Returns the quantity the coordinator asked for.
         *
         * @return the requested quantity
         */
        public int getRequestedQuantity() { return requestedQuantity; }

        /**
         * Returns the quantity currently available in the stock.
         *
         * @return the available quantity
         */
        public int getAvailableQuantity() { return availableQuantity; }

        /**
         * Returns how many units are missing to fulfill the request.
         *
         * @return the difference between requested and available quantity
         */
        public int getShortfallQuantity() { return requestedQuantity - availableQuantity; }

        /**
         * Returns a readable one-line message for dialogs and status
         * labels, for example {@code "Tablet: requested 50, only 30
         * available (missing 20)"}.
         *
         * @return the shortage described in one line
         */
        public String describe() {
            return resource.getName() + ": requested " + requestedQuantity
                    + ", only " + availableQuantity + " available (missing "
                    + getShortfallQuantity() + ")";
        }
    }
}

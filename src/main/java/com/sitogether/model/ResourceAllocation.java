package com.sitogether.model;

import com.sitogether.enums.AllocationStatus;

/**
 * One actual allocation of a resource for an event: the quantity that
 * was really reserved (reusable equipment) or taken from stock
 * (consumable material), stored in the {@code resource_allocations}
 * table.
 *
 * <p>The allocation is created by the {@link
 * com.sitogether.service.ResourceManager} and always belongs to one
 * {@link ResourceRequest}; its status explains what happened to the
 * units (see {@link com.sitogether.enums.AllocationStatus}).
 */
public class ResourceAllocation {
    private String eventId;
    private Resource resource;
    private int quantity;
    private AllocationStatus status;

    /**
     * Creates a fresh allocation in the {@link
     * com.sitogether.enums.AllocationStatus#ALLOCATED} state.
     *
     * @param eventId the ID of the event that receives the units
     * @param resource the allocated resource
     * @param quantity the number of units allocated, at least 1
     */
    public ResourceAllocation(String eventId, Resource resource, int quantity) {
        this(eventId, resource, quantity, AllocationStatus.ALLOCATED);
    }

    /**
     * Full constructor used by the {@link
     * com.sitogether.dao.ResourceAllocationDAO} when loading an
     * allocation from the database.
     *
     * @param eventId the ID of the event that received the units
     * @param resource the allocated resource
     * @param quantity the number of units allocated
     * @param status the current status of the allocation
     */
    public ResourceAllocation(String eventId, Resource resource, int quantity,
                              AllocationStatus status) {
        this.eventId = eventId;
        this.resource = resource;
        this.quantity = quantity;
        this.status = status;
    }

    /**
     * Returns the ID of the event this allocation belongs to.
     *
     * @return the event ID
     */
    public String getEventId() { return eventId; }

    /**
     * Returns the allocated resource.
     *
     * @return the shared {@link Resource} object of the inventory
     */
    public Resource getResource() { return resource; }

    /**
     * Returns the number of units that were allocated.
     *
     * @return the allocated quantity
     */
    public int getQuantity() { return quantity; }

    /**
     * Returns the current status of this allocation.
     *
     * @return the allocation status
     */
    public AllocationStatus getStatus() { return status; }

    /**
     * Updates the status of this allocation. Called by the
     * {@link com.sitogether.service.ResourceManager} when equipment is
     * released (returned) or consumable material is marked consumed.
     *
     * @param status the new allocation status
     */
    public void setStatus(AllocationStatus status) { this.status = status; }
}

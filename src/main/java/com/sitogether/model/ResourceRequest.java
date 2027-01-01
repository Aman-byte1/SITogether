package com.sitogether.model;

import com.sitogether.enums.AllocationStatus;

/**
 * One resource request of an event: the coordinator asks for a certain
 * quantity of one resource when creating or editing an event.
 *
 * <p>The <em>request</em> is stored in the {@code event_resources}
 * table. What could really be reserved is stored in the {@code
 * resource_allocations} table and kept here as the allocation object
 * ( {@code null} while nothing was allocated, for example because the
 * whole stock was already reserved by other events). The difference
 * between the requested and the allocated quantity is the visible
 * shortage of the event.
 */
public class ResourceRequest {
    private String eventId;
    private Resource resource;
    private int requestedQuantity;
    private ResourceAllocation allocation;

    /**
     * Creates a request for a quantity of one resource.
     *
     * @param eventId the ID of the event that requests the resource,
     *                may be {@code null} while the request is still
     *                being built in the event form
     * @param resource the requested resource of the inventory
     * @param requestedQuantity the quantity the coordinator wants, at least 1
     */
    public ResourceRequest(String eventId, Resource resource, int requestedQuantity) {
        this.eventId = eventId;
        this.resource = resource;
        this.requestedQuantity = requestedQuantity;
    }

    /**
     * Returns the ID of the event this request belongs to.
     *
     * @return the event ID, or {@code null} before the request was saved
     */
    public String getEventId() { return eventId; }

    /**
     * Returns the resource this request asks for.
     *
     * @return the shared {@link Resource} object of the inventory
     */
    public Resource getResource() { return resource; }

    /**
     * Returns the quantity the coordinator asked for.
     *
     * @return the requested quantity
     */
    public int getRequestedQuantity() { return requestedQuantity; }

    /**
     * Returns the allocation that was really possible for this request.
     *
     * @return the allocation, or {@code null} when nothing was allocated
     */
    public ResourceAllocation getAllocation() { return allocation; }

    /**
     * Sets the ID of the event this request belongs to. Called by
     * {@link com.sitogether.app.AppContext} when the request is saved.
     *
     * @param eventId the event ID
     */
    public void setEventId(String eventId) { this.eventId = eventId; }

    /**
     * Sets the real allocation for this request. Called by the
     * {@link com.sitogether.service.ResourceManager} during allocation
     * and release; passing {@code null} removes the allocation.
     *
     * @param allocation the allocation, or {@code null} when nothing was allocated
     */
    public void setAllocation(ResourceAllocation allocation) { this.allocation = allocation; }

    /**
     * Returns the quantity that could really be allocated.
     *
     * @return the allocated quantity, or {@code 0} when nothing was allocated
     */
    public int getAllocatedQuantity() {
        return allocation == null ? 0 : allocation.getQuantity();
    }

    /**
     * Returns how many units are still missing to fulfill the whole request.
     *
     * @return the shortage, or {@code 0} when the request is fully allocated
     */
    public int getShortageQuantity() {
        return Math.max(0, requestedQuantity - getAllocatedQuantity());
    }

    /**
     * Returns whether the full requested quantity was allocated.
     *
     * @return {@code true} when there is no shortage
     */
    public boolean isFullyAllocated() {
        return getShortageQuantity() == 0;
    }

    /**
     * Returns whether the allocation is still reserved for the event
     * right now. Equipment can be released later; consumables are
     * marked consumed after the event.
     *
     * @return {@code true} when an {@link com.sitogether.enums.AllocationStatus#ALLOCATED}
     *         allocation exists
     */
    public boolean isCurrentlyAllocated() {
        return allocation != null && allocation.getStatus() == AllocationStatus.ALLOCATED;
    }

    /**
     * Returns a readable one-line description used by lists in the GUI.
     *
     * @return the resource name and requested quantity in one line
     */
    @Override
    public String toString() {
        return resource.getName() + " x " + requestedQuantity;
    }
}

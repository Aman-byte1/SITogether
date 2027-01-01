package com.sitogether.enums;

/**
 * The status of one row in the {@code resource_allocations} table: a
 * real allocation of a resource for one event.
 *
 * <p>The status explains what happened to the units, so the allocation
 * history stays readable even after an event has ended.
 */
public enum AllocationStatus {
    /** The quantity is currently reserved by the upcoming event (equipment) or was taken from stock (consumable). */
    ALLOCATED,

    /** Reusable equipment that was returned after cancellation or completion and is available again. */
    RELEASED,

    /** Consumable material that was used by the event; the stock stays deducted. */
    CONSUMED
}

package com.sitogether.enums;

/**
 * The life cycle state of an event.
 *
 * <p>Only {@code UPCOMING} events block their rooms and accept
 * registrations: completed and cancelled events free their room slots
 * for new bookings and are closed for registration. Cancelling or
 * completing an event also releases its reusable equipment back into
 * the resource inventory.
 */
public enum EventStatus {
    /** The event is published and lies in the future. */
    UPCOMING,

    /** The event was cancelled and is invisible to participants. */
    CANCELLED,

    /** The event has taken place. */
    COMPLETED
}

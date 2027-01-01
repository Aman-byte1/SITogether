package com.sitogether.enums;

/**
 * The state of one participant's registration for an event.
 *
 * <p>Confirmations and waitlist entries are active states; a cancelled
 * registration keeps its row for the history but frees the place, so a
 * participant may register again later. Only active registrations count
 * towards the capacity and the FIFO waitlist of an event.
 */
public enum RegistrationStatus {
    /** The participant has a confirmed place in the event. */
    CONFIRMED,

    /** The event is full and the participant holds a FIFO waitlist position. */
    WAITLISTED,

    /** The participant's place or waitlist position was cancelled. */
    CANCELLED
}

package com.sitogether.enums;

/**
 * How participants get into an event.
 *
 * <p>For a {@code MANDATORY} event every eligible participant is
 * enrolled automatically (and new eligible profiles are enrolled when
 * they are created); the capacity equals the number of eligible
 * participants. For an {@code OPTIONAL} event participants register
 * themselves while seats are free and join the FIFO waitlist afterwards.
 */
public enum ParticipationType {
    /** Eligible participants are enrolled automatically. */
    MANDATORY,

    /** Participants register themselves and may join the waitlist. */
    OPTIONAL
}

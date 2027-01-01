package com.sitogether.enums;

/**
 * How important the schedule of an event is (professor's comment 2).
 *
 * <p>The priority influences the scheduling suggestions of the {@link
 * com.sitogether.service.SchedulingManager}: how far into the future
 * alternative dates are searched for a high-priority event and how
 * conflicts with lower-priority events are reported to the coordinator.
 * The priority never moves or cancels an existing booking
 * automatically - it only changes what the system suggests and reports.
 */
public enum EventPriority {
    /** A low-priority event; alternative dates are searched on the requested day only. */
    LOW,

    /** The default priority of every event; alternative dates are searched on the requested day only. */
    NORMAL,

    /** An important event; alternative dates are additionally searched on the next three days. */
    HIGH,

    /** A critical event; alternative dates are additionally searched on the next seven days. */
    CRITICAL;

    /**
     * Returns the readable name of this priority (for example {@code
     * "Normal"} instead of {@code NORMAL}).
     *
     * @return the display name of the priority
     */
    public String getDisplayName() {
        switch (this) {
            case LOW: return "Low";
            case NORMAL: return "Normal";
            case HIGH: return "High";
            default: return "Critical";
        }
    }
}

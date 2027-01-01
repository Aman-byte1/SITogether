package com.sitogether.enums;

/**
 * The attendance record of one confirmed participant of an event.
 *
 * <p>Attendance can only be recorded for confirmed registrations;
 * waitlisted participants have no place to attend yet.
 */
public enum AttendanceStatus {
    /** No attendance has been recorded for this participant yet. */
    NOT_RECORDED,

    /** The participant attended the event. */
    PRESENT,

    /** The participant had a confirmed place but did not attend. */
    ABSENT
}

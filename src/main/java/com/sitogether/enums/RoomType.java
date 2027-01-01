package com.sitogether.enums;

/**
 * The type of a campus room, describing how the room is normally used.
 *
 * <p>The room type is shown in the room lists and schedules; the
 * scheduling logic itself works with capacity and time conflicts, so
 * every room type can be recommended if it is free and big enough.
 */
public enum RoomType {
    /** A room used for regular small-group teaching. */
    CLASSROOM,

    /** A large room used for lectures and big presentations. */
    LECTURE_HALL,

    /** A room equipped for practical laboratory sessions. */
    LABORATORY,

    /** A room used for club activities and informal meetings. */
    ACTIVITY_ROOM
}

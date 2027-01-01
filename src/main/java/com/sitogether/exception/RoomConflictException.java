package com.sitogether.exception;

/**
 * Thrown when an event wants to use a room at a time where the room is
 * already booked by another upcoming event.
 *
 * <p>The service layer throws this exception before every event save
 * ({@link com.sitogether.service.RoomManager#validateAvailable}), so a
 * booking conflict can never reach the database, even if a caller
 * forgot to check availability first. The message names the room, the
 * booked date and time and suggests alternatives.
 */
public class RoomConflictException extends SitogetherException {

    /**
     * Creates the exception with a message naming the conflicted room
     * and the booking that blocks it.
     *
     * @param message the message shown to the coordinator
     */
    public RoomConflictException(String message) {
        super(message);
    }
}

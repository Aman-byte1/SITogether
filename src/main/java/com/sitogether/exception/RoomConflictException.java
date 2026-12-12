package com.sitogether.exception;

// Thrown when an event wants to use a room at a time where the room is
// already booked by another upcoming event. The service layer throws this
// exception so a booking conflict can never be saved, even if a caller
// forgot to check availability first.
public class RoomConflictException extends SitogetherException {

    public RoomConflictException(String message) {
        super(message);
    }
}

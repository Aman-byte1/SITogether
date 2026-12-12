package com.sitogether.exception;

// Thrown when an operation refers to an event ID that does not exist in
// the SITogether data, for example registering for "E99" when only E1-E4
// are published.
public class EventNotFoundException extends SitogetherException {

    public EventNotFoundException(String message) {
        super(message);
    }
}

package com.sitogether.exception;

// Thrown when a participant tries to do something the registration rules
// do not allow, for example:
// - registering twice for the same event,
// - registering for an event they are not in the audience for,
// - registering for a cancelled, completed or mandatory event,
// - cancelling a place they do not have.
//
// The message is written for normal users: the GUI shows it directly in
// the status line or dialog, never with a stack trace.
public class RegistrationException extends SitogetherException {

    public RegistrationException(String message) {
        super(message);
    }
}

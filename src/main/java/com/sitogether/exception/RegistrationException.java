package com.sitogether.exception;

/**
 * Thrown when a participant tries to do something the registration
 * rules do not allow, for example registering twice for the same event,
 * registering without being in the audience, registering for a
 * cancelled, completed or mandatory event, or cancelling a place they
 * do not have.
 *
 * <p>The message is written for normal users: the GUI shows it directly
 * in the status line or a dialog, never with a stack trace.
 */
public class RegistrationException extends SitogetherException {

    /**
     * Creates the exception with a readable, user-facing message.
     *
     * @param message the message shown directly to the user
     */
    public RegistrationException(String message) {
        super(message);
    }
}

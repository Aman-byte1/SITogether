package com.sitogether.exception;

/**
 * The parent of all custom SITogether exceptions.
 *
 * <p>Having one parent class lets the GUI catch every SITogether
 * problem with a single catch block when needed, while the individual
 * subclasses let each caller react to the specific problem: a
 * registration rule ({@link com.sitogether.exception.RegistrationException}),
 * a missing event ({@link com.sitogether.exception.EventNotFoundException}),
 * a room conflict ({@link com.sitogether.exception.RoomConflictException})
 * or a database failure ({@link com.sitogether.exception.DatabaseException}).
 *
 * <p>Like its subclasses this exception is unchecked, so methods do not
 * need to declare it and the messages can travel to the user interface
 * unchanged.
 */
public class SitogetherException extends RuntimeException {

    /**
     * Creates the exception with a readable, user-facing message.
     *
     * @param message the message shown to the user or written to the log
     */
    public SitogetherException(String message) {
        super(message);
    }

    /**
     * Creates the exception with a message and the original cause, so a
     * technical problem (for example an {@link java.sql.SQLException})
     * stays visible for debugging.
     *
     * @param message the message shown to the user or written to the log
     * @param cause the original low-level exception
     */
    public SitogetherException(String message, Throwable cause) {
        super(message, cause);
    }
}

package com.sitogether.exception;

/**
 * Thrown when an SQLite operation fails: opening the database file,
 * reading a table or writing a change.
 *
 * <p>Every DAO wraps its {@link java.sql.SQLException} into this
 * exception, so the rest of the application never works with
 * {@code java.sql} classes directly and the GUI can show one clear,
 * readable error message. The original exception stays available as the
 * cause for debugging.
 */
public class DatabaseException extends SitogetherException {

    /**
     * Creates the exception with a message describing the failed operation.
     *
     * @param message the message shown to the user
     */
    public DatabaseException(String message) {
        super(message);
    }

    /**
     * Creates the exception with a message and the wrapped SQL exception.
     *
     * @param message the message shown to the user
     * @param cause the original {@link java.sql.SQLException} or another low-level cause
     */
    public DatabaseException(String message, Throwable cause) {
        super(message, cause);
    }
}

package com.sitogether.exception;

// Thrown when an SQLite operation fails (opening the file, reading a
// table, writing a change). Every DAO wraps its SQLException into this
// exception, so the rest of the application never works with java.sql
// classes directly and the GUI can show one clear, readable error message.
public class DatabaseException extends SitogetherException {

    public DatabaseException(String message) {
        super(message);
    }

    public DatabaseException(String message, Throwable cause) {
        super(message, cause);
    }
}

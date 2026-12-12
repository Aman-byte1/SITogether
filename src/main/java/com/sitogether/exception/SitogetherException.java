package com.sitogether.exception;

// Parent of all custom SITogether exceptions.
//
// Having one parent class lets the GUI catch every SITogether problem with
// a single catch block when needed, while the individual subclasses below
// let each caller react to the specific problem (registration rule, missing
// event, room conflict, database failure).
public class SitogetherException extends RuntimeException {

    public SitogetherException(String message) {
        super(message);
    }

    public SitogetherException(String message, Throwable cause) {
        super(message, cause);
    }
}

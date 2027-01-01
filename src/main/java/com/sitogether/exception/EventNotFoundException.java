package com.sitogether.exception;

/**
 * Thrown when an operation refers to an event ID that does not exist in
 * the SITogether data, for example registering for {@code "E99"} when
 * only {@code E1}-{@code E4} are published.
 *
 * <p>Thrown by {@link com.sitogether.service.EventManager#requireEvent}
 * wherever an operation cannot continue without the event, so a wrong
 * ID produces one clear error message instead of a {@link
 * java.lang.NullPointerException} later.
 */
public class EventNotFoundException extends SitogetherException {

    /**
     * Creates the exception with a message naming the unknown event ID.
     *
     * @param message the message shown to the user
     */
    public EventNotFoundException(String message) {
        super(message);
    }
}

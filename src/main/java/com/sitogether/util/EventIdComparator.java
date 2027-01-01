package com.sitogether.util;

import com.sitogether.model.Event;

import java.util.Comparator;

/**
 * Defines one consistent, natural ordering for event IDs.
 *
 * <p>Event IDs are strings like {@code "E1"}, {@code "E2"}, ...
 * {@code "E10"}. A plain string comparison would put {@code "E10"}
 * before {@code "E2"} (because the character {@code '1'} is smaller
 * than {@code '2'}), so the ordering would not match the natural
 * {@code E1, E2, E3, ...} order. This comparator compares the numeric
 * part after the {@code "E"} prefix as a number; if an ID does not
 * follow the {@code E + number} pattern, both IDs fall back to a normal
 * case-insensitive string comparison so nothing crashes.
 *
 * <p>Binary search only works when sort order and search order use the
 * SAME comparator, so callers must sort with this class before
 * searching (see {@link CollectionSearchUtil}).
 */
public class EventIdComparator implements Comparator<Event> {

    /**
     * Creates the comparator. All state comes from the compared events,
     * so the comparator itself is stateless.
     */
    public EventIdComparator() {
    }

    /**
     * Compares two events by the number after their {@code "E"} prefix
     * ({@code "E12"} {@code <} {@code "E2"} like in the natural ID
     * order), falling back to a case-insensitive string comparison for
     * IDs without a numeric part.
     *
     * @param first the first event to compare
     * @param second the second event to compare
     * @return a negative number, zero or a positive number as the first
     *         event sorts before, equal to or after the second event
     */
    @Override
    public int compare(Event first, Event second) {
        Integer firstNumber = numberPart(first.getEventId());
        Integer secondNumber = numberPart(second.getEventId());

        if (firstNumber != null && secondNumber != null) {
            return Integer.compare(firstNumber, secondNumber);
        }
        return first.getEventId().compareToIgnoreCase(second.getEventId());
    }

    // Reads the number after the "E" prefix ("E12" -> 12),
    // or null when the ID has a different shape.
    private Integer numberPart(String eventId) {
        if (eventId == null || eventId.length() < 2
                || Character.toUpperCase(eventId.charAt(0)) != 'E') {
            return null;
        }
        try {
            return Integer.valueOf(eventId.substring(1));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}

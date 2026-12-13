package com.sitogether.util;

import com.sitogether.model.Event;

import java.util.Comparator;

// EventIdComparator defines ONE consistent ordering for event IDs.
//
// Event IDs are strings like "E1", "E2", ... "E10". A plain string
// comparison would put "E10" before "E2" (because the character '1' is
// smaller than '2'), so the ordering would NOT match the natural
// E1, E2, E3... order.
//
// Binary search only works when sort order and search order are the SAME
// comparator, so both the tests and any caller must sort with this class
// before searching (see CollectionSearchUtil.binarySearch*).
//
// The comparator handles EVERY ID shape with one fixed rule, so the order
// is a real total order (transitive) even for malformed and mixed IDs:
//
// 1. IDs that are exactly 'E'/'e' + digits form the numeric group and are
//    ordered by their number (E2 before E10). If two numeric IDs have the
//    same number ("E7" and "E007"), the shorter/case-equal text decides.
// 2. Every other ID ("E1z", "E-5", "X5", "E", "", an ID too long for int
//    ...) forms the text group and is ordered like normal text
//    (case-insensitive). Numeric IDs always sort before text IDs.
// 3. A null ID sorts last.
//
// The earlier fallback ("compare as numbers when both look numeric,
// otherwise compare as text") was NOT transitive for mixed lists:
// E9 < E10 (numeric) and E10 < E1z (text), but E9 > E1z (text). Sorting
// such a list left it in an order binary search could not trust. The
// fixed group rule above removes that inconsistency.
public class EventIdComparator implements Comparator<Event> {

    @Override
    public int compare(Event first, Event second) {
        String firstId = first.getEventId();
        String secondId = second.getEventId();

        // Rule 3: null IDs sort last, deterministically (two nulls are equal).
        if (firstId == null && secondId == null) return 0;
        if (firstId == null) return 1;
        if (secondId == null) return -1;

        Integer firstNumber = numericSuffix(firstId);
        Integer secondNumber = numericSuffix(secondId);

        // Rule 1: both numeric -> the numbers decide.
        if (firstNumber != null && secondNumber != null) {
            int byNumber = Integer.compare(firstNumber, secondNumber);
            if (byNumber != 0) return byNumber;
            return textOrder(firstId, secondId);   // "E7" vs "E007"
        }
        // Rule 2: numeric IDs come before every text ID.
        if (firstNumber != null) return -1;
        if (secondNumber != null) return 1;
        // Rule 2: both text IDs -> normal, case-insensitive text order.
        return textOrder(firstId, secondId);
    }

    // Case-insensitive text order; when two IDs differ only in upper/lower
    // case ("abc" / "ABC"), the exact characters decide, so different IDs
    // never compare as equal.
    private static int textOrder(String firstId, String secondId) {
        int caseInsensitive = firstId.compareToIgnoreCase(secondId);
        if (caseInsensitive != 0) return caseInsensitive;
        return firstId.compareTo(secondId);
    }

    // Returns the number after the "E" prefix ("E12" -> 12), or null when
    // the ID does not consist of exactly 'E'/'e' followed by digits.
    private static Integer numericSuffix(String eventId) {
        if (eventId == null || eventId.length() < 2
                || Character.toUpperCase(eventId.charAt(0)) != 'E') {
            return null;
        }
        for (int i = 1; i < eventId.length(); i++) {
            char c = eventId.charAt(i);
            if (c < '0' || c > '9') {
                return null;   // any non-digit (including '-') -> text group
            }
        }
        try {
            return Integer.valueOf(eventId.substring(1));
        } catch (NumberFormatException tooBigForInt) {
            return null;       // digits but too long for int -> text group
        }
    }
}

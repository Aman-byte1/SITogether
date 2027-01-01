package com.sitogether.util;

import com.sitogether.model.Event;
import com.sitogether.model.Participant;
import com.sitogether.model.Room;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * SITogether's reusable sorting toolbox.
 *
 * <p>Two kinds of methods live here, and the difference matters for the
 * course:
 * <ol>
 *   <li>{@link #insertionSort(List, Comparator)} - the sorting algorithm
 *       implemented by hand. It is used by {@link
 *       com.sitogether.service.RoomManager#recommendRooms} to order the
 *       suggested rooms from the smallest to the largest capacity. It is
 *       kept visible in the source code (instead of hiding it behind
 *       {@code Collections.sort}) because it is the learning
 *       demonstration.</li>
 *   <li>The named helpers {@link #eventsSortedByDate(List)} and
 *       {@link #participantsSortedByName(List)} - ordinary production
 *       sorting with Java's built-in {@link List#sort(Comparator)} plus a
 *       {@link Comparator}, the tool of choice for real work.</li>
 * </ol>
 *
 * <p>The named helpers sort a copy and return it; {@code insertionSort}
 * sorts the given list in place. All methods work with
 * {@code Comparator<T>} so the caller decides the ordering.
 */
public final class CollectionSortUtil {

    private CollectionSortUtil() {
        // no objects of this class; all methods are static
    }

    // ---------- the explicitly implemented algorithm ----------

    /**
     * Insertion sort, implemented by hand, sorting the given list in place.
     *
     * <p>The list is walked from left to right; each element is taken
     * out ("key") and shifted back until it sits at the right place
     * between the already sorted elements on its left - like sorting
     * playing cards in your hand. Using {@code >} (not {@code >=}) in
     * the while loop makes the sort <em>stable</em>: elements that
     * compare equal keep their original relative order, which is what
     * the room recommendations rely on (rooms with equal capacity stay
     * in campus order).
     *
     * @param <T> the element type of the list
     * @param items the list sorted in place, may be empty
     * @param comparator the comparator deciding the order
     */
    public static <T> void insertionSort(List<T> items, Comparator<T> comparator) {
        for (int i = 1; i < items.size(); i++) {
            T key = items.get(i);
            int j = i - 1;
            // Shift every bigger element one position to the right.
            while (j >= 0 && comparator.compare(items.get(j), key) > 0) {
                items.set(j + 1, items.get(j));
                j--;
            }
            items.set(j + 1, key);
        }
    }

    /**
     * Returns a copy of the given rooms sorted from the smallest to the
     * largest capacity - the ordering used for the room
     * recommendations.
     *
     * @param rooms the rooms to sort; the input list itself is not changed
     * @return a new list sorted by ascending capacity
     */
    public static List<Room> roomsSortedByCapacity(List<Room> rooms) {
        List<Room> sorted = new ArrayList<>(rooms);
        insertionSort(sorted, Comparator.comparingInt(Room::getCapacity));
        return sorted;
    }

    // ---------- production sorting (built-in sort + Comparator) ----------

    /**
     * Returns a copy of the given events sorted by date, then by start
     * time, so an "Upcoming events" list shows the nearest event first.
     *
     * @param events the events to sort; the input list itself is not changed
     * @return a new list sorted by date and start time
     */
    public static List<Event> eventsSortedByDate(List<Event> events) {
        List<Event> sorted = new ArrayList<>(events);
        sorted.sort(Comparator.comparing(Event::getDate)
                .thenComparing(Event::getStartTime));
        return sorted;
    }

    /**
     * Returns a copy of the given participants sorted alphabetically by
     * full name (case-insensitive, so {@code "abel"} and {@code "Abel"}
     * stand next to each other).
     *
     * <p>Works for students, staff and any other {@link Participant}
     * subclass.
     *
     * @param <P> the concrete participant type of the list
     * @param participants the participants to sort; the input list itself is not changed
     * @return a new list sorted alphabetically by name
     */
    public static <P extends Participant> List<P> participantsSortedByName(List<P> participants) {
        List<P> sorted = new ArrayList<>(participants);
        sorted.sort(Comparator.comparing(P::getFullName, String.CASE_INSENSITIVE_ORDER));
        return sorted;
    }
}

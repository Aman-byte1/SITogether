package com.sitogether.util;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/**
 * SITogether's reusable generic search toolbox.
 *
 * <p>The methods work on {@code List<T>} for any type {@code T}
 * (events, students, staff, rooms, registrations...), so the same
 * search code is written only once and the compiler still guarantees
 * type safety: a {@code Predicate<Event>} can never accidentally be
 * applied to a list of students.
 *
 * <p>Contents:
 * <ul>
 *   <li>{@link #findFirst(List, Predicate)} and {@link #findAll(List,
 *       Predicate)}: generic linear searches used by the {@link
 *       com.sitogether.service.EventManager} (student lookup, staff
 *       lookup, title search, registration lookup).</li>
 *   <li>{@link #binarySearchIterative} and {@link
 *       #binarySearchRecursive}: exact-match searches for a
 *       <em>sorted</em> list, demonstrated with event IDs. The
 *       recursive version is the recursion learning example: base case,
 *       recursive case and the shrinking low/high boundaries are all
 *       visible in the code.</li>
 * </ul>
 */
public final class CollectionSearchUtil {

    private CollectionSearchUtil() {
        // no objects of this class; all methods are static
    }

    // ---------- generic linear search ----------

    /**
     * Returns the first element of the list that matches the condition.
     *
     * <p>This is a linear search: it checks one element after another.
     *
     * @param <T> the element type of the list
     * @param items the list to search
     * @param condition the condition an element must match
     * @return the first matching element, or {@code null} when no
     *         element matches (or the list is empty)
     */
    public static <T> T findFirst(List<T> items, Predicate<T> condition) {
        for (T item : items) {
            if (condition.test(item)) {
                return item;
            }
        }
        return null;
    }

    /**
     * Returns every element that matches the condition, as a new list.
     *
     * <p>Used for the partial-title event search: {@code "java"} finds
     * {@code "Java Programming Workshop"}. The order of the input list
     * is kept.
     *
     * @param <T> the element type of the list
     * @param items the list to search
     * @param condition the condition an element must match
     * @return a new list with all matching elements (empty when nothing matches)
     */
    public static <T> List<T> findAll(List<T> items, Predicate<T> condition) {
        List<T> matches = new ArrayList<>();
        for (T item : items) {
            if (condition.test(item)) {
                matches.add(item);
            }
        }
        return matches;
    }

    // ---------- binary search (exact match in a SORTED list) ----------

    /**
     * Iterative binary search for the exact position of a key.
     *
     * <p>The list must already be sorted with the <em>same</em>
     * comparator that is passed here, otherwise the result is
     * meaningless.
     *
     * @param <T> the element type of the list
     * @param sortedItems the list searched, sorted with {@code comparator}
     * @param key the element to find (compared by the comparator, not by equality)
     * @param comparator the comparator defining the sort order of the list
     * @return the index of the key inside the sorted list, or {@code -1}
     *         when the key is not present
     */
    public static <T> int binarySearchIterative(List<T> sortedItems, T key,
                                                Comparator<T> comparator) {
        int low = 0;
        int high = sortedItems.size() - 1;

        while (low <= high) {
            int middle = (low + high) / 2;
            int comparison = comparator.compare(sortedItems.get(middle), key);

            if (comparison == 0) {
                return middle;          // found it
            }
            if (comparison < 0) {
                low = middle + 1;       // key is in the right half
            } else {
                high = middle - 1;      // key is in the left half
            }
        }
        return -1;                      // list empty or key not found
    }

    /**
     * Recursive binary search - the recursion learning example.
     *
     * <p>Base case: the search range is empty ({@code low > high}) or
     * the list has no elements, so the key cannot be in the list and
     * {@code -1} is returned. Recursive case: the middle element is
     * compared with the key and this method calls itself with only the
     * left half or the right half, so every call halves the range.
     *
     * <p>As with the iterative version, the list must already be sorted
     * with the same comparator.
     *
     * @param <T> the element type of the list
     * @param sortedItems the list searched, sorted with {@code comparator}
     * @param key the element to find
     * @param comparator the comparator defining the sort order of the list
     * @return the index of the key inside the sorted list, or {@code -1}
     *         when the key is not present
     */
    public static <T> int binarySearchRecursive(List<T> sortedItems, T key,
                                                Comparator<T> comparator) {
        return binarySearchRecursive(sortedItems, key, comparator, 0,
                sortedItems.size() - 1);
    }

    // One recursive step: search only between the indexes low and high.
    private static <T> int binarySearchRecursive(List<T> sortedItems, T key,
                                                 Comparator<T> comparator,
                                                 int low, int high) {
        if (sortedItems.isEmpty() || low > high) {
            return -1;                  // base case: nothing left to search
        }

        int middle = (low + high) / 2;
        int comparison = comparator.compare(sortedItems.get(middle), key);

        if (comparison == 0) {
            return middle;              // base case: found the key
        }
        if (comparison < 0) {
            // recursive case: the key can only be in the right half
            return binarySearchRecursive(sortedItems, key, comparator,
                    middle + 1, high);
        }
        // recursive case: the key can only be in the left half
        return binarySearchRecursive(sortedItems, key, comparator,
                low, middle - 1);
    }
}

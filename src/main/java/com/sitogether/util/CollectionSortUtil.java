package com.sitogether.util;

import com.sitogether.model.Event;
import com.sitogether.model.Participant;
import com.sitogether.model.Room;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

// CollectionSortUtil is SITogether's reusable sorting toolbox.
//
// Two kinds of methods live here, and the difference matters for our
// course:
//
// 1. insertionSort(...) - the sorting ALGORITHM we implemented ourselves.
//    It is used by RoomManager.recommendRooms() to order the suggested
//    rooms from the smallest to the largest capacity. We keep it visible
//    in the source code (instead of hiding it behind Collections.sort)
//    because it is our learning demonstration.
//
// 2. The named helpers sortEventsByDate(...) and
//    sortParticipantsAlphabetically(...) - ordinary production sorting.
//    They deliberately use Java's built-in List.sort with a Comparator,
//    which is the tool we would choose in real work. The JAVA_CONCEPTS.md
//    document explains this distinction.
//
// All methods either sort a copy and return it (the named helpers) or
// sort the given list in place (insertionSort), and every method works
// with Comparator<T> so the caller decides the ordering.
public final class CollectionSortUtil {

    private CollectionSortUtil() {
        // no objects of this class; all methods are static
    }

    // ---------- the explicitly implemented algorithm ----------

    // Insertion sort, implemented by hand.
    //
    // How it works: the list is walked from left to right. Each element is
    // taken out ("key") and shifted back until it sits at the right place
    // between the already sorted elements on its left - like sorting
    // playing cards in your hand.
    //
    // The comparator decides the order. Using ">" (not ">=") in the while
    // loop makes the sort STABLE: elements that compare equal keep their
    // original relative order - which is exactly what RoomManager relies
    // on, because rooms with the same capacity stay in campus order.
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

    // Sorts a copy of the given rooms from the smallest to the largest
    // capacity (the ordering used for room recommendations). The input
    // list itself is not changed.
    public static List<Room> roomsSortedByCapacity(List<Room> rooms) {
        List<Room> sorted = new ArrayList<>(rooms);
        insertionSort(sorted, Comparator.comparingInt(Room::getCapacity));
        return sorted;
    }

    // ---------- production sorting (built-in sort + Comparator) ----------

    // Sorts events by date, then by start time, so an "Upcoming events"
    // list shows the nearest event first. Returns a new sorted list and
    // leaves the input list untouched.
    public static List<Event> eventsSortedByDate(List<Event> events) {
        List<Event> sorted = new ArrayList<>(events);
        sorted.sort(Comparator.comparing(Event::getDate)
                .thenComparing(Event::getStartTime));
        return sorted;
    }

    // Sorts participants alphabetically by full name (case-insensitive,
    // so "abel" and "Abel" stand next to each other). Works for students,
    // staff and any other Participant subclass. Returns a new sorted list.
    public static <P extends Participant> List<P> participantsSortedByName(List<P> participants) {
        List<P> sorted = new ArrayList<>(participants);
        sorted.sort(Comparator.comparing(P::getFullName, String.CASE_INSENSITIVE_ORDER));
        return sorted;
    }
}

package com.sitogether.service;

import com.sitogether.enums.EventPriority;
import com.sitogether.enums.EventStatus;
import com.sitogether.model.Event;
import com.sitogether.model.Room;
import com.sitogether.util.CollectionSortUtil;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Helps the coordinator find a schedule for an event, including
 * multi-room arrangements and alternative times (professor's comment 2:
 * "a large event needs 200 seats but both lecture halls are occupied -
 * how does the system handle that?").
 *
 * <p>It builds on the {@link RoomManager}: the RoomManager still owns
 * the basic availability rules and the sorted single-room
 * recommendations, this class combines them into complete, reviewable
 * proposals.
 *
 * <p>Rules:
 * <ul>
 *   <li>an existing booking is never moved or cancelled automatically;
 *       a conflict is only REPORTED to the coordinator (with the
 *       priority of the blocking event, so a high-priority event shows
 *       whom to ask),</li>
 *   <li>a multi-room arrangement is only proposed when no single room
 *       fits, and the coordinator must review and approve it before it
 *       is saved,</li>
 *   <li>the event priority influences how far into the future
 *       alternative dates are searched (HIGH and CRITICAL events
 *       search further).</li>
 * </ul>
 */
public class SchedulingManager {

    /**
     * The maximum number of rooms in one multi-room arrangement:
     * splitting one audience across more than five rooms is not
     * operationally reasonable, so such arrangements are not suggested.
     */
    public static final int MAX_MULTI_ROOMS = 5;

    // The campus scheduling day used when searching alternative time slots.
    private static final LocalTime EARLIEST_START = LocalTime.of(7, 0);
    private static final LocalTime LATEST_END = LocalTime.of(22, 0);
    private static final int SLOT_STEP_MINUTES = 30;

    // How many alternative slots are suggested (same day / other days).
    private static final int MAX_SAME_DAY_ALTERNATIVES = 3;
    private static final int MAX_OTHER_DAY_ALTERNATIVES = 2;

    private final List<Room> rooms;
    private final List<Event> events;
    private final RoomManager roomManager;

    /**
     * Creates a scheduling manager working on the given room and event
     * lists; it uses its own {@link RoomManager} built on the same
     * lists.
     *
     * @param rooms the campus rooms used for the proposals
     * @param events the events whose bookings block their rooms
     */
    public SchedulingManager(List<Room> rooms, List<Event> events) {
        this.rooms = rooms;
        this.events = events;
        this.roomManager = new RoomManager(rooms, events);
    }

    /**
     * Returns the plain single-room recommendation, smallest suitable
     * room first. This is the list the "Find available rooms" button
     * always shows; {@link #planSchedule} adds the extra options.
     *
     * @param date the requested date
     * @param start the requested start time
     * @param end the requested end time
     * @param expectedParticipants the number of seats needed
     * @param eventToIgnore the event being updated (its own booking is
     *                      not a conflict), or {@code null} for a new event
     * @return the free and big-enough rooms, sorted by ascending capacity
     */
    public List<Room> recommendRooms(LocalDate date, LocalTime start, LocalTime end,
                                     int expectedParticipants, Event eventToIgnore) {
        return roomManager.recommendRooms(date, start, end, expectedParticipants, eventToIgnore);
    }

    /**
     * Builds the full schedule proposal for one requested event slot.
     *
     * <p>The plan contains the free single rooms, a multi-room
     * arrangement (only when no single room fits), alternative time
     * slots (within a priority-dependent search window) and the
     * conflicts that block the big rooms. Nothing in the plan changes
     * any existing booking - it is a suggestion the coordinator reviews.
     *
     * @param date the requested date
     * @param start the requested start time
     * @param end the requested end time
     * @param expectedParticipants the number of seats needed
     * @param eventToIgnore the event being updated (its own bookings
     *                      are not conflicts), or {@code null} for a new event
     * @param priority the priority of the planned event ({@code null}
     *                 is treated as NORMAL)
     * @return the complete, reviewable schedule proposal
     */
    public SchedulePlan planSchedule(LocalDate date, LocalTime start, LocalTime end,
                                     int expectedParticipants, Event eventToIgnore,
                                     EventPriority priority) {
        SchedulePlan plan = new SchedulePlan(date, start, end, expectedParticipants,
                priority == null ? EventPriority.NORMAL : priority);

        // 1. Single rooms that fit completely.
        plan.availableSingleRooms = roomManager.recommendRooms(
                date, start, end, expectedParticipants, eventToIgnore);

        // 2. Why the big rooms do not work: report every room that is big
        //    enough but booked, together with the blocking event.
        plan.conflicts = findConflicts(date, start, end, expectedParticipants, eventToIgnore);

        // 3. Multi-room arrangement - only relevant when no single room
        //    can hold all participants (otherwise it just splits people
        //    unnecessarily).
        if (plan.availableSingleRooms.isEmpty()) {
            plan.multiRoomArrangement = findMultiRoomArrangement(
                    date, start, end, expectedParticipants, eventToIgnore);
            for (Room room : plan.multiRoomArrangement) {
                plan.multiRoomTotalCapacity += room.getCapacity();
            }
        }

        // 4. Alternative times: same day first, then following days for
        //    high-priority events.
        plan.alternativeSlots = findAlternativeSlots(date, start, end,
                expectedParticipants, eventToIgnore, plan.priority);
        return plan;
    }

    // ---------- multi-room arrangements ----------

    /**
     * Combines the free rooms into an arrangement that fits all
     * participants.
     *
     * <p>Greedy strategy: take the largest free rooms first so the
     * audience is split across as few rooms as possible, and stop as
     * soon as the combined capacity is enough. Returns an empty list
     * when even the free rooms together cannot reach the needed
     * capacity, or when more than {@link #MAX_MULTI_ROOMS} rooms would
     * be needed (splitting one audience across more rooms is not
     * operationally reasonable).
     *
     * @param date the requested date
     * @param start the requested start time
     * @param end the requested end time
     * @param expectedParticipants the number of seats needed
     * @param eventToIgnore the event being updated (its own bookings
     *                      are not conflicts), or {@code null} for a new event
     * @return the proposed arrangement (largest room first), or an
     *         empty list when no sensible arrangement exists
     */
    public List<Room> findMultiRoomArrangement(LocalDate date, LocalTime start,
                                               LocalTime end, int expectedParticipants,
                                               Event eventToIgnore) {
        List<Room> freeRooms = new ArrayList<>();
        for (Room room : rooms) {
            if (roomManager.isAvailable(room, date, start, end, eventToIgnore)) {
                freeRooms.add(room);
            }
        }
        // Largest rooms first: fewer rooms, fewer room changes for the audience.
        CollectionSortUtil.insertionSort(freeRooms,
                (first, second) -> Integer.compare(second.getCapacity(), first.getCapacity()));

        List<Room> arrangement = new ArrayList<>();
        int totalCapacity = 0;
        for (Room room : freeRooms) {
            if (totalCapacity >= expectedParticipants) break;
            if (arrangement.size() >= MAX_MULTI_ROOMS) break;
            arrangement.add(room);
            totalCapacity += room.getCapacity();
        }
        if (totalCapacity >= expectedParticipants && arrangement.size() >= 2) {
            return arrangement;
        }
        // Not enough capacity or a single room would have been enough:
        // no sensible multi-room arrangement exists.
        return new ArrayList<>();
    }

    // ---------- conflicts and alternatives ----------

    /**
     * Reports every room that is big enough for the expected
     * participants but is booked at the requested time.
     *
     * <p>The coordinator sees WHY the request cannot be accommodated
     * directly and whom the blocking event belongs to (with its
     * priority). Nothing is changed or moved.
     *
     * @param date the requested date
     * @param start the requested start time
     * @param end the requested end time
     * @param expectedParticipants the number of seats needed
     * @param eventToIgnore the event being updated (its own bookings
     *                      are not conflicts), or {@code null} for a new event
     * @return one {@link BookingConflict} per blocked big room; empty
     *         when all big rooms are free
     */
    public List<BookingConflict> findConflicts(LocalDate date, LocalTime start,
                                               LocalTime end, int expectedParticipants,
                                               Event eventToIgnore) {
        List<BookingConflict> conflicts = new ArrayList<>();
        for (Room room : rooms) {
            if (room.getCapacity() < expectedParticipants) continue;
            if (roomManager.isAvailable(room, date, start, end, eventToIgnore)) continue;
            Event blockingEvent = findBlockingEvent(room, date, start, end, eventToIgnore);
            if (blockingEvent != null) {
                conflicts.add(new BookingConflict(room, blockingEvent));
            }
        }
        return conflicts;
    }

    /**
     * Finds the upcoming event that blocks the room at the requested
     * time.
     *
     * @param room the blocked room
     * @param date the requested date
     * @param start the requested start time
     * @param end the requested end time
     * @param eventToIgnore the event being updated, or {@code null}
     * @return the first overlapping upcoming event using the room, or
     *         {@code null} when no upcoming event blocks the room
     */
    private Event findBlockingEvent(Room room, LocalDate date, LocalTime start,
                                    LocalTime end, Event eventToIgnore) {
        for (Event event : events) {
            if (eventToIgnore != null
                    && event.getEventId().equalsIgnoreCase(eventToIgnore.getEventId())) {
                continue;
            }
            if (event.getStatus() != EventStatus.UPCOMING) continue;
            if (!event.getDate().equals(date)) continue;
            boolean usesRoom = false;
            for (Room eventRoom : event.getRooms()) {
                if (eventRoom.getRoomName().equals(room.getRoomName())) {
                    usesRoom = true;
                    break;
                }
            }
            if (!usesRoom) continue;
            boolean overlaps = start.isBefore(event.getEndTime())
                    && event.getStartTime().isBefore(end);
            if (overlaps) return event;
        }
        return null;
    }

    /**
     * Searches alternative time slots where a suitable room is free.
     *
     * <p>Up to three earlier or later slots on the same day are found
     * on a 30-minute grid. For HIGH priority up to 3 extra days and for
     * CRITICAL up to 7 extra days, the requested time of day is also
     * checked on each following day. LOW and NORMAL events are only
     * searched on the requested day - a higher priority widens the
     * search but never touches existing bookings.
     *
     * @param date the requested date
     * @param start the requested start time (must be before {@code end})
     * @param end the requested end time
     * @param expectedParticipants the number of seats needed
     * @param eventToIgnore the event being updated (its own bookings
     *                      are not conflicts), or {@code null} for a new event
     * @param priority the priority of the planned event
     * @return the found alternative slots, at most five; empty when
     *         nothing was found in the search window
     */
    public List<TimeSlot> findAlternativeSlots(LocalDate date, LocalTime start,
                                               LocalTime end, int expectedParticipants,
                                               Event eventToIgnore, EventPriority priority) {
        List<TimeSlot> alternatives = new ArrayList<>();
        if (!end.isAfter(start)) {
            return alternatives; // invalid or empty duration: nothing to search for
        }
        long durationMinutes = java.time.Duration.between(start, end).toMinutes();

        // Same-day alternatives on a 30 minute grid between 07:00 and 22:00.
        LocalTime candidate = EARLIEST_START;
        while (!candidate.plusMinutes(durationMinutes).isAfter(LATEST_END)
                && alternatives.size() < MAX_SAME_DAY_ALTERNATIVES) {
            LocalTime candidateEnd = candidate.plusMinutes(durationMinutes);
            boolean overlapsRequested = candidate.isBefore(end) && start.isBefore(candidateEnd);
            if (!overlapsRequested) {
                List<Room> freeRooms = roomManager.recommendRooms(
                        date, candidate, candidateEnd, expectedParticipants, eventToIgnore);
                if (!freeRooms.isEmpty()) {
                    alternatives.add(new TimeSlot(date, candidate, candidateEnd, freeRooms.get(0)));
                }
            }
            candidate = candidate.plusMinutes(SLOT_STEP_MINUTES);
        }

        // Following days for high-priority events (requested time of day).
        int extraDays = alternativeSearchDays(priority);
        for (int day = 1; day <= extraDays && alternatives.size() < MAX_SAME_DAY_ALTERNATIVES
                + MAX_OTHER_DAY_ALTERNATIVES; day++) {
            LocalDate otherDay = date.plusDays(day);
            List<Room> freeRooms = roomManager.recommendRooms(
                    otherDay, start, end, expectedParticipants, eventToIgnore);
            if (!freeRooms.isEmpty()) {
                alternatives.add(new TimeSlot(otherDay, start, end, freeRooms.get(0)));
            }
        }
        return alternatives;
    }

    /**
     * The priority decides how many following days are searched for a
     * free slot. The business rule lives here (in the service layer),
     * not in the enum.
     *
     * @param priority the priority of the planned event
     * @return 3 for HIGH, 7 for CRITICAL, 0 otherwise
     */
    private int alternativeSearchDays(EventPriority priority) {
        switch (priority) {
            case HIGH: return 3;
            case CRITICAL: return 7;
            default: return 0;
        }
    }

    // ---------- proposal objects ----------

    /**
     * One alternative time slot: the same duration on another time or
     * day, with the smallest room that is free then.
     */
    public static class TimeSlot {
        private final LocalDate date;
        private final LocalTime start;
        private final LocalTime end;
        private final Room room;

        /**
         * Creates an alternative time slot.
         *
         * @param date the alternative date
         * @param start the start time of the slot
         * @param end the end time of the slot
         * @param room the smallest room that is free in this slot
         */
        public TimeSlot(LocalDate date, LocalTime start, LocalTime end, Room room) {
            this.date = date;
            this.start = start;
            this.end = end;
            this.room = room;
        }

        /**
         * Returns the date of the alternative slot.
         *
         * @return the alternative date
         */
        public LocalDate getDate() { return date; }

        /**
         * Returns the start time of the alternative slot.
         *
         * @return the start time
         */
        public LocalTime getStart() { return start; }

        /**
         * Returns the end time of the alternative slot.
         *
         * @return the end time
         */
        public LocalTime getEnd() { return end; }

        /**
         * Returns the room that is free in this slot.
         *
         * @return the free room
         */
        public Room getRoom() { return room; }

        /**
         * Returns a readable text for the suggestion list of the event
         * form, for example {@code "Move to 2027-01-02 09:00-11:00 in
         * Lecture Hall 1 (capacity 500)"}.
         *
         * @return the slot described in one line
         */
        public String describe() {
            return "Move to " + date + " " + start + "-" + end
                    + " in " + room.getRoomName() + " (capacity " + room.getCapacity() + ")";
        }
    }

    /**
     * One blocking booking: the room is big enough but an upcoming
     * event uses it at the requested time. Only reported, never moved.
     */
    public static class BookingConflict {
        private final Room room;
        private final Event event;

        /**
         * Creates a booking conflict record.
         *
         * @param room the room that is booked at the requested time
         * @param event the upcoming event that blocks the room
         */
        public BookingConflict(Room room, Event event) {
            this.room = room;
            this.event = event;
        }

        /**
         * Returns the room that is booked at the requested time.
         *
         * @return the blocked room
         */
        public Room getRoom() { return room; }

        /**
         * Returns the upcoming event that blocks the room.
         *
         * @return the blocking event
         */
        public Event getEvent() { return event; }

        /**
         * Returns a readable text for the scheduling explanation,
         * including the priority of the existing event, so the
         * coordinator can decide whether it is realistic to ask that
         * organizer to reschedule.
         *
         * @return the conflict described in one line
         */
        public String describe() {
            return room.getRoomName() + " (" + room.getCapacity() + " seats) is booked by "
                    + event.getEventId() + " \"" + event.getTitle() + "\" ("
                    + event.getPriority().getDisplayName() + " priority) at that time";
        }
    }

    /**
     * The complete, reviewable answer of the {@link SchedulingManager}
     * for one requested slot. The coordinator form shows every part of
     * it before anything is saved, so the coordinator can approve or
     * reject each option.
     */
    public static class SchedulePlan {
        private final LocalDate requestedDate;
        private final LocalTime requestedStart;
        private final LocalTime requestedEnd;
        private final int expectedParticipants;
        private final EventPriority priority;

        private List<Room> availableSingleRooms = new ArrayList<>();
        private List<Room> multiRoomArrangement = new ArrayList<>();
        private int multiRoomTotalCapacity = 0;
        private List<TimeSlot> alternativeSlots = new ArrayList<>();
        private List<BookingConflict> conflicts = new ArrayList<>();

        /**
         * Creates a plan for one requested slot (built by {@link
         * SchedulingManager#planSchedule}).
         *
         * @param requestedDate the requested date
         * @param requestedStart the requested start time
         * @param requestedEnd the requested end time
         * @param expectedParticipants the requested number of seats
         * @param priority the priority of the planned event
         */
        SchedulePlan(LocalDate requestedDate, LocalTime requestedStart, LocalTime requestedEnd,
                     int expectedParticipants, EventPriority priority) {
            this.requestedDate = requestedDate;
            this.requestedStart = requestedStart;
            this.requestedEnd = requestedEnd;
            this.expectedParticipants = expectedParticipants;
            this.priority = priority;
        }

        /**
         * Returns the requested date of the plan.
         *
         * @return the requested date
         */
        public LocalDate getRequestedDate() { return requestedDate; }

        /**
         * Returns the requested start time of the plan.
         *
         * @return the requested start time
         */
        public LocalTime getRequestedStart() { return requestedStart; }

        /**
         * Returns the requested end time of the plan.
         *
         * @return the requested end time
         */
        public LocalTime getRequestedEnd() { return requestedEnd; }

        /**
         * Returns the number of seats the plan was built for.
         *
         * @return the expected participants
         */
        public int getExpectedParticipants() { return expectedParticipants; }

        /**
         * Returns the priority the plan was built for.
         *
         * @return the event priority, never {@code null}
         */
        public EventPriority getPriority() { return priority; }

        /**
         * Returns the single rooms that fit completely and are free at
         * the requested time.
         *
         * @return the free single rooms, sorted smallest capacity first
         */
        public List<Room> getAvailableSingleRooms() { return availableSingleRooms; }

        /**
         * Returns the proposed multi-room arrangement (largest room
         * first). Empty when a single room fits or no arrangement is
         * possible.
         *
         * @return the arrangement rooms
         */
        public List<Room> getMultiRoomArrangement() { return multiRoomArrangement; }

        /**
         * Returns the combined capacity of the multi-room arrangement.
         *
         * @return the sum of the arrangement room capacities
         */
        public int getMultiRoomTotalCapacity() { return multiRoomTotalCapacity; }

        /**
         * Returns the alternative time slots found in the search window.
         *
         * @return the alternative slots; empty when none were found
         */
        public List<TimeSlot> getAlternativeSlots() { return alternativeSlots; }

        /**
         * Returns the big rooms blocked by existing bookings at the
         * requested time, with their blocking events.
         *
         * @return the booking conflicts
         */
        public List<BookingConflict> getConflicts() { return conflicts; }

        /**
         * Returns whether at least one single room fits at the
         * requested time.
         *
         * @return {@code true} when a single room is available
         */
        public boolean hasSingleRoom() { return !availableSingleRooms.isEmpty(); }

        /**
         * Returns whether a multi-room arrangement was found.
         *
         * @return {@code true} when an arrangement of at least two rooms fits
         */
        public boolean hasMultiRoom() { return !multiRoomArrangement.isEmpty(); }

        /**
         * Returns whether alternative time slots were found.
         *
         * @return {@code true} when at least one alternative slot exists
         */
        public boolean hasAlternatives() { return !alternativeSlots.isEmpty(); }

        /**
         * Returns the combined capacity of all free single rooms at the
         * requested time; used to explain that even every free single
         * room together would not fit.
         *
         * @return the sum of the free single-room capacities
         */
        public int getFreeCapacityAtRequestedTime() {
            int total = 0;
            for (Room room : availableSingleRooms) {
                total += room.getCapacity();
            }
            return total;
        }
    }
}

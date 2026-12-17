package com.sitogether.exception;

import com.sitogether.model.Event;
import com.sitogether.model.Room;
import com.sitogether.service.EventManager;
import com.sitogether.service.RegistrationManager;
import com.sitogether.service.RoomManager;
import com.sitogether.testutil.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Tests that the custom exceptions are actually thrown by the service
// layer for invalid operations (concept 2: Exception Handling).
//
// Each test documents ONE of the example situations from the course:
// - a participant registers for an event that does not exist,
// - a participant registers twice / without eligibility,
// - a room is already reserved.
// The DatabaseException trigger (a closed database) is covered in
// DatabaseIntegrationTest, because it needs a real SQLite file.
class CustomExceptionsTest {

    private EventManager eventManager;
    private RegistrationManager registrationManager;
    private List<Event> events;

    @BeforeEach
    void setUp() {
        events = new ArrayList<>();
        events.add(TestData.workshop("E1", "Java Programming Workshop", 3, 2, TestData.room("Room 1", 40)));
        eventManager = new EventManager(events, new ArrayList<>(), new ArrayList<>(),
                new RegistrationManager());
        registrationManager = new RegistrationManager();
    }

    // ---------- EventNotFoundException ----------

    @Test
    @DisplayName("requireEvent throws EventNotFoundException for an unknown event ID")
    void unknownEventIdThrowsEventNotFound() {
        EventNotFoundException exception = assertThrowsExactly(EventNotFoundException.class,
                () -> eventManager.requireEvent("E99"));

        assertTrue(exception.getMessage().contains("E99"));
    }

    @Test
    @DisplayName("requireEvent returns the event for a valid ID (case-insensitive)")
    void knownEventIdIsReturned() {
        Event event = eventManager.requireEvent("e1");

        assertEquals("E1", event.getEventId());
    }

    // ---------- RegistrationException ----------

    @Test
    @DisplayName("Duplicate registration throws RegistrationException")
    void duplicateRegistrationThrows() {
        Event event = events.get(0);
        var sara = TestData.student("SIT-ST-2029-00088", "Sara Tadesse");
        registrationManager.registerParticipant(event, sara);

        RegistrationException exception = assertThrowsExactly(RegistrationException.class,
                () -> registrationManager.registerParticipant(event, sara));

        assertTrue(exception.getMessage().contains("already"));
    }

    @Test
    @DisplayName("Registration without eligibility throws RegistrationException")
    void ineligibleRegistrationThrows() {
        // Only EE first-year students; the registering student is AI year 2.
        Event event = TestData.studentsOnlyEvent("E2", "EE Orientation", "EE", 1, 4, 20,
                TestData.room("Room 2", 40));
        var sara = TestData.student("SIT-ST-2029-00088", "Sara Tadesse");

        RegistrationException exception = assertThrowsExactly(RegistrationException.class,
                () -> registrationManager.registerParticipant(event, sara));

        assertTrue(exception.getMessage().contains("audience"));
    }

    // ---------- RoomConflictException ----------

    @Test
    @DisplayName("Booking an occupied room slot throws RoomConflictException")
    void roomConflictThrows() {
        Room room = TestData.room("Room 1", 40);
        Event booked = TestData.workshop("E1", "Booked slot", 5, 10, room);
        List<Event> existing = new ArrayList<>();
        existing.add(booked);

        RoomManager roomManager = new RoomManager(new ArrayList<>(List.of(room)), existing);
        LocalDate date = booked.getDate();

        RoomConflictException exception = assertThrowsExactly(RoomConflictException.class,
                () -> roomManager.validateAvailable(room, date,
                        LocalTime.of(10, 30), LocalTime.of(11, 30), null));

        assertTrue(exception.getMessage().contains("Room 1"));
    }

    // ---------- exception hierarchy (GUI boundary) ----------

    @Test
    @DisplayName("Every SitogetherException is a RuntimeException, so the GUI catches them at one boundary")
    void exceptionsAreRuntimeExceptions() {
        assertTrue(RuntimeException.class.isAssignableFrom(SitogetherException.class),
                "the parent of all SITogether exceptions is unchecked");
        assertTrue(RuntimeException.class.isAssignableFrom(RegistrationException.class));
        assertTrue(RuntimeException.class.isAssignableFrom(EventNotFoundException.class));
        assertTrue(RuntimeException.class.isAssignableFrom(RoomConflictException.class));
        assertTrue(RuntimeException.class.isAssignableFrom(DatabaseException.class));
    }
}

package com.sitogether.dao;

import com.sitogether.app.AppContext;
import com.sitogether.enums.AllocationStatus;
import com.sitogether.enums.EventPriority;
import com.sitogether.enums.EventScope;
import com.sitogether.enums.EventStatus;
import com.sitogether.enums.ParticipationType;
import com.sitogether.enums.ResourceCategory;
import com.sitogether.exception.RegistrationException;
import com.sitogether.model.Event;
import com.sitogether.model.Resource;
import com.sitogether.model.ResourceRequest;
import com.sitogether.model.Room;
import com.sitogether.model.Workshop;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Integration test for the resource persistence in SQLite (professor's
 * comment 1). Uses a temporary test database ({@code @TempDir}), NEVER
 * the application's own {@code sitogether.db} file, and simulates an
 * application restart by closing the connection and loading a new
 * {@link com.sitogether.app.AppContext}.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ResourceIntegrationTest {

    @TempDir
    static Path tempDir;

    @BeforeAll
    static void pointTestsToTheirOwnDatabase() {
        System.setProperty("sitogether.db",
                tempDir.resolve("resource-test.db").toString());
    }

    @AfterAll
    static void releaseDatabase() {
        DatabaseConnection.getInstance().close();
        System.clearProperty("sitogether.db");
    }

    private static AppContext restart() {
        DatabaseConnection.getInstance().close();
        return new AppContext();
    }

    private static Resource findResource(AppContext app, String name) {
        for (Resource resource : app.getResources()) {
            if (resource.getName().equals(name)) return resource;
        }
        return null;
    }

    private static Event publishEventWithRequests(AppContext app, String id,
                                                  ResourceRequest... requests) {
        LocalDate date = LocalDate.now().plusDays(30);
        Room room = app.getRoomManager().recommendRooms(date,
                LocalTime.of(9, 0), LocalTime.of(11, 0), 2, null).get(0);
        Event event = new Workshop(id, "Resource Event " + id, "Created by ResourceIntegrationTest",
                date, LocalTime.of(9, 0), LocalTime.of(11, 0), 2,
                ParticipationType.OPTIONAL, EventScope.ALL_STUDENTS, "", 0,
                new ArrayList<>(), room, null);
        event.setPriority(EventPriority.NORMAL);
        event.setResourceRequests(new ArrayList<>(List.of(requests)));
        app.publishEvent(event);
        return app.findEvent(id);
    }

    // ---------- run 1: seeded inventory, adding, allocation persistence ----------

    @Test
    @Order(1)
    @DisplayName("A fresh database is seeded with a small resource inventory")
    void freshDatabaseIsSeededWithResources() {
        AppContext app = new AppContext();
        assertTrue(app.getResources().size() >= 5, "the sample inventory exists");
        Resource tablets = findResource(app, "Tablet");
        assertNotNull(tablets);
        assertEquals(ResourceCategory.EQUIPMENT, tablets.getCategory());
        assertEquals(30, tablets.getAvailableQuantity());
        Resource handouts = findResource(app, "Printed Handouts");
        assertEquals(ResourceCategory.CONSUMABLE, handouts.getCategory());
    }

    @Test
    @Order(2)
    @DisplayName("A new resource and a restock survive a restart; duplicate names are rejected")
    void inventoryChangesSurviveRestart() {
        AppContext app = new AppContext();
        app.addResource("Test Camcorder", ResourceCategory.EQUIPMENT, "Video camera", 4);
        Resource camcorder = findResource(app, "Test Camcorder");
        assertNotNull(camcorder);
        assertTrue(camcorder.getResourceId() > 0, "the database ID was written back");

        app.restockResource(camcorder, 6);

        AppContext reloaded = restart();
        Resource saved = findResource(reloaded, "Test Camcorder");
        assertNotNull(saved, "the resource exists after the restart");
        assertEquals(10, saved.getTotalQuantity(), "4 + 6 restocked units");
        assertEquals(10, saved.getAvailableQuantity());

        RegistrationException duplicate = org.junit.jupiter.api.Assertions.assertThrows(
                RegistrationException.class,
                () -> reloaded.addResource("test camcorder", ResourceCategory.EQUIPMENT, "", 1),
                "the unique resource name also works after a restart");
        assertTrue(duplicate.getMessage().contains("already exists"));
    }

    @Test
    @Order(3)
    @DisplayName("Requested and allocated resources of an event are saved and loaded")
    void allocationsPersistAcrossRestart() {
        AppContext app = new AppContext();
        Resource tablets = findResource(app, "Tablet");
        Resource handouts = findResource(app, "Printed Handouts");

        publishEventWithRequests(app, "E5",
                new ResourceRequest(null, tablets, 10),
                new ResourceRequest(null, handouts, 40));

        // In-memory state right after publishing.
        Event published = app.findEvent("E5");
        assertEquals(20, findResource(app, "Tablet").getAvailableQuantity(),
                "30 - 10 allocated tablets");
        assertEquals(160, findResource(app, "Printed Handouts").getAvailableQuantity());

        AppContext reloaded = restart();
        Event saved = reloaded.findEvent("E5");
        assertNotNull(saved);
        assertEquals(2, saved.getResourceRequests().size(),
                "both requests were persisted");

        ResourceRequest savedTablets = null;
        ResourceRequest savedHandouts = null;
        for (ResourceRequest request : saved.getResourceRequests()) {
            if (request.getResource().getName().equals("Tablet")) savedTablets = request;
            if (request.getResource().getName().equals("Printed Handouts")) savedHandouts = request;
        }
        assertNotNull(savedTablets);
        assertNotNull(savedHandouts);
        assertEquals(10, savedTablets.getRequestedQuantity());
        assertEquals(10, savedTablets.getAllocatedQuantity(), "the allocation was persisted");
        assertEquals(40, savedHandouts.getAllocatedQuantity());
        assertEquals(20, findResource(reloaded, "Tablet").getAvailableQuantity(),
                "the persisted inventory matches the allocations");
        assertEquals(160, findResource(reloaded, "Printed Handouts").getAvailableQuantity());
    }

    @Test
    @Order(4)
    @DisplayName("Two instances can never allocate the same units - the second sees a shortage")
    void doubleBookingAcrossInstancesIsPrevented() {
        AppContext instanceA = new AppContext();
        Resource tablets = findResource(instanceA, "Tablet"); // 20 available

        // Instance A allocates all remaining tablets for its event.
        publishEventWithRequests(instanceA, "E6", new ResourceRequest(null, tablets, 20));

        // A second running instance reads the same database through its own
        // connection and tries to reserve tablets for its own event.
        DatabaseConnection secondConnection = DatabaseConnection.openFile(
                DatabaseConnection.getInstance().getDatabasePath());
        AppContext instanceB = new AppContext(secondConnection);
        try {
            Resource tabletsForB = findResource(instanceB, "Tablet");
            assertEquals(0, tabletsForB.getAvailableQuantity(),
                    "instance B sees the stock instance A already reserved");

            Event committed = publishEventWithRequests(instanceB, "E7",
                    new ResourceRequest(null, tabletsForB, 5));
            assertEquals(0, committed.getResourceRequests().get(0).getAllocatedQuantity(),
                    "the request was recorded but nothing could be allocated");
            assertEquals(5, committed.getResourceRequests().get(0).getShortageQuantity(),
                    "the shortage is visible, not silently ignored");
            assertEquals(0, findResource(instanceB, "Tablet").getAvailableQuantity(),
                    "the inventory never went negative");
        } finally {
            instanceB.closeDatabase();
        }
    }

    // ---------- run 2: releasing equipment on cancel / complete ----------

    @Test
    @Order(5)
    @DisplayName("Cancelling the event returns its equipment to the inventory permanently")
    void cancellingReturnsEquipment() {
        AppContext app = new AppContext();
        Resource tablets = findResource(app, "Tablet"); // 0 available after E6/E7 requests
        Event event = app.findEvent("E6");
        assertNotNull(event);

        app.changeEventStatus(event, EventStatus.CANCELLED);

        assertEquals(20, findResource(app, "Tablet").getAvailableQuantity(),
                "the 10 tablets of E6 are available again");
        assertEquals(AllocationStatus.RELEASED,
                allocationStatusOf(app.findEvent("E6"), "Tablet"));

        // The returned equipment stays available after a restart.
        AppContext reloaded = restart();
        assertEquals(20, findResource(reloaded, "Tablet").getAvailableQuantity());
        assertEquals(AllocationStatus.RELEASED,
                allocationStatusOf(reloaded.findEvent("E6"), "Tablet"));
    }

    @Test
    @Order(6)
    @DisplayName("Completing an event returns equipment but consumed material stays deducted")
    void completingReturnsEquipmentAndConsumesMaterial() {
        AppContext app = new AppContext();
        Event event = app.findEvent("E5");
        assertNotNull(event);

        app.changeEventStatus(event, EventStatus.COMPLETED);

        // The 40 handouts of E5 were consumable: they stay deducted...
        assertEquals(160, findResource(app, "Printed Handouts").getAvailableQuantity(),
                "consumed material does not come back");
        // ...but the 10 tablets of E5 come back.
        assertEquals(30, findResource(app, "Tablet").getAvailableQuantity(),
                "equipment of the completed event is returned");
        assertEquals(AllocationStatus.RELEASED, allocationStatusOf(app.findEvent("E5"), "Tablet"));
        assertEquals(AllocationStatus.CONSUMED,
                allocationStatusOf(app.findEvent("E5"), "Printed Handouts"));

        AppContext reloaded = restart();
        assertEquals(30, findResource(reloaded, "Tablet").getAvailableQuantity());
        assertEquals(160, findResource(reloaded, "Printed Handouts").getAvailableQuantity());
    }

    @Test
    @Order(7)
    @DisplayName("Editing an event re-allocates its resources without losing stock")
    void editingReallocatesResources() {
        AppContext app = new AppContext();
        Resource tablets = findResource(app, "Tablet"); // 30 available
        Event event = app.findEvent("E7");
        assertNotNull(event);

        // E7 currently has a request for 5 tablets that allocated nothing.
        // Edit it to request 3 tablets instead.
        ResourceRequest newRequest = new ResourceRequest(null, tablets, 3);
        List<ResourceRequest> requests = new ArrayList<>();
        requests.add(newRequest);
        event.setResourceRequests(requests);
        app.updateEventDetails(event);

        assertEquals(27, findResource(app, "Tablet").getAvailableQuantity(),
                "3 tablets are now reserved for E7");
        assertEquals(3, app.findEvent("E7").getResourceRequests().get(0).getAllocatedQuantity());

        AppContext reloaded = restart();
        assertEquals(27, findResource(reloaded, "Tablet").getAvailableQuantity());
        assertEquals(1, reloaded.findEvent("E7").getResourceRequests().size(),
                "the old request was replaced, not duplicated");
    }

    // ---------- helpers for the allocation status ----------

    private static com.sitogether.enums.AllocationStatus allocationStatusOf(Event event,
                                                                            String resourceName) {
        for (ResourceRequest request : event.getResourceRequests()) {
            if (request.getResource().getName().equals(resourceName)) {
                return request.getAllocation() == null ? null : request.getAllocation().getStatus();
            }
        }
        return null;
    }
}

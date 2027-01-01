package com.sitogether.service;

import com.sitogether.enums.AllocationStatus;
import com.sitogether.enums.EventPriority;
import com.sitogether.enums.ResourceCategory;
import com.sitogether.enums.ResourceStatus;
import com.sitogether.exception.RegistrationException;
import com.sitogether.model.Event;
import com.sitogether.model.Resource;
import com.sitogether.model.ResourceRequest;
import com.sitogether.model.Room;
import com.sitogether.testutil.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for the resource business rules (professor's comment 1).
 * The {@link com.sitogether.service.ResourceManager} works on plain
 * in-memory lists here, exactly like inside an AppContext write
 * transaction; the SQLite persistence of the allocations is covered by
 * {@link com.sitogether.dao.ResourceIntegrationTest}.
 */
class ResourceManagerTest {

    private List<Resource> resources;
    private ResourceManager manager;
    private Resource tablets;   // reusable equipment, 30 units
    private Resource handouts;  // consumable material, 200 units

    @BeforeEach
    void setUp() {
        resources = new ArrayList<>();
        tablets = new Resource("Tablet", ResourceCategory.EQUIPMENT, "Tablets for workshops", 30);
        handouts = new Resource("Printed Handouts", ResourceCategory.CONSUMABLE,
                "Handout packages", 200);
        resources.add(tablets);
        resources.add(handouts);
        manager = new ResourceManager(resources);
    }

    private Event eventWithRequests(ResourceRequest... requests) {
        Event event = TestData.workshop("E1", "Resource Test Event", 5, 10, TestData.room("Classroom 001", 40));
        event.setPriority(EventPriority.NORMAL);
        event.setResourceRequests(Arrays.asList(requests));
        return event;
    }

    // ---------- 1. adding a resource ----------

    @Test
    @DisplayName("A new resource is added to the inventory with its full quantity available")
    void addingAResourceToInventory() {
        Resource projector = manager.addResource("Projector", ResourceCategory.EQUIPMENT,
                "Portable projector", 5);

        assertEquals(3, resources.size(), "the resource is in the inventory list");
        assertEquals("Projector", projector.getName());
        assertEquals(ResourceCategory.EQUIPMENT, projector.getCategory());
        assertEquals(5, projector.getTotalQuantity());
        assertEquals(5, projector.getAvailableQuantity());
        assertEquals(ResourceStatus.AVAILABLE, projector.getStatus());
    }

    @Test
    @DisplayName("A duplicate resource name and a negative quantity are rejected")
    void invalidResourcesAreRejected() {
        assertThrows(RegistrationException.class,
                () -> manager.addResource("tablet", ResourceCategory.EQUIPMENT, "", 3),
                "names are unique (case-insensitive)");
        assertThrows(RegistrationException.class,
                () -> manager.addResource("Laptop", ResourceCategory.EQUIPMENT, "", -2),
                "the quantity cannot be negative");
        assertThrows(RegistrationException.class,
                () -> manager.addResource("", ResourceCategory.EQUIPMENT, "", 3),
                "the name cannot be empty");
        assertEquals(2, resources.size(), "the invalid inputs changed nothing");
    }

    // ---------- 2. requesting an available quantity ----------

    @Test
    @DisplayName("Requesting an available quantity allocates it fully")
    void requestingAnAvailableQuantity() {
        Event event = eventWithRequests(new ResourceRequest(null, tablets, 5));

        List<ResourceManager.Shortage> shortages = manager.allocateForEvent(event);

        assertTrue(shortages.isEmpty(), "5 of 30 tablets are available");
        assertEquals(25, tablets.getAvailableQuantity(), "the stock decreased by 5");
        ResourceRequest request = event.getResourceRequests().get(0);
        assertNotNull(request.getAllocation());
        assertEquals(5, request.getAllocatedQuantity());
        assertTrue(request.isFullyAllocated());
    }

    // ---------- 3. requesting more than the stock has ----------

    @Test
    @DisplayName("A request greater than the stock is rejected by the check and never over-allocated")
    void requestingMoreThanAvailableIsRejected() {
        Event event = eventWithRequests(new ResourceRequest(null, tablets, 50));

        // The availability check flags the shortage BEFORE anything is saved.
        List<ResourceManager.Shortage> shortages = manager.checkAvailability(event.getResourceRequests());
        assertEquals(1, shortages.size());
        assertEquals(50, shortages.get(0).getRequestedQuantity());
        assertEquals(30, shortages.get(0).getAvailableQuantity());
        assertEquals(20, shortages.get(0).getShortfallQuantity());
        assertTrue(shortages.get(0).describe().contains("only 30 available"));

        // The allocation can never take more than the stock has.
        List<ResourceManager.Shortage> allocationShortages = manager.allocateForEvent(event);
        assertEquals(1, allocationShortages.size(), "the shortage is reported, not hidden");
        assertEquals(0, tablets.getAvailableQuantity(), "never negative - at most the full stock");
        assertEquals(30, event.getResourceRequests().get(0).getAllocatedQuantity(),
                "only the available quantity was allocated");
        assertEquals(20, event.getResourceRequests().get(0).getShortageQuantity());
    }

    // ---------- 4. allocating reusable equipment ----------

    @Test
    @DisplayName("Allocated reusable equipment is reserved and shows in the status")
    void allocatingReusableEquipment() {
        Event event = eventWithRequests(new ResourceRequest(null, tablets, 10));
        manager.allocateForEvent(event);

        assertEquals(20, tablets.getAvailableQuantity());
        assertEquals(10, tablets.getAllocatedQuantity());
        assertEquals(ResourceStatus.PARTIALLY_ALLOCATED, tablets.getStatus());
        assertEquals(AllocationStatus.ALLOCATED,
                event.getResourceRequests().get(0).getAllocation().getStatus());
    }

    // ---------- 5. preventing double-booking ----------

    @Test
    @DisplayName("Two events cannot reserve the same equipment units at the same time")
    void preventingDoubleBookingOfEquipment() {
        Event firstEvent = eventWithRequests(new ResourceRequest(null, tablets, 30));
        manager.allocateForEvent(firstEvent);

        // Another event running at the same time wants tablets too.
        Event secondEvent = eventWithRequests(new ResourceRequest(null, tablets, 5));

        List<ResourceManager.Shortage> shortages = manager.allocateForEvent(secondEvent);
        assertEquals(1, shortages.size(), "there is nothing left to reserve");
        assertEquals(0, secondEvent.getResourceRequests().get(0).getAllocatedQuantity(),
                "the second event got no units");
        assertNull(secondEvent.getResourceRequests().get(0).getAllocation());
        assertEquals(0, tablets.getAvailableQuantity(),
                "the stock stayed with the first event");
    }

    // ---------- 6. releasing equipment after cancellation ----------

    @Test
    @DisplayName("Cancelling an event releases its reusable equipment back into the inventory")
    void releasingEquipmentAfterCancellation() {
        Event event = eventWithRequests(new ResourceRequest(null, tablets, 10));
        manager.allocateForEvent(event);
        assertEquals(20, tablets.getAvailableQuantity());

        event.setStatus(com.sitogether.enums.EventStatus.CANCELLED);
        manager.releaseForEvent(event);

        assertEquals(30, tablets.getAvailableQuantity(), "the equipment is available again");
        assertEquals(AllocationStatus.RELEASED,
                event.getResourceRequests().get(0).getAllocation().getStatus());
        assertEquals(ResourceStatus.AVAILABLE, tablets.getStatus());
    }

    // ---------- 7. returning equipment after completion ----------

    @Test
    @DisplayName("Completing an event returns the reusable equipment as well")
    void returningEquipmentAfterEvent() {
        Event event = eventWithRequests(new ResourceRequest(null, tablets, 10));
        manager.allocateForEvent(event);

        event.setStatus(com.sitogether.enums.EventStatus.COMPLETED);
        manager.releaseForEvent(event);

        assertEquals(30, tablets.getAvailableQuantity(), "equipment after the event: returned");
        assertEquals(AllocationStatus.RELEASED,
                event.getResourceRequests().get(0).getAllocation().getStatus());
    }

    // ---------- 8. deducting consumables ----------

    @Test
    @DisplayName("Consumable material is deducted on allocation and never returned")
    void deductingConsumableMaterials() {
        Event event = eventWithRequests(new ResourceRequest(null, handouts, 50));
        manager.allocateForEvent(event);

        assertEquals(150, handouts.getAvailableQuantity(), "the stock was deducted");
        assertEquals(200, handouts.getTotalQuantity(), "the total still shows what was bought");
        assertEquals(50, handouts.getAllocatedQuantity());

        // Releasing after cancellation/completion does NOT return consumables.
        event.setStatus(com.sitogether.enums.EventStatus.COMPLETED);
        manager.releaseForEvent(event);

        assertEquals(150, handouts.getAvailableQuantity(),
                "used material does not come back into the inventory");
        assertEquals(AllocationStatus.CONSUMED,
                event.getResourceRequests().get(0).getAllocation().getStatus());
    }

    // ---------- 9. preventing negative inventory ----------

    @Test
    @DisplayName("No operation can make an inventory quantity negative")
    void preventingNegativeInventoryQuantities() {
        // A request far above the stock allocates at most the full stock.
        Event event = eventWithRequests(new ResourceRequest(null, tablets, 1000));
        manager.allocateForEvent(event);
        assertTrue(tablets.getAvailableQuantity() >= 0);
        assertEquals(0, tablets.getAvailableQuantity());

        // Restocking with a negative or zero amount is rejected.
        assertThrows(RegistrationException.class, () -> manager.restock(tablets, 0));
        assertThrows(RegistrationException.class, () -> manager.restock(tablets, -5));
        assertEquals(0, tablets.getAvailableQuantity(), "the rejected restocks changed nothing");

        for (Resource resource : resources) {
            assertTrue(resource.getAvailableQuantity() >= 0);
            assertTrue(resource.getTotalQuantity() >= 0);
        }
    }

    // ---------- 11. atomicity of failed allocations ----------

    @Test
    @DisplayName("An invalid request list throws before any quantity is changed")
    void failedAllocationDoesNotPartiallyUpdateInventory() {
        int tabletsBefore = tablets.getAvailableQuantity();

        // Two requests for the same resource are invalid input.
        Event duplicateEvent = eventWithRequests(
                new ResourceRequest(null, tablets, 5),
                new ResourceRequest(null, tablets, 3));
        assertThrows(RegistrationException.class, () -> manager.allocateForEvent(duplicateEvent));

        // A request with quantity 0 is invalid input.
        Event zeroQuantityEvent = eventWithRequests(new ResourceRequest(null, tablets, 0));
        assertThrows(RegistrationException.class, () -> manager.allocateForEvent(zeroQuantityEvent));

        // A request for a resource that is not in the inventory is invalid.
        Resource unknown = new Resource("Beamer Bulb", ResourceCategory.CONSUMABLE, "ghost", 10);
        Event unknownResourceEvent = eventWithRequests(new ResourceRequest(null, unknown, 1));
        assertThrows(RegistrationException.class, () -> manager.allocateForEvent(unknownResourceEvent));

        assertEquals(tabletsBefore, tablets.getAvailableQuantity(),
                "the failed allocations changed no inventory quantity");
        assertEquals(0, duplicateEvent.getResourceRequests().get(0).getAllocatedQuantity());
    }

    // ---------- availability check without side effects ----------

    @Test
    @DisplayName("checkAvailability reports shortages but changes nothing")
    void checkAvailabilityHasNoSideEffects() {
        Event event = eventWithRequests(new ResourceRequest(null, tablets, 50));

        List<ResourceManager.Shortage> shortages = manager.checkAvailability(event.getResourceRequests());
        assertEquals(1, shortages.size());
        assertEquals(30, tablets.getAvailableQuantity(), "the check did not change the stock");
        assertNull(event.getResourceRequests().get(0).getAllocation(),
                "the check did not allocate anything");
    }

    // ---------- empty requests ----------

    @Test
    @DisplayName("An event without resource requests allocates nothing and has no shortage")
    void eventWithoutRequestsIsFine() {
        Event event = eventWithRequests();
        assertTrue(manager.allocateForEvent(event).isEmpty());
        assertTrue(manager.checkAvailability(event.getResourceRequests()).isEmpty());
        manager.releaseForEvent(event); // must not throw
    }
}

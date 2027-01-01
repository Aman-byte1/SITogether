package com.sitogether.model;

import com.sitogether.enums.ResourceCategory;
import com.sitogether.enums.ResourceStatus;

/**
 * One resource of the campus inventory, for example a set of tablets,
 * microphones or printed handouts (professor's comment 1).
 *
 * <p>Two quantity numbers describe the resource:
 * <ul>
 *   <li>{@code totalQuantity}: how many units of this resource exist
 *       (or were bought) in total,</li>
 *   <li>{@code availableQuantity}: how many units can still be given
 *       to events.</li>
 * </ul>
 * The difference between the two is either reserved by upcoming events
 * (equipment) or already used up (consumable material). Quantity
 * changes are made by the {@link com.sitogether.service.ResourceManager}
 * inside the write transactions of {@link com.sitogether.app.AppContext}
 * and persisted through the {@link com.sitogether.dao.ResourceDAO}.
 */
public class Resource {
    private int resourceId; // 0 while the resource is not saved in the database yet
    private String name;
    private ResourceCategory category;
    private String description;
    private int totalQuantity;
    private int availableQuantity;

    /**
     * Creates a new resource whose whole quantity is still available.
     *
     * <p>The resource starts without a database ID; the
     * {@link com.sitogether.dao.ResourceDAO} writes the generated ID
     * back into the object when the resource is inserted.
     *
     * @param name the unique name of the resource, shown in the GUI
     * @param category whether the resource is reusable equipment or consumable material
     * @param description a short description, may be empty
     * @param quantity the number of units available at creation, must not be negative
     */
    public Resource(String name, ResourceCategory category, String description, int quantity) {
        this(0, name, category, description, quantity, quantity);
    }

    /**
     * Full constructor used by the {@link com.sitogether.dao.ResourceDAO}
     * when loading a resource from the database.
     *
     * @param resourceId the database ID of the resource
     * @param name the unique name of the resource
     * @param category whether the resource is reusable equipment or consumable material
     * @param description a short description, may be empty
     * @param totalQuantity the total number of units ever acquired
     * @param availableQuantity the number of units still available
     */
    public Resource(int resourceId, String name, ResourceCategory category,
                    String description, int totalQuantity, int availableQuantity) {
        this.resourceId = resourceId;
        this.name = name;
        this.category = category;
        this.description = description;
        this.totalQuantity = totalQuantity;
        this.availableQuantity = availableQuantity;
    }

    /**
     * Returns the database ID of this resource.
     *
     * @return the database ID, or {@code 0} while the resource is not saved yet
     */
    public int getResourceId() { return resourceId; }

    /**
     * Returns the unique name of this resource.
     *
     * @return the resource name
     */
    public String getName() { return name; }

    /**
     * Returns whether this resource is reusable equipment or consumable material.
     *
     * @return the category of the resource
     */
    public ResourceCategory getCategory() { return category; }

    /**
     * Returns the short description of this resource.
     *
     * @return the description, or an empty string when none was entered
     */
    public String getDescription() { return description; }

    /**
     * Returns how many units of this resource exist in total.
     *
     * @return the total quantity
     */
    public int getTotalQuantity() { return totalQuantity; }

    /**
     * Returns how many units of this resource can still be given to events.
     *
     * @return the available quantity
     */
    public int getAvailableQuantity() { return availableQuantity; }

    /**
     * Returns the number of units that are reserved by events (equipment)
     * or already used up (consumable material).
     *
     * <p>This is the difference between the total and the available
     * quantity and is shown in the inventory table.
     *
     * @return the allocated or used quantity
     */
    public int getAllocatedQuantity() {
        return totalQuantity - availableQuantity;
    }

    /**
     * Returns the current stock situation of this resource, computed
     * fresh from the quantities on every call.
     *
     * @return the current {@link com.sitogether.enums.ResourceStatus}
     */
    public ResourceStatus getStatus() {
        return ResourceStatus.of(totalQuantity, availableQuantity, category);
    }

    /**
     * Sets the database ID of this resource. Only called by the
     * {@link com.sitogether.dao.ResourceDAO} after an insert.
     *
     * @param resourceId the generated database ID
     */
    public void setResourceId(int resourceId) { this.resourceId = resourceId; }

    /**
     * Updates the available quantity. Called by the
     * {@link com.sitogether.service.ResourceManager} when a quantity is
     * allocated, released or restocked; the manager validates that the
     * value never becomes negative.
     *
     * @param availableQuantity the new available quantity
     */
    public void setAvailableQuantity(int availableQuantity) {
        this.availableQuantity = availableQuantity;
    }

    /**
     * Updates the total quantity. Called by the
     * {@link com.sitogether.service.ResourceManager} when new stock is added.
     *
     * @param totalQuantity the new total quantity
     */
    public void setTotalQuantity(int totalQuantity) {
        this.totalQuantity = totalQuantity;
    }

    /**
     * Returns a readable one-line description used by the ComboBoxes in the GUI.
     *
     * @return the name, category and available quantity in one line
     */
    @Override
    public String toString() {
        return name + " (" + category.getDisplayName() + ", available: " + availableQuantity + ")";
    }
}

package com.sitogether.enums;

/**
 * The current stock situation of one resource.
 *
 * <p>The status is not stored in the database: it is computed from the
 * quantities (total and available) and the category, so it can never
 * contradict the real inventory numbers.
 */
public enum ResourceStatus {
    /** Nothing is allocated or used; the whole stock is free. */
    AVAILABLE,

    /** Equipment: part of the stock is reserved by upcoming events. */
    PARTIALLY_ALLOCATED,

    /** Equipment: every unit is reserved by upcoming events. */
    FULLY_ALLOCATED,

    /** Consumable: the whole stock was used up. */
    OUT_OF_STOCK;

    /**
     * Computes the status from the inventory numbers.
     *
     * <p>Consumables are either in stock or out of stock. For equipment
     * the relation between available and total quantity decides whether
     * the resource is still fully available, partially allocated or
     * fully allocated.
     *
     * @param totalQuantity the total number of units of the resource
     * @param availableQuantity the number of units still available
     * @param category the category of the resource
     * @return the matching stock status
     */
    public static ResourceStatus of(int totalQuantity, int availableQuantity,
                                    ResourceCategory category) {
        if (category == ResourceCategory.CONSUMABLE) {
            return availableQuantity <= 0 ? OUT_OF_STOCK : AVAILABLE;
        }
        if (availableQuantity <= 0) {
            return FULLY_ALLOCATED;
        }
        // Only show "partially" when some units are really reserved.
        if (availableQuantity < totalQuantity) {
            return PARTIALLY_ALLOCATED;
        }
        return AVAILABLE;
    }
}

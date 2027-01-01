package com.sitogether.enums;

/**
 * The two kinds of campus resources that behave differently when an
 * event is cancelled or completed (professor's comment 1).
 *
 * <p>{@code EQUIPMENT} is reusable (tablets, microphones, projectors):
 * the allocated units are reserved while the event is upcoming and
 * become available again after the event was cancelled or completed.
 * {@code CONSUMABLE} is used up (printed handouts and similar
 * supplies): the allocated stock is deducted from the inventory when it
 * is allocated and never returns automatically.
 */
public enum ResourceCategory {
    /** Reusable equipment that comes back into the inventory after an event. */
    EQUIPMENT,

    /** Consumable material that stays deducted once it is allocated. */
    CONSUMABLE;

    /**
     * Returns whether units of this category come back into the
     * inventory after an event is cancelled or completed.
     *
     * @return {@code true} for reusable equipment, {@code false} for consumable material
     */
    public boolean isReusable() {
        return this == EQUIPMENT;
    }

    /**
     * Returns the readable name of this category used in tables and forms.
     *
     * @return {@code "Equipment (reusable)"} or {@code "Material (consumable)"}
     */
    public String getDisplayName() {
        return this == EQUIPMENT ? "Equipment (reusable)" : "Material (consumable)";
    }
}

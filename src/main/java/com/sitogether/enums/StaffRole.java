package com.sitogether.enums;

/**
 * The job categories a university staff member can have.
 *
 * <p>Every role carries a readable display name used in menus, tables
 * and messages instead of the raw enum name.
 */
public enum StaffRole {
    /** Staff member working in the campus library. */
    LIBRARIAN("Librarian"),

    /** Teaching assistant supporting courses and labs. */
    TEACHING_ASSISTANT("Teaching Assistant"),

    /** Staff member working in the campus cafeteria. */
    CAFETERIA_WORKER("Cafeteria Worker"),

    /** Chef working in the campus kitchen. */
    CHEF("Chef"),

    /** Member of the campus cleaning service. */
    CLEANING_WORKER("Cleaning Service Worker"),

    /** Gardener maintaining the campus grounds. */
    GARDENER("Gardener"),

    /** Staff member working in the campus gym. */
    GYM_WORKER("Gym Worker"),

    /** Staff member working in the campus laundry. */
    LAUNDRY_WORKER("Laundry Worker");

    private final String displayName;

    /**
     * Creates one staff role with its readable display name.
     *
     * @param displayName the name shown in the user interface
     */
    StaffRole(String displayName) {
        this.displayName = displayName;
    }

    /**
     * Returns the readable name of this role (for example {@code
     * "Teaching Assistant"} instead of {@code TEACHING_ASSISTANT}).
     *
     * @return the display name of the role
     */
    public String getDisplayName() {
        return displayName;
    }
}

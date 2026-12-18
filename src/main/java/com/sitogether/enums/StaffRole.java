package com.sitogether.enums;

// The job categories a university staff member can have.
// Every role has a readable name used when printing menus and lists.
public enum StaffRole {
    LIBRARIAN("Librarian"),
    TEACHING_ASSISTANT("Teaching Assistant"),
    CAFETERIA_WORKER("Cafeteria Worker"),
    CHEF("Chef"),
    CLEANING_WORKER("Cleaning Service Worker"),
    GARDENER("Gardener"),
    GYM_WORKER("Gym Worker"),
    LAUNDRY_WORKER("Laundry Worker");

    private final String displayName;

    StaffRole(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}

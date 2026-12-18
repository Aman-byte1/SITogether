package com.sitogether.model;

import com.sitogether.enums.StaffRole;

// A university staff member (for example a librarian or a cafeteria worker).
// Staff members are participants like students, but they have a role
// instead of a department and an academic year.
public class Staff extends Participant {
    private StaffRole role;

    public Staff(String staffId, String fullName, StaffRole role) {
        super(staffId, fullName);
        this.role = role;
    }

    public StaffRole getRole() {
        return role;
    }

    @Override
    public boolean isEligibleFor(Event event) {
        return event.isStaffEligible(this);
    }

    @Override
    public String describe() {
        return getParticipantId() + " - " + getFullName() + " (" + role.getDisplayName() + ")";
    }

    // Checks the SIT staff ID format using simple string checks.
    // A valid staff ID looks like SIT-SF-0007: the prefix SIT-SF- followed
    // by exactly 4 digits. Returns "" when the ID is valid, otherwise a
    // short explanation of the problem.
    public static String findIdProblem(String id) {
        if (!id.startsWith("SIT-SF-")) {
            return "it must start with SIT-SF-";
        }
        String numberPart = id.substring("SIT-SF-".length());
        if (numberPart.length() != 4 || !isAllDigits(numberPart)) {
            return "the staff number must be exactly 4 digits after SIT-SF-, for example 0007";
        }
        return "";
    }

    // Small helper used by findIdProblem to make sure a text contains only digits.
    private static boolean isAllDigits(String text) {
        if (text.isEmpty()) return false;
        for (int i = 0; i < text.length(); i++) {
            if (!Character.isDigit(text.charAt(i))) return false;
        }
        return true;
    }
}

package com.sitogether.model;

import com.sitogether.enums.StaffRole;

/**
 * A university staff member, for example a librarian or a cafeteria worker.
 *
 * <p>Staff members are participants like students, but they have a
 * {@link StaffRole} instead of a department and an academic year, and
 * their eligibility rule checks the staff part of an event's audience.
 * Staff profiles are created by a coordinator or administrator, never
 * by self-registration.
 */
public class Staff extends Participant {
    private StaffRole role;

    /**
     * Creates a staff member with an ID, a name and a role.
     *
     * @param staffId the unique SIT staff ID ({@code SIT-SF-NNNN})
     * @param fullName the full name shown in lists and messages
     * @param role the job category of the staff member
     */
    public Staff(String staffId, String fullName, StaffRole role) {
        super(staffId, fullName);
        this.role = role;
    }

    /**
     * Returns the job category of this staff member.
     *
     * @return the staff role
     */
    public StaffRole getRole() {
        return role;
    }

    /**
     * Checks the staff part of the event's audience for this staff member.
     *
     * @param event the event the staff member wants to join
     * @return {@code true} when the event's audience includes this staff member
     */
    @Override
    public boolean isEligibleFor(Event event) {
        return event.isStaffEligible(this);
    }

    /**
     * Returns a short readable line for lists and tables, for example
     * {@code "SIT-SF-0001 - Almaz Girma (Librarian)"}.
     *
     * @return the staff member described in one line
     */
    @Override
    public String describe() {
        return getParticipantId() + " - " + getFullName() + " (" + role.getDisplayName() + ")";
    }

    /**
     * Checks the SIT staff ID format using simple string checks.
     *
     * <p>A valid staff ID looks like {@code SIT-SF-0007}: the prefix
     * {@code SIT-SF-} followed by exactly four digits.
     *
     * @param id the ID to check, already uppercased
     * @return {@code ""} when the ID is valid, otherwise a short
     *         explanation of the problem suitable for an error dialog
     */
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

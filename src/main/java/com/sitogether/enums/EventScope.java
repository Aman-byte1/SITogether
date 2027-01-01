package com.sitogether.enums;

/**
 * Describes who an event is intended for.
 *
 * <p>The student part and the staff part can be combined: {@code
 * STUDENTS_AND_STAFF} means all students plus either all staff members
 * or only the selected staff roles. The concrete eligibility checks
 * live in {@link com.sitogether.model.Event#isStudentMatching} and
 * {@link com.sitogether.model.Event#isStaffMatching}.
 */
public enum EventScope {
    /** Every SIT student, independent of department and academic year. */
    ALL_STUDENTS,

    /** Only students of one department, optionally restricted to one academic year. */
    SELECTED_STUDENTS,

    /** Every staff member of the institute. */
    ALL_STAFF,

    /** Only staff members with at least one of the selected staff roles. */
    SELECTED_STAFF_ROLES,

    /** All students together with all or the selected staff members. */
    STUDENTS_AND_STAFF
}

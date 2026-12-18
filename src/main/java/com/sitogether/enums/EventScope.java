package com.sitogether.enums;

// Describes who an event is intended for.
// Student part and staff part can be combined: STUDENTS_AND_STAFF means
// all students plus either all staff or only the selected staff roles.
public enum EventScope {
    ALL_STUDENTS,
    SELECTED_STUDENTS,
    ALL_STAFF,
    SELECTED_STAFF_ROLES,
    STUDENTS_AND_STAFF
}

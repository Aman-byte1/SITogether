package com.sitogether.model;

import com.sitogether.enums.EventScope;
import com.sitogether.enums.ParticipationType;

import java.time.LocalDate;
import java.time.LocalTime;

public class StudentEligibilityTest {
    public static void main(String[] args) {
        Student aiStudent = new Student("SIT-ST-2029-00145", "Test Student", "AI", 2);
        Student eeStudent = new Student("SIT-ST-2029-00146", "Other Student", "EE", 2);
        Seminar event = new Seminar("E1", "AI Seminar", "Test event",
                LocalDate.of(2026, 12, 1), LocalTime.of(10, 0), LocalTime.of(11, 0),
                20, ParticipationType.OPTIONAL, EventScope.SELECTED_STUDENTS,
                "AI", 2, null, null, null);

        if (!aiStudent.isEligibleFor(event)) {
            throw new AssertionError("An AI student in the selected year should be eligible");
        }
        if (eeStudent.isEligibleFor(event)) {
            throw new AssertionError("A student from another department should not be eligible");
        }
    }
}

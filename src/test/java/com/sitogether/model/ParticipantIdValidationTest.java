package com.sitogether.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the ID validation of participants (invalid data is handled
 * correctly). The ID rules are part of the model:
 * {@link com.sitogether.model.Student#findIdProblem} and
 * {@link com.sitogether.model.Staff#findIdProblem} return {@code ""}
 * for valid IDs and a short readable explanation for every invalid one.
 */
class ParticipantIdValidationTest {

    // ---------- student IDs (SIT-ST-YYYY-NNNNN) ----------

    @Test
    @DisplayName("A correct student ID is accepted")
    void validStudentId() {
        assertEquals("", Student.findIdProblem("SIT-ST-2029-00145"));
    }

    @Test
    @DisplayName("A wrong student prefix is rejected with an explanation")
    void wrongStudentPrefix() {
        String problem = Student.findIdProblem("SIT-XX-2029-00145");
        assertTrue(problem.contains("SIT-ST-"), problem);
    }

    @Test
    @DisplayName("A missing dash in the student ID is rejected")
    void missingDashInStudentId() {
        assertTrue(Student.findIdProblem("SIT-ST-202900145").contains("dash"));
    }

    @Test
    @DisplayName("A wrong year length in the student ID is rejected")
    void wrongYearLength() {
        assertTrue(Student.findIdProblem("SIT-ST-202-00145").contains("4 digits"));
        assertTrue(Student.findIdProblem("SIT-ST-20-00145").contains("4 digits"));
    }

    @Test
    @DisplayName("A wrong student number length or letters are rejected")
    void wrongStudentNumber() {
        assertTrue(Student.findIdProblem("SIT-ST-2029-0014").contains("5 digits"));
        assertTrue(Student.findIdProblem("SIT-ST-2029-0014A").contains("5 digits"));
    }

    // ---------- staff IDs (SIT-SF-NNNN) ----------

    @Test
    @DisplayName("A correct staff ID is accepted")
    void validStaffId() {
        assertEquals("", Staff.findIdProblem("SIT-SF-0007"));
    }

    @Test
    @DisplayName("A wrong staff prefix is rejected with an explanation")
    void wrongStaffPrefix() {
        assertTrue(Staff.findIdProblem("SIT-ST-0007").contains("SIT-SF-"));
    }

    @Test
    @DisplayName("A wrong staff number length or letters are rejected")
    void wrongStaffNumber() {
        assertTrue(Staff.findIdProblem("SIT-SF-007").contains("4 digits"));
        assertTrue(Staff.findIdProblem("SIT-SF-00A7").contains("4 digits"));
    }

    // ---------- participants describe themselves ----------

    @Test
    @DisplayName("Students and staff describe themselves with ID and details")
    void participantsDescribeThemselves() {
        Student student = new Student("SIT-ST-2029-00145", "Abel Bekele", "AI", 2);
        assertEquals("SIT-ST-2029-00145 - Abel Bekele (AI, Year 2)", student.describe());

        Staff staff = new Staff("SIT-SF-0001", "Almaz Girma",
                com.sitogether.enums.StaffRole.LIBRARIAN);
        assertEquals("SIT-SF-0001 - Almaz Girma (Librarian)", staff.describe());
    }
}

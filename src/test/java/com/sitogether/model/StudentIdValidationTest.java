package com.sitogether.model;

public class StudentIdValidationTest {
    public static void main(String[] args) {
        check(Student.findIdProblem("SIT-ST-2029-00145").isEmpty(),
                "a correctly formatted student ID should be accepted");
        check(Student.findIdProblem("XYZ-ST-2029-00145").startsWith("it must start"),
                "an ID with the wrong prefix should be rejected");
        check(Student.findIdProblem("SIT-ST-29-00145").contains("exactly 4 digits"),
                "a short cohort year should be rejected");
        check(Student.findIdProblem("SIT-ST-2029-145").contains("exactly 5 digits"),
                "a short student number should be rejected");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}

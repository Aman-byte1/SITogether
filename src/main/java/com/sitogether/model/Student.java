package com.sitogether.model;

// A student of Shaggar Institute of Technology.
// The student ID must follow the SIT format: SIT-ST-YYYY-NNNNN
// for example SIT-ST-2029-00145.
// The year inside the ID is only a cohort code. The academic year
// is stored separately, so the two are never mixed up.
public class Student extends Participant {
    private String department;
    private int year;

    public Student(String studentId, String fullName, String department, int year) {
        super(studentId, fullName);
        this.department = department;
        this.year = year;
    }

    public String getDepartment() {
        return department;
    }

    public int getYear() {
        return year;
    }

    @Override
    public boolean isEligibleFor(Event event) {
        return event.isStudentEligible(this);
    }

    @Override
    public String describe() {
        return getParticipantId() + " - " + getFullName() + " (" + department + ", Year " + year + ")";
    }

    // Checks the SIT student ID format using simple string checks.
    // Returns "" when the ID is valid, otherwise a short explanation of the problem.
    public static String findIdProblem(String id) {
        if (!id.startsWith("SIT-ST-")) {
            return "it must start with SIT-ST-";
        }
        String rest = id.substring("SIT-ST-".length());

        int dashIndex = rest.indexOf('-');
        if (dashIndex == -1) {
            return "the year and the student number must be separated by a dash, for example SIT-ST-2029-00145";
        }

        String yearPart = rest.substring(0, dashIndex);
        String numberPart = rest.substring(dashIndex + 1);

        if (yearPart.length() != 4 || !isAllDigits(yearPart)) {
            return "the year part must be exactly 4 digits, for example 2029";
        }
        if (numberPart.length() != 5 || !isAllDigits(numberPart)) {
            return "the student number must be exactly 5 digits, for example 00145";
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

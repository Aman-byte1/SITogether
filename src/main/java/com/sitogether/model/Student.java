package com.sitogether.model;

/**
 * A student of Shaggar Institute of Technology.
 *
 * <p>The student ID must follow the SIT format
 * {@code SIT-ST-YYYY-NNNNN}, for example {@code SIT-ST-2029-00145}.
 * The year inside the ID is only a cohort code; the academic year is
 * stored separately, so the two are never mixed up. Students can
 * create their own profile at the first login and are then enrolled
 * automatically in every mandatory event that matches them.
 */
public class Student extends Participant {
    private String department;
    private int year;

    /**
     * Creates a student with an ID, a name, a department and an academic year.
     *
     * @param studentId the unique SIT student ID ({@code SIT-ST-YYYY-NNNNN})
     * @param fullName the full name shown in lists and messages
     * @param department the department of the student, for example {@code "AI"}
     * @param year the academic year of the student
     */
    public Student(String studentId, String fullName, String department, int year) {
        super(studentId, fullName);
        this.department = department;
        this.year = year;
    }

    /**
     * Returns the department of this student.
     *
     * @return the department code, for example {@code "EE"}
     */
    public String getDepartment() {
        return department;
    }

    /**
     * Returns the academic year of this student.
     *
     * @return the academic year
     */
    public int getYear() {
        return year;
    }

    /**
     * Checks the student part of the event's audience for this student.
     *
     * @param event the event the student wants to join
     * @return {@code true} when the event's audience includes this student
     */
    @Override
    public boolean isEligibleFor(Event event) {
        return event.isStudentEligible(this);
    }

    /**
     * Returns a short readable line for lists and tables, for example
     * {@code "SIT-ST-2029-00145 - Abel Bekele (AI, Year 2)"}.
     *
     * @return the student described in one line
     */
    @Override
    public String describe() {
        return getParticipantId() + " - " + getFullName() + " (" + department + ", Year " + year + ")";
    }

    /**
     * Checks the SIT student ID format using simple string checks.
     *
     * <p>A valid student ID looks like {@code SIT-ST-2029-00145}: the
     * prefix {@code SIT-ST-}, a four-digit cohort year and a five-digit
     * student number, separated by a dash.
     *
     * @param id the ID to check, already uppercased
     * @return {@code ""} when the ID is valid, otherwise a short
     *         explanation of the problem suitable for an error dialog
     */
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

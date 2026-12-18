package com.sitogether.model;

// A participant is anyone who can take part in an event:
// a student or a university staff member.
// This abstract class keeps the common information (ID and name) in one place,
// while each subclass defines its own extra details and its own eligibility rule.
public abstract class Participant {
    private String participantId;
    private String fullName;

    public Participant(String participantId, String fullName) {
        this.participantId = participantId;
        this.fullName = fullName;
    }

    public String getParticipantId() {
        return participantId;
    }

    public String getFullName() {
        return fullName;
    }

    // Decides whether this participant is allowed to join the given event.
    // Students and staff follow different rules, so each subclass overrides this.
    public abstract boolean isEligibleFor(Event event);

    // A short readable line used in lists, for example:
    // "SIT-ST-2029-00145 - Abel Bekele (AI, Year 2)"
    public abstract String describe();
}

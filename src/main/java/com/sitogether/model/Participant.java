package com.sitogether.model;

/**
 * A participant is anyone who can take part in an event: a student or
 * a university staff member.
 *
 * <p>This abstract class keeps the common information (ID and name) in
 * one place, while each subclass defines its own extra details and its
 * own eligibility rule. Both subclasses are full participants for the
 * registration logic, which is why the managers work with this type
 * instead of the concrete classes.
 */
public abstract class Participant {
    private String participantId;
    private String fullName;

    /**
     * Creates a participant with an ID and a name.
     *
     * @param participantId the unique SIT ID of the participant
     * @param fullName the full name shown in lists and messages
     */
    public Participant(String participantId, String fullName) {
        this.participantId = participantId;
        this.fullName = fullName;
    }

    /**
     * Returns the unique SIT ID of this participant.
     *
     * @return the participant ID
     */
    public String getParticipantId() {
        return participantId;
    }

    /**
     * Returns the full name of this participant.
     *
     * @return the full name
     */
    public String getFullName() {
        return fullName;
    }

    /**
     * Decides whether this participant is allowed to join the given event.
     *
     * <p>Students and staff follow different rules, so each subclass
     * overrides this method and delegates to the matching audience
     * check of the event.
     *
     * @param event the event the participant wants to join
     * @return {@code true} when the participant is inside the event's audience
     */
    public abstract boolean isEligibleFor(Event event);

    /**
     * Returns a short readable line for lists and tables, for example
     * {@code "SIT-ST-2029-00145 - Abel Bekele (AI, Year 2)"}.
     *
     * @return the participant described in one line
     */
    public abstract String describe();
}

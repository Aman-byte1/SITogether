package com.sitogether.model;

/**
 * An invited guest speaker for an event.
 *
 * <p>Speakers are not users of the application; they are information
 * stored with an event (four columns of the event row in the
 * database). The contact details are private: only coordinators and
 * administrators can see them, never students.
 */
public class GuestSpeaker {
    private String name;
    private String organization;
    private String topic;
    private String contact;

    /**
     * Creates a guest speaker with all details shown on the event.
     *
     * @param name the full name of the speaker
     * @param organization the organization the speaker represents
     * @param topic the topic of the presentation
     * @param contact the private contact (email or phone), only visible to staff
     */
    public GuestSpeaker(String name, String organization, String topic, String contact) {
        this.name = name;
        this.organization = organization;
        this.topic = topic;
        this.contact = contact;
    }

    /**
     * Returns the full name of the speaker.
     *
     * @return the speaker's name
     */
    public String getName() { return name; }

    /**
     * Returns the organization the speaker represents.
     *
     * @return the speaker's organization
     */
    public String getOrganization() { return organization; }

    /**
     * Returns the topic of the speaker's presentation.
     *
     * @return the presentation topic
     */
    public String getTopic() { return topic; }

    /**
     * Returns the private contact of the speaker.
     *
     * @return the contact details; participants never see this value
     */
    public String getContact() { return contact; }
}

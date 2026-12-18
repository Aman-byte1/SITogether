package com.sitogether.model;

// An invited guest speaker for an event.
// Speakers are not users of the application; they are just information
// stored with the event. Contact details are private: only coordinators
// and administrators can see them, never students.
public class GuestSpeaker {
    private String name;
    private String organization;
    private String topic;
    private String contact;

    public GuestSpeaker(String name, String organization, String topic, String contact) {
        this.name = name;
        this.organization = organization;
        this.topic = topic;
        this.contact = contact;
    }

    public String getName() { return name; }
    public String getOrganization() { return organization; }
    public String getTopic() { return topic; }
    public String getContact() { return contact; }
}

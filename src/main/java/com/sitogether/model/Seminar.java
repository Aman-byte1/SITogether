package com.sitogether.model;

public class Seminar extends Event {
    private String speaker;
    private boolean requiresRegistration;

    public Seminar(String eventId, String title, String description, EventScope scope, EventStatus status, ParticipationType participationType, int capacity, String speaker, boolean requiresRegistration) {
        super(eventId, title, description, scope, status, participationType, capacity);
        this.speaker = speaker;
        this.requiresRegistration = requiresRegistration;
    }

    public String getSpeaker() {
        return speaker;
    }

    public boolean isRequiresRegistration() {
        return requiresRegistration;
    }
}
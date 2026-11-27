package com.sitogether.model;

import com.sitogether.enums.EventScope;
import com.sitogether.enums.EventStatus;
import com.sitogether.enums.ParticipationType;

public class Event {
    private String eventId;
    private String title;
    private String description;
    private EventScope scope;
    private EventStatus status;
    private ParticipationType participationType;
    private int capacity;
    private int enrolledCount;

    public Event(String eventId, String title, String description, EventScope scope, EventStatus status, ParticipationType participationType, int capacity) {
        this.eventId = eventId;
        this.title = title;
        this.description = description;
        this.scope = scope;
        this.status = status;
        this.participationType = participationType;
        this.capacity = capacity;
        this.enrolledCount = 0;
    }

    public String getEventId() {
        return eventId;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public EventScope getScope() {
        return scope;
    }

    public EventStatus getStatus() {
        return status;
    }

    public ParticipationType getParticipationType() {
        return participationType;
    }

    public int getCapacity() {
        return capacity;
    }

    public int getAvailableSeats() {
        return capacity - enrolledCount;
    }

    public void enroll() {
        if (enrolledCount < capacity) {
            enrolledCount++;
        }
    }

    public void setStatus(EventStatus status) {
        this.status = status;
    }

    public void cancel() {
        status = EventStatus.CANCELLED;
    }
}
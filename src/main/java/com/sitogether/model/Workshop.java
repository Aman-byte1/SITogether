package com.sitogether.model;

import com.sitogether.enums.EventScope;
import com.sitogether.enums.EventStatus;
import com.sitogether.enums.ParticipationType;

public class Workshop extends Event {
    private int durationHours;
    private String materialsProvided;

    public Workshop(String eventId, String title, String description, EventScope scope, EventStatus status, ParticipationType participationType, int capacity, int durationHours, String materialsProvided) {
        super(eventId, title, description, scope, status, participationType, capacity);
        this.durationHours = durationHours;
        this.materialsProvided = materialsProvided;
    }

    public int getDurationHours() {
        return durationHours;
    }

    public String getMaterialsProvided() {
        return materialsProvided;
    }
}
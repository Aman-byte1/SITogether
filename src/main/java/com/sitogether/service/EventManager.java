package com.sitogether.service;

import com.sitogether.model.Event;
import com.sitogether.model.EventScope;
import com.sitogether.model.EventStatus;
import com.sitogether.model.ParticipationType;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class EventManager {
    private List<Event> events;

    public EventManager() {
        this.events = new ArrayList<>();
    }

    public void createEvent(String title, String description, EventScope scope, EventStatus status, ParticipationType participationType, int capacity) {
        String eventId = UUID.randomUUID().toString();
        Event event = new Event(eventId, title, description, scope, status, participationType, capacity);
        events.add(event);
    }

    public Event getEventById(String eventId) {
        for (Event event : events) {
            if (event.getEventId().equals(eventId)) {
                return event;
            }
        }
        return null;
    }

    public List<Event> getAllEvents() {
        return new ArrayList<>(events);
    }

    public List<Event> getEventsByScope(EventScope scope) {
        List<Event> filteredEvents = new ArrayList<>();
        for (Event event : events) {
            if (event.getScope() == scope) {
                filteredEvents.add(event);
            }
        }
        return filteredEvents;
    }

    public boolean updateEventStatus(String eventId, EventStatus newStatus) {
        Event event = getEventById(eventId);
        if (event != null) {
            event.setStatus(newStatus);
            return true;
        }
        return false;
    }

    public int getEventCountByStatus(EventStatus status) {
        int count = 0;
        for (Event event : events) {
            if (event.getStatus() == status) {
                count++;
            }
        }
        return count;
    }
}
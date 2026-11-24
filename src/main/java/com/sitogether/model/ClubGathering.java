package com.sitogether.model;

public class ClubGathering extends Event {
    private String clubName;
    private int maxMembers;

    public ClubGathering(String eventId, String title, String description, EventScope scope, EventStatus status, ParticipationType participationType, int capacity, String clubName, int maxMembers) {
        super(eventId, title, description, scope, status, participationType, capacity);
        this.clubName = clubName;
        this.maxMembers = maxMembers;
    }

    public String getClubName() {
        return clubName;
    }

    public int getMaxMembers() {
        return maxMembers;
    }
}
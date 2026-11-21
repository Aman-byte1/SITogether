package com.sitogether.model;

public class GuestSpeaker {
    private String name;
    private String specialization;
    private String affiliation;

    public GuestSpeaker(String name, String specialization, String affiliation) {
        this.name = name;
        this.specialization = specialization;
        this.affiliation = affiliation;
    }

    public String getName() {
        return name;
    }

    public String getSpecialization() {
        return specialization;
    }

    public String getAffiliation() {
        return affiliation;
    }
}
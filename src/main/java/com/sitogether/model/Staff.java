package com.sitogether.model;

public class Staff {
    private String name;
    private String email;
    private String staffId;

    public Staff(String name, String email, String staffId) {
        this.name = name;
        this.email = email;
        this.staffId = staffId;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public String getStaffId() {
        return staffId;
    }
}
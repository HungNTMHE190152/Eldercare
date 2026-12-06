package com.eldercare.dto;

public record ManagedUser(int id, String name, String email, String status, String role, String position) {
    public int getId() { return id; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public String getStatus() { return status; }
    public String getRole() { return role; }
    public String getPosition() { return position; }
}

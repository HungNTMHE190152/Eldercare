package com.eldercare.model;

public record Account(int id, String fullName, Role role, String position) {
    public int getId() { return id; }
    public String getFullName() { return fullName; }
    public Role getRole() { return role; }

    public boolean isAdmissionsOperator() {
        return role == Role.FAMILY || role == Role.MANAGER
                || role == Role.STAFF && (position == null || position.isBlank() || "Receptionist".equalsIgnoreCase(position));
    }

    public boolean isCashier() {
        return role == Role.STAFF && "Cashier".equalsIgnoreCase(position);
    }

    public boolean isCareWorker() {
        return role == Role.STAFF && ("Caregiver".equalsIgnoreCase(position) || "Nurse".equalsIgnoreCase(position));
    }

    public boolean isVideoCallStaff() {
        return role == Role.STAFF && !"Cashier".equalsIgnoreCase(position);
    }

    public boolean isVideoCallParticipant() {
        return role == Role.FAMILY || role == Role.ELDERLY || isVideoCallStaff();
    }
}

package com.eldercare.model;

public record Account(int id, String fullName, Role role, String position) {
    public int getId() { return id; }
    public String getFullName() { return fullName; }
    public Role getRole() { return role; }

    public boolean isAdmissionsOperator() {
        return role == Role.FAMILY || role == Role.MANAGER
                || role == Role.STAFF && (position == null || position.isBlank() || "Receptionist".equalsIgnoreCase(position));
    }

    public boolean isAdmissionsViewer() {
        return isAdmissionsOperator() || role == Role.ELDERLY;
    }

    public boolean canViewMedicalDocument() {
        return isAdmissionsViewer() || role == Role.DOCTOR || isNurse();
    }

    public boolean isCashier() {
        return role == Role.STAFF && "Cashier".equalsIgnoreCase(position);
    }

    public boolean isNurse() {
        return role == Role.STAFF && "Nurse".equalsIgnoreCase(position);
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

    /** Name of this person's area on the start page: the position for staff, otherwise the role. */
    public String getAreaLabel() {
        return isNurse() ? "Điều dưỡng" : isCareWorker() ? "Chăm sóc" : isCashier() ? "Thu ngân"
                : role == Role.STAFF ? "Tiếp nhận" : role.getLabel();
    }

    /** One line on the start page saying what this person does here. */
    public String getDescription() {
        if (role != Role.STAFF) {
            return role.getDescription();
        }
        return isNurse() ? "Cho cư dân uống thuốc đúng giờ, nhận thuốc từ gia đình và đo chỉ số sức khỏe trước giờ khám."
                : isCareWorker() ? "Thực hiện các công việc chăm sóc được giao trong ca của bạn."
                : isCashier() ? "Lập hóa đơn ban đầu và ghi nhận khoản gia đình đã đóng trước khi cư dân vào ở."
                : "Xác minh hồ sơ lưu trú, giữ giường, lập hợp đồng và tiếp nhận cư dân vào ở.";
    }
}

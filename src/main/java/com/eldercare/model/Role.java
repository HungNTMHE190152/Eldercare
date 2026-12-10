package com.eldercare.model;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

public enum Role {
    ADMINISTRATOR("Quản trị viên", "Cấp tài khoản cho nhân sự và cư dân, khóa hoặc mở khóa khi cần."),
    MANAGER("Quản lý", "Duyệt hồ sơ lưu trú và hợp đồng, đặt lịch khám và chốt kế hoạch chăm sóc."),
    STAFF("Nhân viên", "Hỗ trợ gia đình làm thủ tục và chăm sóc cư dân theo phân công."),
    FAMILY("Người thân", "Theo dõi hồ sơ lưu trú, kế hoạch chăm sóc và đơn thuốc của người thân tại trung tâm."),
    DOCTOR("Bác sĩ", "Khám và theo dõi sức khỏe cư dân."),
    ELDERLY("Cư dân", "Xem thông tin cá nhân và thông báo của bạn tại trung tâm.");

    private final String label;
    private final String description;

    Role(String label, String description) {
        this.label = label;
        this.description = description;
    }

    public String getLabel() { return label; }
    public String getDescription() { return description; }
    public String path() { return "/portal/" + name().toLowerCase(Locale.ROOT); }

    public static Optional<Role> fromDatabase(String name) {
        return Arrays.stream(values()).filter(role -> role.name().equalsIgnoreCase(name)).findFirst();
    }
}

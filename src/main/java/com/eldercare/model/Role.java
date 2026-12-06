package com.eldercare.model;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public enum Role {
    ADMINISTRATOR("Quản trị viên", "Tài khoản và phân quyền hệ thống.",
            "Cấp tài khoản cho nhân sự nội bộ", "Quản lý vai trò và quyền truy cập", "Khóa hoặc mở khóa tài khoản"),
    MANAGER("Quản lý", "Điều phối các nghiệp vụ vận hành và chăm sóc tại trung tâm.",
            "Xét duyệt yêu cầu lưu trú", "Phê duyệt hợp đồng và kế hoạch chăm sóc", "Xác nhận và công bố nhật ký chăm sóc"),
    STAFF("Nhân viên", "Hỗ trợ gia đình làm thủ tục và chăm sóc cư dân theo phân công.",
            "Xác minh hồ sơ và tiếp nhận cư dân", "Trao đổi về phòng, giường và chuẩn bị hợp đồng", "Thực hiện công việc và ghi nhật ký chăm sóc"),
    FAMILY("Người thân", "Theo dõi quá trình chăm sóc người thân tại trung tâm.",
            "Chủ động đăng ký lưu trú và xác nhận hợp đồng", "Theo dõi nhật ký và góp ý kế hoạch chăm sóc", "Đăng ký lịch thăm hoặc gọi video"),
    DOCTOR("Bác sĩ", "Khám và theo dõi sức khỏe cư dân.",
            "Thực hiện khám và ghi nhận kết quả", "Đưa ra chỉ định chăm sóc và lập đơn thuốc", "Giải thích đơn thuốc cho người thân"),
    ELDERLY("Cư dân", "Thông tin cá nhân và lịch sinh hoạt tại trung tâm.",
            "Xem thông tin cá nhân", "Theo dõi lịch sinh hoạt và chăm sóc", "Tham gia cuộc gọi video theo lịch");

    private final String label;
    private final String description;
    private final List<String> responsibilities;

    Role(String label, String description, String... responsibilities) {
        this.label = label;
        this.description = description;
        this.responsibilities = List.of(responsibilities);
    }

    public String getLabel() { return label; }
    public String getDescription() { return description; }
    public List<String> getResponsibilities() { return responsibilities; }
    public String path() { return "/portal/" + name().toLowerCase(Locale.ROOT); }

    public static Optional<Role> fromDatabase(String name) {
        return Arrays.stream(values()).filter(role -> role.name().equalsIgnoreCase(name)).findFirst();
    }
}

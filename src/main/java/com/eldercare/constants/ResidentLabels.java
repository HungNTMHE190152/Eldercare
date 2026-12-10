package com.eldercare.constants;

import java.util.Map;

public final class ResidentLabels {
    public static final Map<String, String> TYPES = Map.of(
            "EXTENSION", "Gia hạn lưu trú", "TRANSFER", "Chuyển phòng", "DISCHARGE", "Kết thúc lưu trú");
    public static final Map<String, String> STATUS = Map.of(
            "PENDING", "Chờ quản lý xét duyệt", "APPROVED", "Đã duyệt · chờ Staff",
            "REJECTED", "Đã từ chối", "COMPLETED", "Đã hoàn tất", "CANCELLED", "Đã hủy",
            "ACTIVE", "Đang lưu trú", "TRANSFERRED", "Đã chuyển phòng", "ENDED", "Đã kết thúc");

    private ResidentLabels() {}
}

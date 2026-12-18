package com.eldercare.constants;

import java.util.Map;

public final class ResidentLabels {
    public static final Map<String, String> TYPES = Map.of(
            "EXTENSION", "Gia hạn lưu trú", "TRANSFER", "Chuyển phòng", "DISCHARGE", "Kết thúc lưu trú");
    public static final Map<String, String> STATUS = Map.ofEntries(
            Map.entry("PENDING", "Chờ quản lý xét duyệt"), Map.entry("APPROVED", "Đã duyệt · chờ Staff"),
            Map.entry("REJECTED", "Đã từ chối"), Map.entry("COMPLETED", "Đã hoàn tất"), Map.entry("CANCELLED", "Đã hủy"),
            Map.entry("UNDER_REVIEW", "Chờ duyệt giường"), Map.entry("AWAITING_FAMILY", "Chờ gia đình xác nhận"),
            Map.entry("AWAITING_PAYMENT", "Chờ thanh toán"),
            Map.entry("ACTIVE", "Đang lưu trú"), Map.entry("TRANSFERRED", "Đã chuyển phòng"), Map.entry("ENDED", "Đã kết thúc"));

    private ResidentLabels() {}
}

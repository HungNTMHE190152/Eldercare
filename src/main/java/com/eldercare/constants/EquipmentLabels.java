package com.eldercare.constants;

import java.util.List;
import java.util.Map;

public final class EquipmentLabels {
    public static final List<String> CATEGORIES = List.of("Xe lăn", "Giường y tế", "Máy đo huyết áp",
            "Máy đo SpO2", "Nhiệt kế", "Máy đo đường huyết", "Thiết bị hỗ trợ vận động", "Điều hòa",
            "Thiết bị phòng cháy chữa cháy", "Thiết bị sinh hoạt khác");
    public static final Map<String, String> STATUS = Map.of(
            "AVAILABLE", "Sẵn sàng", "IN_USE", "Đang sử dụng", "OUT_OF_SERVICE", "Tạm ngưng sử dụng",
            "RETIRED", "Ngừng sử dụng");
    public static final Map<String, String> ISSUE_STATUS = Map.of(
            "PENDING", "Mới báo · chờ tiếp nhận", "IN_PROGRESS", "Đang xử lý / sửa chữa",
            "WAITING_INSPECTION", "Chờ kiểm tra an toàn", "RESOLVED", "Đã xác nhận xử lý");
    public static final Map<String, String> ISSUE_PRIORITY = Map.of(
            "LOW", "Thấp", "MEDIUM", "Trung bình", "HIGH", "Cao", "CRITICAL", "Khẩn cấp");
    public static final List<String> ISSUE_PRIORITIES = List.of("LOW", "MEDIUM", "HIGH", "CRITICAL");

    private EquipmentLabels() {}
}

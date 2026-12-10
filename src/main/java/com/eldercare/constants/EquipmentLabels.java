package com.eldercare.constants;

import java.util.List;
import java.util.Map;

public final class EquipmentLabels {
    public static final List<String> CATEGORIES = List.of("Xe lăn", "Giường y tế", "Máy đo huyết áp",
            "Máy đo SpO2", "Nhiệt kế", "Máy đo đường huyết", "Thiết bị hỗ trợ vận động", "Điều hòa",
            "Thiết bị phòng cháy chữa cháy", "Thiết bị sinh hoạt khác");
    public static final Map<String, String> STATUS = Map.of(
            "AVAILABLE", "Sẵn sàng", "IN_USE", "Đang sử dụng", "OUT_OF_SERVICE", "Tạm ngưng sử dụng",
            "MAINTENANCE", "Đang bảo trì", "RETIRED", "Ngừng sử dụng",
            "REPORTED", "Chờ điều phối", "ASSIGNED", "Đang xử lý", "REVIEW", "Chờ Manager kiểm tra",
            "COMPLETED", "Đã hoàn tất");
    public static final Map<String, String> EVENTS = Map.of("REPORT", "Báo sự cố", "ASSIGN", "Giao sửa chữa",
            "REPAIR", "Gửi kết quả sửa chữa", "REWORK", "Yêu cầu sửa lại", "APPROVE", "Xác nhận kết quả");

    private EquipmentLabels() {}
}

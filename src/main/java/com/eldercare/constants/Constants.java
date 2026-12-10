package com.eldercare.constants;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Fixed values shared by controllers, services and views: input limits, allowed choices and status labels.
 */
public final class Constants {
    private Constants() {}

    // Input limits
    public static final Pattern EMAIL = Pattern.compile("[^\\s@]+@[^\\s@]+\\.[^\\s@]+");
    public static final int MAX_NAME = 150;
    public static final int MAX_EMAIL = 254;
    public static final int MAX_PHONE = 20;
    public static final int MIN_PASSWORD = 15;
    public static final int MAX_PASSWORD = 128;
    public static final Pattern OTP = Pattern.compile("[0-9]{6}");

    // SQL Server error codes for a duplicate unique key
    public static final Set<Integer> DUPLICATE_KEY_ERRORS = Set.of(2601, 2627);

    // Accounts
    public static final List<String> POSITIONS = List.of("Receptionist", "Cashier", "Caregiver", "Nurse");
    public static final Map<String, String> POSITION_LABELS = Map.of(
            "Receptionist", "Tiếp nhận", "Cashier", "Thu ngân", "Caregiver", "Chăm sóc", "Nurse", "Điều dưỡng");
    public static final Map<String, String> ROLE_LABELS = Map.of(
            "Administrator", "Quản trị viên", "Manager", "Quản lý", "Staff", "Nhân viên",
            "Doctor", "Bác sĩ", "Family", "Người thân", "Elderly", "Cư dân");
    public static final List<String> INTERNAL_ROLES = List.of("Staff", "Manager", "Doctor");

    // Admissions
    public static final Set<String> GENDERS = Set.of("Nam", "Nữ", "Khác");
    public static final Map<String, String> ADMISSION_STATUS_LABELS = Map.ofEntries(
            Map.entry("PENDING", "Chờ xác minh hồ sơ"),
            Map.entry("NEEDS_DOCUMENTS", "Cần bổ sung giấy tờ"),
            Map.entry("UNDER_REVIEW", "Chờ quản lý xét duyệt"),
            Map.entry("REJECTED", "Yêu cầu bị từ chối"),
            Map.entry("APPROVED", "Đã duyệt · chờ chọn giường"),
            Map.entry("ROOM_SELECTED", "Đã giữ giường · chờ hợp đồng"),
            Map.entry("WAITING_CONTRACT_APPROVAL", "Chờ duyệt hợp đồng"),
            Map.entry("CONTRACT_CHANGES", "Cần chỉnh sửa hợp đồng"),
            Map.entry("WAITING_CONFIRMATION", "Chờ người thân xác nhận"),
            Map.entry("CONFIRMED", "Đã xác nhận · chờ check-in"),
            Map.entry("ADMITTED", "Đã tiếp nhận"),
            Map.entry("CANCELLED", "Đã hủy"));
    /** Statuses a manager cannot see because staff have not verified the documents yet. */
    public static final Set<String> UNVERIFIED_ADMISSIONS = Set.of("PENDING", "NEEDS_DOCUMENTS");

    // Initial payment
    public static final Set<String> PAYMENT_METHODS = Set.of("CASH", "BANK_TRANSFER");
    public static final Pattern AMOUNT = Pattern.compile("[0-9]{1,12}");

    // Care planning
    public static final Map<String, String> CARE_PLAN_STATUS_LABELS = Map.of(
            "DRAFT", "Bản nháp", "WAITING_FEEDBACK", "Chờ gia đình phản hồi",
            "REVISION_REQUIRED", "Gia đình đã góp ý", "FAMILY_ACCEPTED", "Gia đình không có thêm góp ý",
            "CONFIRMED", "Đã xác nhận · chờ phân công", "ACTIVE", "Đang thực hiện", "SUPERSEDED", "Phiên bản trước");
    public static final Set<String> TASK_TYPES = Set.of("DAILY_CARE", "NURSING");

    // Scheduled video calls (SW05)
    public static final Map<String, String> VIDEO_CALL_STATUS_LABELS = Map.of(
            "PENDING", "Chờ sắp xếp",
            "SCHEDULED", "Đã lên lịch",
            "IN_PROGRESS", "Đang gọi",
            "COMPLETED", "Đã hoàn thành",
            "CANCELLED", "Đã hủy",
            "MISSED", "Bỏ lỡ cuộc gọi");
}

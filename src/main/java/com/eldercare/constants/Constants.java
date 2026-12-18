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
    public static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}");
    public static final int MAX_NAME = 150;
    public static final int MAX_EMAIL = 254;
    public static final int MAX_PHONE = 20;
    /** 2-150 letters, spaces and . ' - (a title such as "BS." is allowed), starting with a letter. */
    public static final Pattern PERSON_NAME = Pattern.compile("\\p{L}[\\p{L}\\p{M} .'-]{1,149}");
    /** Vietnamese number: 0 or +84, then 9 digits (mobile) or 10 digits (landline), not starting with 0. */
    public static final Pattern PHONE = Pattern.compile("(0|\\+84)[1-9][0-9]{8,9}");
    public static final Pattern CCCD = Pattern.compile("[0-9]{12}");
    public static final int MIN_PASSWORD = 8;
    public static final int MAX_PASSWORD = 128;
    public static final int OTP_LENGTH = 6;
    public static final int OTP_VALID_MINUTES = 10;
    public static final Pattern OTP = Pattern.compile("[0-9]{" + OTP_LENGTH + "}");

    // SQL Server error codes for a duplicate unique key
    public static final Set<Integer> DUPLICATE_KEY_ERRORS = Set.of(2601, 2627);

    // Accounts
    public static final List<String> POSITIONS = List.of("Receptionist", "Cashier", "Caregiver", "Nurse");
    public static final Map<String, String> POSITION_LABELS = Map.of(
            "Receptionist", "Tiếp nhận", "Cashier", "Thu ngân", "Caregiver", "Chăm sóc", "Nurse", "Điều dưỡng");
    public static final Map<String, String> ROLE_LABELS = Map.of(
            "Administrator", "Quản trị viên", "Manager", "Quản lý", "Staff", "Nhân viên",
            "Doctor", "Bác sĩ", "Family", "Người thân", "Elderly", "Người già");
    public static final List<String> INTERNAL_ROLES = List.of("Staff", "Manager", "Doctor");

    // Admissions
    public static final int BED_RESERVATION_HOURS = 72;
    public static final int VAT_PERCENT = 10;
    public static final int MIN_ELDERLY_AGE = 50;
    public static final int MAX_ELDERLY_AGE = 120;
    public static final int MAX_FUTURE_ADMISSION_MONTHS = 12;
    public static final List<String> FIXED_BUILDINGS = List.of("Tòa A", "Tòa B");
    public static final List<Integer> FIXED_FLOORS = List.of(1, 2, 3);
    public static final List<Integer> STAY_TERM_MONTHS = List.of(1, 2, 3, 6, 12);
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
            Map.entry("CONFIRMED", "Đã xác nhận · chờ tiếp nhận vào ở"),
            Map.entry("ADMITTED", "Đã tiếp nhận"),
            Map.entry("CANCELLED", "Đã hủy"));
    /** Statuses a manager cannot see because staff have not verified the documents yet. */
    public static final Set<String> UNVERIFIED_ADMISSIONS = Set.of("PENDING", "NEEDS_DOCUMENTS");
    public static final Map<String, String> TRANSFER_STATUS_LABELS = Map.of(
            "PENDING", "Chờ nhân viên chọn giường",
            "UNDER_REVIEW", "Chờ quản lý duyệt",
            "AWAITING_FAMILY", "Chờ gia đình / cư dân xác nhận",
            "AWAITING_PAYMENT", "Chờ thanh toán nâng cấp",
            "APPROVED", "Đã đổi phòng",
            "REJECTED", "Đã từ chối",
            "CANCELLED", "Đã hủy");

    // Initial payment
    public static final Set<String> PAYMENT_METHODS = Set.of("CASH", "BANK_TRANSFER");
    public static final Pattern AMOUNT = Pattern.compile("[0-9]{1,12}");

    // Care planning
    public static final Map<String, String> CARE_PLAN_STATUS_LABELS = Map.of(
            "DRAFT", "Bản nháp", "WAITING_FEEDBACK", "Chờ gia đình phản hồi",
            "REVISION_REQUIRED", "Gia đình đã góp ý", "FAMILY_ACCEPTED", "Gia đình không có thêm góp ý",
            "CONFIRMED", "Đã xác nhận · chờ phân công", "ACTIVE", "Đang thực hiện", "SUPERSEDED", "Phiên bản trước",
            "COMPLETED", "Đã hoàn tất", "CANCELLED", "Đã hủy");
    public static final Map<String, String> CARE_TASK_STATUS_LABELS = Map.of(
            "PENDING", "Chưa thực hiện", "IN_PROGRESS", "Đang thực hiện", "COMPLETED", "Đã hoàn thành",
            "NOT_COMPLETED", "Chưa hoàn thành", "DEFERRED", "Đề nghị chuyển ca", "CANCELLED", "Đã hủy");
    public static final Map<String, String> CARE_TASK_TYPE_LABELS = Map.of(
            "DAILY_CARE", "Chăm sóc hằng ngày", "NURSING", "Điều dưỡng");
    public static final List<String> CARE_CATEGORIES = List.of(
            "MEAL", "PERSONAL_CARE", "MOBILITY", "EXERCISE", "RECREATION", "REST",
            "MEDICATION", "HEALTH", "MENTAL", "OTHER");
    public static final Map<String, String> CARE_CATEGORY_LABELS = Map.ofEntries(
            Map.entry("MEAL", "Ăn uống"), Map.entry("PERSONAL_CARE", "Vệ sinh cá nhân"),
            Map.entry("MOBILITY", "Di chuyển"), Map.entry("EXERCISE", "Tập thể dục"),
            Map.entry("RECREATION", "Sinh hoạt và giải trí"), Map.entry("REST", "Nghỉ ngơi"),
            Map.entry("MEDICATION", "Sử dụng thuốc"), Map.entry("HEALTH", "Tình trạng sức khỏe"),
            Map.entry("MENTAL", "Tình trạng tinh thần"), Map.entry("OTHER", "Khác"));
    public static final Map<String, String> DAILY_DIARY_STATUS_LABELS = Map.of(
            "DRAFT", "Chờ Staff gửi", "PENDING_REVIEW", "Chờ quản lý kiểm tra",
            "REVISION_REQUIRED", "Cần bổ sung", "APPROVED", "Đã phê duyệt", "PUBLISHED", "Đã công bố");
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

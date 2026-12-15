package com.eldercare.service;

import com.eldercare.constants.CenterTime;
import com.eldercare.constants.Constants;
import com.eldercare.constants.Message;
import com.eldercare.dto.AdmissionChange;
import com.eldercare.dto.AdmissionEnrollment;
import com.eldercare.model.Account;
import com.eldercare.model.Role;
import com.eldercare.repository.AdmissionRepository;
import com.eldercare.utils.AdmissionDocuments;
import com.eldercare.utils.Database;
import com.eldercare.utils.MedicalFormParser;
import com.eldercare.utils.SepayConfig;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.eldercare.utils.Jdbc.transaction;

/**
 * Admission workflow, from the family's request to check-in.
 *
 * <pre>
 * PENDING --verify--> UNDER_REVIEW --approve--> APPROVED --reserve--> ROOM_SELECTED --draft-->
 * WAITING_CONTRACT_APPROVAL --approveContract--> WAITING_CONFIRMATION --confirm--> CONFIRMED --checkIn--> ADMITTED
 * </pre>
 * Side paths: requestDocuments/supplement (NEEDS_DOCUMENTS), reject (REJECTED), reviseContract (CONTRACT_CHANGES).
 */
public final class AdmissionService {
    private static final Set<String> CONTRACT_VISIBLE_TO_FAMILY = Set.of("WAITING_CONFIRMATION", "CONFIRMED", "ADMITTED");
    private static final Set<String> RESERVED_HOLD_STATUSES = Set.of(
            "ROOM_SELECTED", "WAITING_CONTRACT_APPROVAL", "CONTRACT_CHANGES", "WAITING_CONFIRMATION", "CONFIRMED");
    private static final DateTimeFormatter VI_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter VI_DATETIME = DateTimeFormatter.ofPattern("HH:mm · dd/MM/yyyy");
    private static final Pattern REQUEST_REF = Pattern.compile("#([1-9][0-9]{0,8})");
    private static final Pattern SHORT_UUID_CODE = Pattern.compile("^([A-Za-z]{2,4})-([0-9a-fA-F]{6})[0-9a-fA-F]{2}-[0-9a-fA-F-]{20,}$");

    private final AdmissionRepository admissions = new AdmissionRepository();
    private final AdmissionPaymentService payments = new AdmissionPaymentService();

    // ---- Reading ----

    /** Families see their own requests, elderly see theirs, managers see verified ones, staff see all. */
    public List<Map<String, Object>> list(Account account) throws SQLException {
        try (var connection = Database.connect()) {
            var rows = switch (account.role()) {
                case FAMILY -> admissions.listByFamily(connection, account.id());
                case ELDERLY -> admissions.listByElderlyUser(connection, account.id());
                case MANAGER -> admissions.listVerified(connection);
                case STAFF -> admissions.listAll(connection);
                default -> throw new SecurityException();
            };
            LocalDateTime now = LocalDateTime.now(CenterTime.ZONE);
            for (var row : rows) {
                String st = (String) row.get("status");
                boolean completedStay = "ADMITTED".equals(st) && "COMPLETED".equals(row.get("stayStatus"));
                String nextStep = completedStay ? "Đã xuất viện · Giường đã trống" : nextActorLabel(st);
                row.put("nextStep", nextStep);
                String[] parts = nextStepParts(st, completedStay);
                row.put("nextActor", parts[0]);
                row.put("nextAction", parts[1]);
                LocalDateTime heldUntil = toLocalDateTime(row.get("reservedUntil"));
                row.put("reservationExpired", RESERVED_HOLD_STATUSES.contains(st)
                        && "RESERVED".equals(row.get("stayStatus"))
                        && heldUntil != null && now.isAfter(heldUntil));
                enrichDisplayFields(row);
            }
            return rows;
        }
    }

    public static String formatRoomTypeVi(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if (normalized.equals("STANDARD / STANDARD") || normalized.equals("STANDARD")) {
            return "Phòng tiêu chuẩn (Standard)";
        }
        if (normalized.equals("DELUXE / DELUXE") || normalized.equals("DELUXE")) {
            return "Phòng cao cấp (Deluxe)";
        }
        if (normalized.equals("LUXURY / LUXURY") || normalized.equals("LUXURY")) {
            return "Phòng hạng sang (Luxury)";
        }
        String[] parts = raw.split("\\s*/\\s*");
        var out = new ArrayList<String>(parts.length);
        for (String part : parts) {
            String key = part.trim().toUpperCase(Locale.ROOT);
            out.add(switch (key) {
                case "SINGLE" -> "Phòng đơn";
                case "DOUBLE" -> "Phòng đôi";
                case "TRIPLE" -> "Phòng 3 giường";
                case "QUAD" -> "Phòng 4 giường";
                case "TWIN" -> "Phòng 2 giường";
                case "SHARED", "MULTI" -> "Phòng ghép";
                case "STANDARD" -> "Tiêu chuẩn";
                case "PREMIUM" -> "Cao cấp";
                case "DELUXE" -> "Cao cấp (Deluxe)";
                case "LUXURY" -> "Hạng sang (Luxury)";
                case "VIP" -> "VIP";
                default -> part.trim();
            });
        }
        return String.join(" · ", out);
    }

    public static String formatDateVi(Object value) {
        if (value == null) {
            return "";
        }
        String text = value.toString().trim();
        if (text.length() >= 10) {
            try {
                return LocalDate.parse(text.substring(0, 10)).format(VI_DATE);
            } catch (RuntimeException ignored) {
                return text;
            }
        }
        return text;
    }

    public static String shortCode(String code) {
        if (code == null || code.isBlank()) {
            return "";
        }
        Matcher m = SHORT_UUID_CODE.matcher(code.trim());
        if (m.matches()) {
            return (m.group(1) + "-" + m.group(2)).toUpperCase(Locale.ROOT);
        }
        return code;
    }

    public static String formatServiceVi(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "basic daily care" -> "Chăm sóc sinh hoạt hằng ngày";
            case "nursing care" -> "Chăm sóc điều dưỡng 24/7";
            case "physical rehabilitation" -> "Vật lý trị liệu & phục hồi";
            case "special nutrition" -> "Chế độ dinh dưỡng chuyên biệt";
            case "guided excursions & travel" -> "Du lịch & dã ngoại định kỳ";
            case "wellness & therapeutic spa" -> "Xông hơi, massage & thư giãn";
            case "hospital escort & transport" -> "Xe đưa đón & hộ tống khám viện";
            case "social clubs & recreation" -> "Câu lạc bộ & giải trí tinh thần";
            default -> raw.trim();
        };
    }

    public static String cleanPersonName(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.replaceAll("\\s*\\((?:Người thân|Family|Nhân viên|Quản lý|Thu ngân)\\)\\s*$", "").trim();
    }

    private static void enrichDisplayFields(Map<String, Object> row) {
        if (row.get("roomTypeName") instanceof String custom && !custom.isBlank()) {
            row.put("roomTypeVi", custom);
        } else if (row.get("roomType") instanceof String rt) {
            row.put("roomTypeVi", formatRoomTypeVi(rt));
        }
        if (row.get("roomTypeVi") instanceof String rtv && !rtv.isBlank()) {
            int sep = rtv.indexOf(" · ");
            if (sep > 0) {
                row.put("roomTierLine", rtv.substring(0, sep).trim());
                row.put("roomBedLine", rtv.substring(sep + 3).trim());
            } else {
                row.put("roomTierLine", rtv.trim());
                row.put("roomBedLine", "");
            }
        }
        if (row.get("family") instanceof String fam) {
            row.put("familyClean", cleanPersonName(fam));
        }
        if (row.get("birth") != null) {
            row.put("birthVi", formatDateVi(row.get("birth")));
        }
        if (row.get("starts") != null) {
            row.put("startsVi", formatDateVi(row.get("starts")));
        }
        if (row.get("ends") != null) {
            row.put("endsVi", formatDateVi(row.get("ends")));
        }
        if (row.get("starts") != null && row.get("ends") != null) {
            try {
                LocalDate s = LocalDate.parse(row.get("starts").toString().substring(0, 10));
                LocalDate e = LocalDate.parse(row.get("ends").toString().substring(0, 10));
                long days = ChronoUnit.DAYS.between(s, e);
                if (days > 0) {
                    row.put("stayDays", days);
                    row.put("stayDurationVi", formatStayDuration(s, e));
                }
            } catch (RuntimeException ignored) {
            }
        }
    }

    public static LocalDate computeEndDate(LocalDate starts, int durationMonths) {
        if (starts == null) {
            throw new IllegalArgumentException(Message.ADMISSION_DATE_INVALID);
        }
        if (!Constants.STAY_TERM_MONTHS.contains(durationMonths)) {
            throw new IllegalArgumentException(Message.ADMISSION_TERM_INVALID);
        }
        return starts.plusMonths(durationMonths);
    }

    public static String formatStayDuration(LocalDate starts, LocalDate ends) {
        if (starts == null || ends == null || !ends.isAfter(starts)) {
            return "";
        }
        for (int months : Constants.STAY_TERM_MONTHS) {
            if (starts.plusMonths(months).equals(ends)) {
                return months == 12 ? "1 năm" : months + " tháng";
            }
        }
        return ChronoUnit.DAYS.between(starts, ends) + " ngày";
    }

    public static int workflowStage(String status) {
        if (status == null) {
            return 0;
        }
        return switch (status) {
            case "PENDING", "NEEDS_DOCUMENTS", "UNDER_REVIEW", "REJECTED" -> 1;
            case "APPROVED" -> 2;
            case "ROOM_SELECTED", "WAITING_CONTRACT_APPROVAL", "CONTRACT_CHANGES" -> 3;
            case "WAITING_CONFIRMATION", "CONFIRMED" -> 4;
            case "ADMITTED" -> 5;
            default -> 0;
        };
    }

    public static String nextActorLabel(String status) {
        if (status == null) {
            return "";
        }
        return switch (status) {
            case "PENDING" -> "Nhân viên · Kiểm tra & duyệt hồ sơ";
            case "NEEDS_DOCUMENTS" -> "Người thân · Bổ sung giấy tờ";
            case "UNDER_REVIEW" -> "Quản lý · Xét duyệt yêu cầu";
            case "REJECTED" -> "Đã từ chối";
            case "APPROVED" -> "Nhân viên · Chọn & giữ giường";
            case "ROOM_SELECTED", "CONTRACT_CHANGES" -> "Nhân viên · Soạn hợp đồng";
            case "WAITING_CONTRACT_APPROVAL" -> "Quản lý · Duyệt hợp đồng";
            case "WAITING_CONFIRMATION" -> "Người thân · Xác nhận hợp đồng";
            case "CONFIRMED" -> "Thanh toán & Tiếp nhận check-in";
            case "ADMITTED" -> "Hoàn tất · Đã tạo lịch khám";
            case "CANCELLED" -> "Đã hủy";
            default -> status;
        };
    }

    private static String[] nextStepParts(String status, boolean completedStay) {
        if (completedStay) {
            return new String[]{"Hoàn tất", "Giường đã trống"};
        }
        if (status == null) {
            return new String[]{"", ""};
        }
        return switch (status) {
            case "PENDING" -> new String[]{"Nhân viên", "Duyệt hồ sơ"};
            case "NEEDS_DOCUMENTS" -> new String[]{"Người thân", "Bổ sung giấy tờ"};
            case "UNDER_REVIEW" -> new String[]{"Quản lý", "Xét duyệt yêu cầu"};
            case "APPROVED" -> new String[]{"Nhân viên", "Chọn & giữ giường"};
            case "ROOM_SELECTED", "CONTRACT_CHANGES" -> new String[]{"Nhân viên", "Soạn hợp đồng"};
            case "WAITING_CONTRACT_APPROVAL" -> new String[]{"Quản lý", "Duyệt hợp đồng"};
            case "WAITING_CONFIRMATION" -> new String[]{"Người thân", "Xác nhận hợp đồng"};
            case "CONFIRMED" -> new String[]{"Gia đình / Thu ngân", "Thanh toán & check-in"};
            case "ADMITTED" -> new String[]{"Hoàn tất", "Đã tạo lịch khám"};
            case "REJECTED", "CANCELLED" -> new String[]{"", ""};
            default -> new String[]{"", status};
        };
    }

    private static String bedConfigTitle(int capacity, String code) {
        return switch (capacity) {
            case 1 -> "Phòng đơn";
            case 2 -> "Phòng đôi";
            case 3 -> "Phòng 3 giường";
            case 4 -> "Phòng 4 giường";
            default -> switch (code == null ? "" : code.trim().toUpperCase(Locale.ROOT)) {
                case "SINGLE" -> "Phòng đơn";
                case "DOUBLE" -> "Phòng đôi";
                case "TRIPLE" -> "Phòng 3 giường";
                case "QUAD" -> "Phòng 4 giường";
                default -> "Phòng " + capacity + " giường";
            };
        };
    }

    private static Map<String, Object> newTierGroup(String key, String title, String badge, String summary) {
        var tier = new LinkedHashMap<String, Object>();
        tier.put("key", key);
        tier.put("title", title);
        tier.put("badge", badge);
        tier.put("summary", summary);
        tier.put("options", new ArrayList<Map<String, Object>>());
        tier.put("totalRooms", 0);
        tier.put("availableBeds", 0);
        tier.put("totalBeds", 0);
        tier.put("minPrice", null);
        tier.put("minCap", Integer.MAX_VALUE);
        tier.put("maxCap", 0);
        return tier;
    }

    /** Returns the stored medical document key if this account (including Doctor/Nurse) is allowed to view it. */
    public String medicalDocumentKey(Account account, int id) throws SQLException {
        if (!account.canViewMedicalDocument()) {
            throw new SecurityException();
        }
        try (var connection = Database.connect()) {
            var row = admissions.findMedicalDocument(connection, id);
            if (row.isEmpty()
                    || account.role() == Role.FAMILY && !row.get("familyId").equals(account.id())
                    || account.role() == Role.ELDERLY && !Integer.valueOf(account.id()).equals(row.get("elderlyUserId"))
                    || account.role() == Role.MANAGER && Constants.UNVERIFIED_ADMISSIONS.contains(row.get("status"))) {
                throw new NoSuchElementException();
            }
            return row.get("medical") instanceof String s ? s : null;
        }
    }

    /** Room types (grouped by quality tier) and active services offered on the request form. */
    @SuppressWarnings("unchecked")
    public Map<String, Object> catalog() throws SQLException {
        try (var connection = Database.connect()) {
            var roomTypes = admissions.roomTypes(connection);
            var tierMap = new LinkedHashMap<String, Map<String, Object>>();
            tierMap.put("STANDARD", newTierGroup("STANDARD", "Phòng tiêu chuẩn", "Standard", "Tiện nghi cơ bản, chi phí hợp lý"));
            tierMap.put("DELUXE", newTierGroup("DELUXE", "Phòng cao cấp", "Deluxe", "Không gian rộng rãi, tiện nghi tốt"));
            tierMap.put("LUXURY", newTierGroup("LUXURY", "Phòng hạng sang", "Luxury", "Riêng tư tối đa, tiện nghi cao cấp"));

            for (var rt : roomTypes) {
                String dn = rt.get("displayName") instanceof String s && !s.isBlank()
                        ? s : formatRoomTypeVi((String) rt.get("label"));
                rt.put("labelVi", dn);
                int cap = rt.get("capacity") instanceof Number n ? n.intValue() : 1;
                String code = rt.get("code") instanceof String c ? c.trim().toUpperCase(Locale.ROOT) : "";
                String quality = rt.get("quality") instanceof String q ? q.trim().toUpperCase(Locale.ROOT) : "STANDARD";
                if ("PREMIUM".equals(quality)) {
                    quality = "DELUXE";
                }
                rt.put("qualityKey", quality);
                rt.put("capacityTitle", bedConfigTitle(cap, code));
                rt.put("capacityBeds", cap);

                var tier = tierMap.computeIfAbsent(quality,
                        k -> newTierGroup(k, formatRoomTypeVi(k), k, "Tiện nghi lưu trú"));
                ((List<Map<String, Object>>) tier.get("options")).add(rt);
                int rooms = rt.get("roomCount") instanceof Number n ? n.intValue() : 0;
                int avail = rt.get("availableBeds") instanceof Number n ? n.intValue() : 0;
                int total = rt.get("totalBeds") instanceof Number n ? n.intValue() : 0;
                tier.put("totalRooms", ((Integer) tier.get("totalRooms")) + rooms);
                tier.put("availableBeds", ((Integer) tier.get("availableBeds")) + avail);
                tier.put("totalBeds", ((Integer) tier.get("totalBeds")) + total);
                BigDecimal price = rt.get("price") instanceof BigDecimal bd ? bd : BigDecimal.ZERO;
                BigDecimal curMin = (BigDecimal) tier.get("minPrice");
                if (curMin == null || price.compareTo(curMin) < 0) {
                    tier.put("minPrice", price);
                }
                tier.put("minCap", Math.min((Integer) tier.get("minCap"), cap));
                tier.put("maxCap", Math.max((Integer) tier.get("maxCap"), cap));
            }

            var roomTiers = new ArrayList<Map<String, Object>>();
            for (var tier : tierMap.values()) {
                var opts = (List<Map<String, Object>>) tier.get("options");
                if (!opts.isEmpty()) {
                    int minC = (Integer) tier.get("minCap");
                    int maxC = (Integer) tier.get("maxCap");
                    tier.put("bedRange", minC == maxC ? minC + " giường" : minC + "–" + maxC + " giường");
                    roomTiers.add(tier);
                }
            }

            var services = admissions.activeServices(connection);
            for (var sv : services) {
                sv.put("labelVi", formatServiceVi((String) sv.get("label")));
            }
            return Map.of(
                    "roomTypes", roomTypes,
                    "roomTiers", roomTiers,
                    "services", services);
        }
    }

    public List<Map<String, Object>> notifications(int family) throws SQLException {
        try (var connection = Database.connect()) {
            return admissions.notifications(connection, family);
        }
    }

    public Map<String, Object> notificationTray(Account account) throws SQLException {
        try (var connection = Database.connect()) {
            var items = admissions.notifications(connection, account.id());
            int unread = admissions.unreadNotificationCount(connection, account.id());
            String basePrefix = account.isCashier() ? "/admissions/payments/" : "/admissions/";
            for (var item : items) {
                String content = item.get("content") instanceof String s ? s : "";
                Matcher m = REQUEST_REF.matcher(content);
                if (m.find()) {
                    item.put("targetUrl", basePrefix + m.group(1));
                }
            }
            return Map.of("items", items, "unread", unread);
        }
    }

    public void markNotificationsRead(int userId) throws SQLException {
        try (var connection = Database.connect()) {
            admissions.markAllNotificationsRead(connection, userId);
        }
    }

    public List<Map<String, Object>> inventory() throws SQLException {
        try (var connection = Database.connect()) {
            var beds = admissions.bedInventory(connection);
            for (var bed : beds) {
                if (bed.get("roomTypeName") instanceof String dn && !dn.isBlank()) {
                    bed.put("roomTypeVi", dn);
                } else if (bed.get("roomType") instanceof String rt) {
                    bed.put("roomTypeVi", formatRoomTypeVi(rt));
                }
                if (bed.get("roomTypeVi") instanceof String rtv && !rtv.isBlank()) {
                    int sep = rtv.indexOf(" · ");
                    bed.put("roomTierLine", sep > 0 ? rtv.substring(0, sep).trim() : rtv.trim());
                    bed.put("roomBedLine", sep > 0 ? rtv.substring(sep + 3).trim() : "");
                }
                if (bed.get("plannedEnd") != null) {
                    bed.put("plannedEndVi", formatDateVi(bed.get("plannedEnd")));
                }
            }
            return beds;
        }
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> groupBedsByRoom(List<Map<String, Object>> freeBeds) {
        var rooms = new LinkedHashMap<Object, Map<String, Object>>();
        for (var bed : freeBeds) {
            Object roomId = bed.get("roomId");
            var room = rooms.computeIfAbsent(roomId, k -> {
                var r = new LinkedHashMap<String, Object>();
                r.put("roomId", roomId);
                r.put("building", bed.get("building"));
                r.put("floor", bed.get("floor"));
                r.put("roomNumber", bed.get("roomNumber"));
                r.put("roomCapacity", bed.get("roomCapacity"));
                r.put("isCompanionRoom", bed.get("isCompanionRoom"));
                r.put("sameFamilyCount", bed.get("sameFamilyCount"));
                r.put("occupants", bed.get("occupants"));
                r.put("beds", new ArrayList<Map<String, Object>>());
                return r;
            });
            ((List<Map<String, Object>>) room.get("beds")).add(bed);
        }
        return new ArrayList<>(rooms.values());
    }

    /** Everything shown on one request page. What is included depends on the role and the status. */
    public Map<String, Object> detail(Account account, int id) throws SQLException {
        try (var connection = Database.connect()) {
            var request = visibleRequest(connection, account, id, false);
            var details = admissions.details(connection, id);
            details.putAll(request);
            var reqServices = admissions.requestServices(connection, id);
            for (var sv : reqServices) {
                sv.put("labelVi", formatServiceVi((String) sv.get("label")));
            }
            details.put("services", reqServices);
            Object status = request.get("status");
            if ((account.role() != Role.FAMILY && account.role() != Role.ELDERLY)
                    || CONTRACT_VISIBLE_TO_FAMILY.contains(status)) {
                var contract = admissions.latestContract(connection, id);
                if (!contract.isEmpty()) {
                    enrichContract(contract);
                }
                details.put("contract", contract);
            }
            if ((account.role() == Role.STAFF || account.role() == Role.MANAGER)
                    && Set.of("PENDING", "UNDER_REVIEW", "APPROVED").contains(status)) {
                int familyId = ((Number) request.get("familyId")).intValue();
                Integer companionId = request.get("companionId") instanceof Number n ? n.intValue() : null;
                String elderlyGender = details.get("gender") instanceof String g ? g : "";
                var freeBeds = admissions.availableBeds(connection, request.get("roomTypeId"), familyId, id, companionId, elderlyGender);
                details.put("beds", freeBeds);
                details.put("bedRooms", groupBedsByRoom(freeBeds));
                if (freeBeds.isEmpty()) {
                    Object earliest = admissions.earliestPlannedEndDate(connection, request.get("roomTypeId"));
                    if (earliest != null) {
                        details.put("nextFreeDateVi", formatDateVi(earliest));
                    }
                }
            }
            var stay = admissions.latestStay(connection, id);
            if (!stay.isEmpty()) {
                details.put("stay", stay);
            }
            if ("ADMITTED".equals(status)) {
                details.put("examination", admissions.initialExamination(connection, request.get("elderlyId")));
            }
            Map<String, Object> initialPayment = Map.of();
            if (Set.of("CONFIRMED", "ADMITTED").contains(status)) {
                initialPayment = payments.initialInvoice(connection, id, false);
                AdmissionPaymentService.enrichSepay(initialPayment, SepayConfig.fromEnvironment());
                if (initialPayment.get("code") instanceof String invCode) {
                    initialPayment.put("shortCode", shortCode(invCode));
                }
                details.put("initialPayment", initialPayment);
                details.put("paymentTransactions", payments.verifiedPayments(connection, initialPayment.get("invoiceId")));
            }
            String statusText = (String) status;
            boolean discharged = "ADMITTED".equals(statusText) && "COMPLETED".equals(stay.get("status"));
            details.put("discharged", discharged);
            details.put("workflowStage", workflowStage(statusText));
            details.put("nextStep", discharged ? "Đã xuất viện · Giường đã trống" : nextActorLabel(statusText));
            boolean hasVerifiedPayment = initialPayment.get("verified") instanceof BigDecimal v && v.signum() > 0;
            boolean invoicePaid = Boolean.TRUE.equals(initialPayment.get("paid"));
            LocalDateTime reservedUntil = toLocalDateTime(stay.get("reservedUntil"));
            boolean showBedHold = RESERVED_HOLD_STATUSES.contains(statusText)
                    && "RESERVED".equals(stay.get("status")) && !invoicePaid && reservedUntil != null;
            boolean reservationExpired = showBedHold && LocalDateTime.now(CenterTime.ZONE).isAfter(reservedUntil);
            details.put("reservedUntilVi", showBedHold ? reservedUntil.format(VI_DATETIME) : "");
            details.put("reservationExpired", reservationExpired);
            details.put("canReleaseBed", (account.role() == Role.STAFF || account.role() == Role.MANAGER)
                    && RESERVED_HOLD_STATUSES.contains(statusText)
                    && "RESERVED".equals(stay.get("status")) && !hasVerifiedPayment);
            details.put("canCancel", account.role() != Role.ELDERLY
                    && !Set.of("ADMITTED", "REJECTED", "CANCELLED").contains(statusText) && !hasVerifiedPayment);
            details.put("canCheckOut", (account.role() == Role.STAFF || account.role() == Role.MANAGER)
                    && "ADMITTED".equals(statusText) && "ACTIVE".equals(stay.get("status")));
            details.put("proofIsImage", AdmissionDocuments.isImage((String) details.get("proof")));
            details.put("medicalIsImage", AdmissionDocuments.isImage((String) details.get("medical")));
            BigDecimal roomMonthly = details.get("roomMonthlyPrice") instanceof BigDecimal rm ? rm : BigDecimal.ZERO;
            BigDecimal careMonthly = details.get("careMonthlyPrice") instanceof BigDecimal cm ? cm : BigDecimal.ZERO;
            BigDecimal subMonthly = roomMonthly.add(careMonthly);
            BigDecimal vatMonthly = AdmissionPaymentService.vatAmount(subMonthly);
            details.put("subtotalMonthly", subMonthly);
            details.put("vatMonthly", vatMonthly);
            details.put("totalWithVatMonthly", subMonthly.add(vatMonthly));
            LocalDate today = LocalDate.now(CenterTime.ZONE);
            LocalDate starts = LocalDate.parse(request.get("starts").toString());
            LocalDate ends = LocalDate.parse(request.get("ends").toString());
            details.put("today", today.toString());
            details.put("canCheckInDate", !today.isBefore(starts) && today.isBefore(ends));
            details.put("historyRows", splitClinicalLines(details.get("history")));
            details.put("careRows", splitClinicalLines(details.get("care")));
            if ("ADMITTED".equals(statusText)) {
                var transfers = admissions.transfersForRequest(connection, id);
                Map<String, Object> openTransfer = null;
                for (var tr : transfers) {
                    if (tr.get("requestedAt") != null) {
                        tr.put("requestedAtVi", formatDateTimeVi(tr.get("requestedAt")));
                    }
                    if (tr.get("reviewedAt") != null) {
                        tr.put("reviewedAtVi", formatDateTimeVi(tr.get("reviewedAt")));
                    }
                    if ("PENDING".equals(tr.get("status")) && openTransfer == null) {
                        openTransfer = tr;
                    }
                }
                details.put("transfers", transfers);
                details.put("openTransfer", openTransfer);
                boolean activeStayOpen = "ACTIVE".equals(stay.get("status")) && today.isBefore(ends);
                boolean canRequestTransfer = activeStayOpen && openTransfer == null
                        && Set.of(Role.FAMILY, Role.ELDERLY, Role.STAFF).contains(account.role());
                details.put("canRequestTransfer", canRequestTransfer);
                if (canRequestTransfer) {
                    var rts = admissions.roomTypes(connection);
                    for (var rt : rts) {
                        if (!(rt.get("displayName") instanceof String s && !s.isBlank())) {
                            rt.put("displayName", formatRoomTypeVi((String) rt.get("label")));
                        }
                    }
                    details.put("transferRoomTypes", rts);
                }
                if (openTransfer != null && (account.role() == Role.STAFF || account.role() == Role.MANAGER)) {
                    int familyId = ((Number) request.get("familyId")).intValue();
                    Integer companionId = request.get("companionId") instanceof Number n ? n.intValue() : null;
                    String elderlyGender = details.get("gender") instanceof String g ? g : "";
                    var transferBeds = admissions.availableBeds(connection, openTransfer.get("targetRoomTypeId"),
                            familyId, id, companionId, elderlyGender);
                    details.put("transferBeds", transferBeds);
                    details.put("transferBedRooms", groupBedsByRoom(transferBeds));
                }
            }
            enrichDisplayFields(details);
            return details;
        }
    }

    /** Full dossier + contract + initial invoice data for cashier PDF generation. */
    public Map<String, Object> cashierDocumentData(Account cashier, int id) throws SQLException {
        if (!cashier.isCashier()) {
            throw new SecurityException();
        }
        try (var connection = Database.connect()) {
            var request = admissions.findRequest(connection, id, false);
            if (request.isEmpty() || !Set.of("CONFIRMED", "ADMITTED").contains(request.get("status"))) {
                throw new NoSuchElementException();
            }
            var details = admissions.details(connection, id);
            details.putAll(request);
            var reqServices = admissions.requestServices(connection, id);
            for (var sv : reqServices) {
                sv.put("labelVi", formatServiceVi((String) sv.get("label")));
            }
            details.put("services", reqServices);
            var contract = admissions.latestContract(connection, id);
            if (!contract.isEmpty()) {
                enrichContract(contract);
            }
            details.put("contract", contract);
            var invoice = payments.initialInvoice(connection, id, false);
            AdmissionPaymentService.enrichSepay(invoice, SepayConfig.fromEnvironment());
            if (invoice.get("code") instanceof String invCode) {
                invoice.put("shortCode", shortCode(invCode));
            }
            details.put("initialPayment", invoice);
            details.put("paymentTransactions", payments.verifiedPayments(connection, invoice.get("invoiceId")));
            enrichDisplayFields(details);
            return details;
        }
    }

    private static List<Map<String, String>> splitClinicalLines(Object raw) {
        if (!(raw instanceof String text) || text.isBlank()) {
            return List.of();
        }
        var out = new ArrayList<Map<String, String>>();
        for (String line : text.split("\\r?\\n")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            int sep = trimmed.indexOf(':');
            if (sep > 0 && sep <= 36 && sep + 1 < trimmed.length()) {
                out.add(Map.of(
                        "label", trimmed.substring(0, sep).trim(),
                        "value", trimmed.substring(sep + 1).trim()));
            } else {
                out.add(Map.of("label", "", "value", trimmed));
            }
        }
        return out;
    }

    private static void enrichContract(Map<String, Object> contract) {
        contract.put("shortCode", shortCode((String) contract.get("code")));
        contract.put("startDateVi", formatDateVi(contract.get("startDate")));
        contract.put("endDateVi", formatDateVi(contract.get("endDate")));
        BigDecimal cRoom = contract.get("roomFee") instanceof BigDecimal r ? r : BigDecimal.ZERO;
        BigDecimal cCare = contract.get("careFee") instanceof BigDecimal c ? c : BigDecimal.ZERO;
        BigDecimal cSub = cRoom.add(cCare);
        BigDecimal cVat = AdmissionPaymentService.vatAmount(cSub);
        contract.put("subtotal", cSub);
        contract.put("vatFee", cVat);
        contract.put("totalWithVat", cSub.add(cVat));
    }

    // ---- Rooms and beds ----

    /** Adds a bed, creating the floor and room when needed. A room cannot hold more beds than its type allows. */
    public void addBed(String building, int floor, String room, String bed, int roomType) throws SQLException {
        transaction(connection -> {
            var type = admissions.roomTypeCapacity(connection, roomType);
            if (type.isEmpty()) {
                throw new IllegalArgumentException(Message.ROOM_TYPE_INVALID);
            }
            var location = admissions.lockFloor(connection, building, floor);
            int floorId = location.isEmpty() ? admissions.insertFloor(connection, building, floor) : (Integer) location.get("id");
            if (!location.isEmpty() && !"ACTIVE".equals(location.get("status"))) {
                throw new IllegalStateException(Message.FLOOR_INACTIVE);
            }
            var existing = admissions.lockRoom(connection, floorId, room);
            if (!existing.isEmpty() && (!Integer.valueOf(roomType).equals(existing.get("type"))
                    || !"AVAILABLE".equals(existing.get("status")))) {
                throw new IllegalStateException(Message.ROOM_CONFLICT);
            }
            int roomId = existing.isEmpty() ? admissions.insertRoom(connection, floorId, room, roomType) : (Integer) existing.get("id");
            if (admissions.countBeds(connection, roomId) >= (Integer) type.get("maxBeds")) {
                throw new IllegalStateException(Message.ROOM_FULL);
            }
            if (admissions.bedExists(connection, roomId, bed)) {
                throw new IllegalStateException(Message.BED_EXISTS);
            }
            admissions.insertBed(connection, roomId, bed);
            return null;
        });
    }

    public void updateRoomTypePrice(int roomTypeId, BigDecimal price, String description) throws SQLException {
        if (price == null || price.signum() < 0 || price.scale() > 0 || price.compareTo(new BigDecimal("1000000000")) > 0) {
            throw new IllegalArgumentException(Message.ROOM_PRICE_INVALID);
        }
        String note = description == null ? "" : description.trim();
        if (note.length() > 500) {
            throw new IllegalArgumentException(Message.ADMISSION_FIELD_INVALID);
        }
        transaction(connection -> {
            if (admissions.updateRoomTypePrice(connection, roomTypeId, price, note) != 1) {
                throw new IllegalArgumentException(Message.ROOM_TYPE_INVALID);
            }
            return null;
        });
    }

    // ---- New request ----

    public List<Map<String, Object>> companionCandidates(int familyUserId) throws SQLException {
        try (var connection = Database.connect()) {
            return admissions.familyCompanionCandidates(connection, familyUserId);
        }
    }

    public String familyCitizenId(int userId) throws SQLException {
        try (var connection = Database.connect()) {
            return admissions.userCitizenId(connection, userId);
        }
    }

    private void validateEnrollment(AdmissionEnrollment form, LocalDate today) {
        if (form.elderlyCccd() == null || !Constants.CCCD.matcher(form.elderlyCccd()).matches()
                || form.familyCccd() == null || !Constants.CCCD.matcher(form.familyCccd()).matches()) {
            throw new IllegalArgumentException(Message.CCCD_INVALID);
        }
        if (form.elderlyCccd().equals(form.familyCccd())) {
            throw new IllegalArgumentException(Message.CCCD_DUPLICATE_SAME);
        }
        if (form.birth().isAfter(today) || form.starts().isBefore(today) || !form.ends().isAfter(form.starts())) {
            throw new IllegalArgumentException(Message.ADMISSION_DATES_INCONSISTENT);
        }
    }

    private int insertEnrollmentRows(Connection connection, Account account, AdmissionEnrollment form) throws SQLException {
        if (admissions.hasActiveElderlyCitizenId(connection, form.elderlyCccd())) {
            throw new IllegalStateException(Message.CCCD_ELDERLY_ACTIVE);
        }
        int elderly = admissions.insertElderly(connection, form);
        admissions.insertFamilyRelationship(connection, account.id(), elderly, form);
        int id = admissions.insertRequest(connection, elderly, account.id(), form);
        for (int service : form.services()) {
            if (admissions.insertRequestService(connection, id, service) != 1) {
                throw new IllegalArgumentException(Message.SERVICE_UNAVAILABLE);
            }
        }
        var vitals = MedicalFormParser.parseVitalsJson(form.vitalsJson());
        if (vitals != null && vitals.hasHealthRecordMetrics()) {
            admissions.insertBaselineHealthRecord(connection, elderly, account.id(), vitals);
        }
        return id;
    }

    /** Creates the elderly profile, the family link and the request. Only a family member can do this. */
    public int create(Account account, AdmissionEnrollment form) throws SQLException {
        if (account.role() != Role.FAMILY) {
            throw new SecurityException();
        }
        validateEnrollment(form, LocalDate.now(CenterTime.ZONE));
        return transaction(connection -> {
            if (!admissions.roomTypeExists(connection, form.roomType())) {
                throw new IllegalArgumentException(Message.ROOM_TYPE_INVALID);
            }
            if (form.companionRequestId() != null
                    && !admissions.isValidCompanionRequest(connection, account.id(), form.companionRequestId())) {
                throw new IllegalArgumentException(Message.COMPANION_INVALID);
            }
            admissions.updateUserCitizenId(connection, account.id(), form.familyCccd());
            int id = insertEnrollmentRows(connection, account, form);
            admissions.notifyStaffRole(connection, "Staff", "Receptionist",
                    "Hồ sơ lưu trú mới chờ duyệt",
                    Message.NOTICE_ADMISSION_PREFIX + id + ": " + form.name());
            return id;
        });
    }

    /** Registers two elderly residents in one submission, optionally linking them as room companions. */
    public int[] createDual(Account account, AdmissionEnrollment first, AdmissionEnrollment second, boolean shareRoom)
            throws SQLException {
        if (account.role() != Role.FAMILY) {
            throw new SecurityException();
        }
        LocalDate today = LocalDate.now(CenterTime.ZONE);
        validateEnrollment(first, today);
        validateEnrollment(second, today);
        if (first.elderlyCccd().equals(second.elderlyCccd())) {
            throw new IllegalArgumentException(Message.CCCD_DUPLICATE_PAIR);
        }
        return transaction(connection -> {
            var rt = admissions.roomTypeCapacity(connection, first.roomType());
            if (rt.isEmpty()) {
                throw new IllegalArgumentException(Message.ROOM_TYPE_INVALID);
            }
            if (shareRoom && ((Number) rt.get("maxBeds")).intValue() < 2) {
                throw new IllegalArgumentException(Message.COMPANION_ROOM_NEEDS_MULTI);
            }
            admissions.updateUserCitizenId(connection, account.id(), first.familyCccd());
            int id1 = insertEnrollmentRows(connection, account, first);
            var secondLinked = new AdmissionEnrollment(
                    second.name(), second.elderlyCccd(), second.birth(), second.gender(), second.address(),
                    second.history(), second.allergies(), second.relationship(), second.familyCccd(), second.authority(),
                    second.starts(), second.ends(), second.care(), second.roomType(),
                    shareRoom ? id1 : null, second.services(), second.proof(), second.medical(), second.vitalsJson());
            int id2 = insertEnrollmentRows(connection, account, secondLinked);
            admissions.notifyStaffRole(connection, "Staff", "Receptionist",
                    "Hồ sơ lưu trú 2 người mới chờ duyệt",
                    Message.NOTICE_ADMISSION_PREFIX + id1 + " & #" + id2 + ": " + first.name() + " · " + second.name());
            return new int[]{id1, id2};
        });
    }

    // ---- Workflow ----

    /**
     * Applies one workflow action and moves the request to its next status.
     * Returns the keys of uploaded files that were replaced, so the caller can delete them after commit.
     */
    public List<String> advance(Account account, int id, AdmissionChange change) throws SQLException {
        return transaction(connection -> {
            var current = visibleRequest(connection, account, id, true);
            String status = (String) current.get("status");
            int elderly = (Integer) current.get("elderlyId");
            int family = (Integer) current.get("familyId");
            var replacedFiles = new ArrayList<String>();
            String next;
            switch (change.action()) {
                case "supplement" -> {
                    require(account, Role.FAMILY, status, "NEEDS_DOCUMENTS");
                    if (admissions.verificationDocument(connection, family, elderly) instanceof String key) {
                        replacedFiles.add(key);
                    }
                    admissions.replaceVerificationDocument(connection, family, elderly, change.proof());
                    if (change.medical() != null) {
                        if (current.get("medical") instanceof String key) {
                            replacedFiles.add(key);
                        }
                        admissions.setMedicalDocument(connection, id, change.medical());
                    }
                    admissions.setReviewNote(connection, id, null);
                    admissions.notifyStaffRole(connection, "Staff", "Receptionist",
                            "Gia đình đã bổ sung giấy tờ",
                            Message.NOTICE_ADMISSION_PREFIX + id + " đã gửi lại giấy tờ cần xác minh.");
                    next = "PENDING";
                }
                case "verify", "requestDocuments" -> {
                    require(account, Role.STAFF, status, "PENDING");
                    boolean verified = change.action().equals("verify");
                    admissions.setVerification(connection, family, elderly, verified ? "VERIFIED" : "REJECTED", account.id());
                    if (verified) {
                        admissions.recordReview(connection, id, account.id(), change.note());
                        notifyFamily(connection, family, id, Message.NOTICE_ADMISSION_APPROVED, change.note());
                    } else {
                        admissions.setReviewNote(connection, id, change.note());
                        notifyFamily(connection, family, id, Message.NOTICE_DOCUMENTS_NEEDED, change.note());
                    }
                    next = verified ? "APPROVED" : "NEEDS_DOCUMENTS";
                }
                case "approve" -> {
                    require(account, Role.MANAGER, status, "UNDER_REVIEW");
                    admissions.recordReview(connection, id, account.id(), change.note());
                    notifyFamily(connection, family, id, Message.NOTICE_ADMISSION_APPROVED, change.note());
                    admissions.notifyStaffRole(connection, "Staff", "Receptionist",
                            "Hồ sơ đã duyệt · chờ giữ giường",
                            Message.NOTICE_ADMISSION_PREFIX + id + " sẵn sàng chọn phòng và giữ giường.");
                    next = "APPROVED";
                }
                case "reject" -> {
                    if (account.role() == Role.STAFF) {
                        require(account, Role.STAFF, status, "PENDING", "UNDER_REVIEW");
                    } else {
                        require(account, Role.MANAGER, status, "UNDER_REVIEW");
                    }
                    admissions.recordReview(connection, id, account.id(), change.note());
                    notifyFamily(connection, family, id, Message.NOTICE_ADMISSION_REJECTED, change.note());
                    next = "REJECTED";
                }
                case "reserve" -> {
                    require(account, Role.STAFF, status, "APPROVED");
                    reserveBed(connection, account.id(), id, current, change.bed());
                    notifyFamily(connection, family, id, Message.NOTICE_BED_RESERVED,
                            admissions.bedLocationLabel(connection, change.bed()));
                    next = "ROOM_SELECTED";
                }
                case "draft" -> {
                    require(account, Role.STAFF, status, "ROOM_SELECTED", "CONTRACT_CHANGES");
                    draftContract(connection, account.id(), id, change.note());
                    admissions.notifyStaffRole(connection, "Manager", null,
                            "Dự thảo hợp đồng chờ phê duyệt",
                            Message.NOTICE_ADMISSION_PREFIX + id + " đã gửi dự thảo hợp đồng.");
                    next = "WAITING_CONTRACT_APPROVAL";
                }
                case "approveContract", "reviseContract" -> {
                    require(account, Role.MANAGER, status, "WAITING_CONTRACT_APPROVAL");
                    boolean approved = change.action().equals("approveContract");
                    checked(admissions.reviewContract(connection, id, approved ? "APPROVED" : "CHANGES_REQUIRED",
                            approved ? account.id() : null, approved ? LocalDateTime.now(CenterTime.ZONE) : null,
                            change.note()));
                    if (approved) {
                        notifyFamily(connection, family, id, Message.NOTICE_CONTRACT_APPROVED, Message.NOTICE_CONTRACT_APPROVED_BODY);
                    } else {
                        admissions.notifyStaffRole(connection, "Staff", "Receptionist",
                                "Hợp đồng cần chỉnh sửa",
                                Message.NOTICE_ADMISSION_PREFIX + id + ": " + change.note());
                    }
                    next = approved ? "WAITING_CONFIRMATION" : "CONTRACT_CHANGES";
                }
                case "confirm" -> {
                    require(account, Role.FAMILY, status, "WAITING_CONFIRMATION");
                    checked(admissions.confirmContract(connection, id));
                    payments.ensureInitialInvoice(connection, id);
                    admissions.notifyStaffRole(connection, "Staff", "Cashier",
                            "Hóa đơn đầu kỳ mới chờ đối soát",
                            Message.NOTICE_ADMISSION_PREFIX + id + " đã xác nhận hợp đồng.");
                    admissions.notifyStaffRole(connection, "Staff", "Receptionist",
                            "Gia đình đã xác nhận hợp đồng",
                            Message.NOTICE_ADMISSION_PREFIX + id + " chờ hoàn tất thanh toán để check-in.");
                    next = "CONFIRMED";
                }
                case "checkIn" -> {
                    require(account, Role.STAFF, status, "CONFIRMED");
                    checkIn(connection, id, current);
                    notifyFamily(connection, family, id, Message.NOTICE_ADMITTED, Message.NOTICE_ADMITTED_BODY);
                    next = "ADMITTED";
                }
                case "releaseBed" -> {
                    if (account.role() != Role.STAFF && account.role() != Role.MANAGER) {
                        throw new SecurityException();
                    }
                    if (!RESERVED_HOLD_STATUSES.contains(status)) {
                        throw new IllegalStateException(Message.ADMISSION_WRONG_STEP);
                    }
                    var invoice = payments.initialInvoice(connection, id, true);
                    if (invoice.get("verified") instanceof BigDecimal verified && verified.signum() > 0) {
                        throw new IllegalStateException(Message.CANCEL_HAS_PAYMENT);
                    }
                    var stay = admissions.latestStay(connection, id);
                    Object bedId = current.get("bedId") != null ? current.get("bedId") : stay.get("bedId");
                    admissions.cancelUnpaidInvoices(connection, id);
                    admissions.cancelContracts(connection, id);
                    admissions.cancelReservedStay(connection, id, change.note());
                    admissions.releaseBed(connection, bedId, "RESERVED");
                    admissions.setRequestedBed(connection, id, null);
                    notifyFamily(connection, family, id, Message.NOTICE_BED_RELEASED, change.note());
                    next = "APPROVED";
                }
                case "cancel" -> {
                    if (!Set.of(Role.FAMILY, Role.STAFF, Role.MANAGER).contains(account.role())) {
                        throw new SecurityException();
                    }
                    if (Set.of("ADMITTED", "REJECTED", "CANCELLED").contains(status)) {
                        throw new IllegalStateException(Message.ADMISSION_WRONG_STEP);
                    }
                    if ("CONFIRMED".equals(status)) {
                        var inv = payments.initialInvoice(connection, id, true);
                        if (inv.get("verified") instanceof BigDecimal v && v.signum() > 0) {
                            throw new IllegalStateException(Message.CANCEL_HAS_PAYMENT);
                        }
                    }
                    admissions.cancelUnpaidInvoices(connection, id);
                    admissions.cancelContracts(connection, id);
                    admissions.cancelReservedStay(connection, id, change.note());
                    admissions.releaseBed(connection, current.get("bedId"), "RESERVED");
                    admissions.setElderlyStatus(connection, elderly, "INACTIVE");
                    admissions.setReviewNote(connection, id, change.note());
                    if (account.role() == Role.FAMILY) {
                        admissions.notifyStaffRole(connection, "Staff", "Receptionist",
                                Message.NOTICE_ADMISSION_CANCELLED,
                                Message.NOTICE_ADMISSION_PREFIX + id + ": " + change.note());
                    } else {
                        notifyFamily(connection, family, id, Message.NOTICE_ADMISSION_CANCELLED, change.note());
                    }
                    next = "CANCELLED";
                }
                case "checkOut" -> {
                    if (account.role() != Role.STAFF && account.role() != Role.MANAGER) {
                        throw new SecurityException();
                    }
                    if (!"ADMITTED".equals(status)) {
                        throw new IllegalStateException(Message.ADMISSION_WRONG_STEP);
                    }
                    var activeStay = admissions.lockActiveStay(connection, id);
                    if (activeStay.isEmpty()) {
                        throw new IllegalStateException(Message.CHECK_OUT_NOT_ACTIVE);
                    }
                    var now = LocalDateTime.now(CenterTime.ZONE).withNano(0);
                    checked(admissions.completeStay(connection, activeStay.get("id"), now, change.note()));
                    Object bedId = activeStay.get("bedId");
                    admissions.releaseBed(connection, bedId, "OCCUPIED");
                    admissions.setElderlyStatus(connection, elderly, "DISCHARGED");
                    admissions.completeContracts(connection, id);
                    notifyFamily(connection, family, id, Message.NOTICE_CHECKED_OUT, change.note());
                    String bedLabel = bedId instanceof Number n ? admissions.bedLocationLabel(connection, n.intValue()) : "";
                    admissions.notifyStaffRole(connection, "Staff", "Receptionist",
                            "Giường trống mới sau xuất viện",
                            Message.NOTICE_ADMISSION_PREFIX + id + (bedLabel.isBlank() ? " đã xuất viện." : ": " + bedLabel + " đã trống."));
                    next = "ADMITTED";
                }
                case "requestTransfer" -> {
                    if (!Set.of(Role.FAMILY, Role.ELDERLY, Role.STAFF).contains(account.role())) {
                        throw new SecurityException();
                    }
                    if (!"ADMITTED".equals(status)) {
                        throw new IllegalStateException(Message.TRANSFER_NOT_ELIGIBLE);
                    }
                    var activeStay = admissions.lockActiveStay(connection, id);
                    LocalDate today = LocalDate.now(CenterTime.ZONE);
                    LocalDate ends = LocalDate.parse(current.get("ends").toString());
                    if (activeStay.isEmpty() || !today.isBefore(ends)) {
                        throw new IllegalStateException(Message.TRANSFER_NOT_ELIGIBLE);
                    }
                    if (!admissions.findOpenTransfer(connection, id, true).isEmpty()) {
                        throw new IllegalStateException(Message.TRANSFER_ALREADY_OPEN);
                    }
                    if (change.targetRoomType() == null || !admissions.roomTypeExists(connection, change.targetRoomType())) {
                        throw new IllegalArgumentException(Message.ROOM_TYPE_INVALID);
                    }
                    admissions.insertTransferRequest(connection, id, elderly, family, account.id(),
                            change.targetRoomType(), today, ends, change.note());
                    admissions.notifyStaffRole(connection, "Staff", "Receptionist",
                            Message.NOTICE_TRANSFER_REQUESTED,
                            Message.NOTICE_ADMISSION_PREFIX + id + ": " + change.note());
                    next = "ADMITTED";
                }
                case "approveTransfer" -> {
                    if (account.role() != Role.STAFF && account.role() != Role.MANAGER) {
                        throw new SecurityException();
                    }
                    if (!"ADMITTED".equals(status)) {
                        throw new IllegalStateException(Message.ADMISSION_WRONG_STEP);
                    }
                    var openTransfer = admissions.findOpenTransfer(connection, id, true);
                    var activeStay = admissions.lockActiveStay(connection, id);
                    if (openTransfer.isEmpty() || activeStay.isEmpty()) {
                        throw new IllegalStateException(Message.ADMISSION_WRONG_STEP);
                    }
                    if (change.bed() == null) {
                        throw new IllegalArgumentException(Message.ADMISSION_CHOICE_INVALID);
                    }
                    int newBedId = change.bed();
                    if (Integer.valueOf(newBedId).equals(activeStay.get("bedId"))) {
                        throw new IllegalStateException(Message.TRANSFER_BED_SAME);
                    }
                    String elderlyGender = admissions.elderlyGender(connection, elderly);
                    if (admissions.hasForeignGenderConflict(connection, newBedId, family, elderlyGender)) {
                        throw new IllegalStateException(Message.BED_GENDER_CONFLICT);
                    }
                    Object targetRoomTypeId = openTransfer.get("roomTypeId");
                    if (admissions.occupyBedForTransfer(connection, newBedId, targetRoomTypeId) != 1) {
                        throw new IllegalStateException(Message.BED_UNAVAILABLE);
                    }
                    admissions.releaseBed(connection, activeStay.get("bedId"), "OCCUPIED");
                    var now = LocalDateTime.now(CenterTime.ZONE).withNano(0);
                    String newBedLabel = admissions.bedLocationLabel(connection, newBedId);
                    checked(admissions.closeStayForTransfer(connection, activeStay.get("id"), now,
                            "Chuyển phòng sang " + newBedLabel));
                    admissions.insertActiveStayAfterTransfer(connection, elderly, id, newBedId, account.id(),
                            now, activeStay.get("plannedEnd"), activeStay.get("checkedInAt"));
                    admissions.updateRequestRoomAndBed(connection, id, targetRoomTypeId, newBedId);
                    admissions.updateActiveContractRoomFee(connection, id, targetRoomTypeId);
                    checked(admissions.completeTransferRequest(connection, openTransfer.get("id"),
                            "APPROVED", account.id(), newBedId, change.note()));
                    String transferMsg = "Đã chuyển sang " + newBedLabel
                            + (change.note() == null || change.note().isBlank() ? "" : " (" + change.note() + ")");
                    notifyFamily(connection, family, id, Message.NOTICE_TRANSFER_APPROVED, transferMsg);
                    if (current.get("elderlyUserId") instanceof Number elderlyUid && elderlyUid.intValue() != family) {
                        notifyFamily(connection, elderlyUid.intValue(), id, Message.NOTICE_TRANSFER_APPROVED, transferMsg);
                    }
                    next = "ADMITTED";
                }
                case "rejectTransfer" -> {
                    if (account.role() != Role.STAFF && account.role() != Role.MANAGER) {
                        throw new SecurityException();
                    }
                    if (!"ADMITTED".equals(status)) {
                        throw new IllegalStateException(Message.ADMISSION_WRONG_STEP);
                    }
                    var openTransfer = admissions.findOpenTransfer(connection, id, true);
                    if (openTransfer.isEmpty()) {
                        throw new IllegalStateException(Message.ADMISSION_WRONG_STEP);
                    }
                    checked(admissions.completeTransferRequest(connection, openTransfer.get("id"),
                            "REJECTED", account.id(), null, change.note()));
                    notifyFamily(connection, family, id, Message.NOTICE_TRANSFER_REJECTED, change.note());
                    if (current.get("elderlyUserId") instanceof Number elderlyUid && elderlyUid.intValue() != family) {
                        notifyFamily(connection, elderlyUid.intValue(), id, Message.NOTICE_TRANSFER_REJECTED, change.note());
                    }
                    next = "ADMITTED";
                }
                default -> throw new IllegalArgumentException(Message.INVALID_ACTION);
            }
            checked(admissions.setStatus(connection, id, next));
            return replacedFiles;
        });
    }

    /** Holds a free bed of the requested room type for this stay. */
    private void reserveBed(Connection connection, int staff, int id, Map<String, Object> request, int bed) throws SQLException {
        if (!LocalDate.now(CenterTime.ZONE).isBefore(LocalDate.parse(request.get("ends").toString()))) {
            throw new IllegalStateException(Message.STAY_EXPIRED);
        }
        int familyId = ((Number) request.get("familyId")).intValue();
        String elderlyGender = admissions.elderlyGender(connection, request.get("elderlyId"));
        if (admissions.hasForeignGenderConflict(connection, bed, familyId, elderlyGender)) {
            throw new IllegalStateException(Message.BED_GENDER_CONFLICT);
        }
        if (admissions.reserveBed(connection, bed, request.get("roomTypeId")) != 1) {
            throw new IllegalStateException(Message.BED_UNAVAILABLE);
        }
        LocalDateTime reservedUntil = LocalDateTime.now(CenterTime.ZONE)
                .plusHours(Constants.BED_RESERVATION_HOURS).withNano(0);
        admissions.insertReservedStay(connection, request.get("elderlyId"), id, bed, staff,
                request.get("starts"), request.get("ends"), reservedUntil);
        admissions.setRequestedBed(connection, id, bed);
    }

    private static String formatDateTimeVi(Object value) {
        LocalDateTime dt = toLocalDateTime(value);
        return dt == null ? "" : dt.format(VI_DATETIME);
    }

    private static LocalDateTime toLocalDateTime(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof LocalDateTime ldt) {
            return ldt;
        }
        if (value instanceof java.sql.Timestamp ts) {
            return ts.toLocalDateTime();
        }
        try {
            String s = value.toString().trim().replace(' ', 'T');
            return LocalDateTime.parse(s.length() > 19 ? s.substring(0, 19) : s);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    /** Resubmits a returned contract, or creates the first one. Fees come from the room type and agreed services. */
    private void draftContract(Connection connection, int staff, int id, String terms) throws SQLException {
        if (admissions.resubmitContract(connection, id, terms) == 1) {
            return;
        }
        checked(admissions.insertContract(connection, id, staff, "EC-" + UUID.randomUUID(), terms));
    }

    /**
     * Check-in is allowed only during the confirmed stay and after the first invoice is fully paid.
     * Marks the bed occupied, activates the stay and asks managers to book the initial examination.
     */
    private void checkIn(Connection connection, int id, Map<String, Object> request) throws SQLException {
        var now = LocalDateTime.now(CenterTime.ZONE).withNano(0);
        LocalDate ends = LocalDate.parse(request.get("ends").toString());
        if (now.toLocalDate().isBefore(LocalDate.parse(request.get("starts").toString())) || !now.toLocalDate().isBefore(ends)) {
            throw new IllegalStateException(Message.CHECK_IN_OUTSIDE_STAY);
        }
        if (!Boolean.TRUE.equals(payments.initialInvoice(connection, id, true).get("paid"))) {
            throw new IllegalStateException(Message.CHECK_IN_UNPAID);
        }
        checked(admissions.occupyBed(connection, request.get("bedId")));
        checked(admissions.activateStay(connection, id, now));
        admissions.activateElderly(connection, request.get("elderlyId"));
        admissions.notifyManagers(connection, Message.NOTICE_EXAM_NEEDED,
                Message.NOTICE_EXAM_NEEDED_BODY.formatted(admissions.elderlyName(connection, request.get("elderlyId"))));
    }

    private void notifyFamily(Connection connection, int family, int id, String title, String note) throws SQLException {
        admissions.insertNotification(connection, family, title,
                Message.NOTICE_ADMISSION_PREFIX + id + (note == null || note.isBlank() ? "." : ": " + note));
    }

    /**
     * Loads a request the account may see. A family member sees only their own requests and a manager
     * does not see requests that staff have not verified. Anything else looks like a missing request.
     */
    private Map<String, Object> visibleRequest(Connection connection, Account account, int id, boolean lock)
            throws SQLException {
        var row = admissions.findRequest(connection, id, lock);
        if (row.isEmpty()
                || account.role() == Role.FAMILY && !row.get("familyId").equals(account.id())
                || account.role() == Role.ELDERLY && !Integer.valueOf(account.id()).equals(row.get("elderlyUserId"))
                || account.role() == Role.MANAGER && Constants.UNVERIFIED_ADMISSIONS.contains(row.get("status"))) {
            throw new NoSuchElementException();
        }
        return row;
    }

    /** The action must come from this role while the request is in one of these statuses. */
    private static void require(Account account, Role role, String status, String... valid) {
        if (account.role() != role) {
            throw new SecurityException();
        }
        if (!Set.of(valid).contains(status)) {
            throw new IllegalStateException(Message.ADMISSION_WRONG_STEP);
        }
    }

    /** Exactly one row must have changed; otherwise someone else changed the request first. */
    private static void checked(int changed) {
        if (changed != 1) {
            throw new IllegalStateException(Message.ADMISSION_CHANGED);
        }
    }
}

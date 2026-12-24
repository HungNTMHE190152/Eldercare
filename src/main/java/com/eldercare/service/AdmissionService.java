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
import com.eldercare.utils.Jdbc;
import com.eldercare.utils.AdmissionPdfDocuments;
import com.eldercare.utils.SepayConfig;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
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
    private static final Pattern ELDERLY_NAME = Pattern.compile("\\p{L}[\\p{L}\\p{M} ]{1,149}");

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
                boolean completedStay = "ADMITTED".equals(st) && ("COMPLETED".equals(row.get("stayStatus")) || "ENDED".equals(row.get("stayStatus")));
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

    /** Formats a numeric admission RequestID as a dedicated dossier code (e.g. HS-0015). */
    public static String formatAdmissionCode(Object id) {
        if (id instanceof Number n) {
            return String.format(Locale.ROOT, "HS-%04d", n.longValue());
        }
        if (id != null) {
            String s = id.toString().trim();
            if (s.matches("\\d+")) {
                return String.format(Locale.ROOT, "HS-%04d", Long.parseLong(s));
            }
        }
        return "";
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
        if (row.get("id") != null) {
            row.put("admissionCode", formatAdmissionCode(row.get("id")));
        }
        if (row.get("companionRefId") != null) {
            row.put("companionCode", formatAdmissionCode(row.get("companionRefId")));
        }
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
                enrichRoomTypeDisplay(bed);
                if (bed.get("requestId") != null) {
                    bed.put("admissionCode", formatAdmissionCode(bed.get("requestId")));
                }
                if (bed.get("heldTransferAdmissionId") != null) {
                    bed.put("heldTransferCode", formatAdmissionCode(bed.get("heldTransferAdmissionId")));
                }
                if (bed.get("plannedEnd") != null) {
                    bed.put("plannedEndVi", formatDateVi(bed.get("plannedEnd")));
                }
            }
            return beds;
        }
    }

    public List<Map<String, Object>> inventoryRooms() throws SQLException {
        try (var connection = Database.connect()) {
            var rooms = admissions.roomInventory(connection);
            for (var room : rooms) {
                enrichRoomTypeDisplay(room);
            }
            return rooms;
        }
    }

    private static void enrichRoomTypeDisplay(Map<String, Object> row) {
        if (row.get("roomTypeName") instanceof String dn && !dn.isBlank()) {
            row.put("roomTypeVi", dn);
        } else if (row.get("roomType") instanceof String rt) {
            row.put("roomTypeVi", formatRoomTypeVi(rt));
        }
        if (row.get("roomTypeVi") instanceof String rtv && !rtv.isBlank()) {
            int sep = rtv.indexOf(" · ");
            row.put("roomTierLine", sep > 0 ? rtv.substring(0, sep).trim() : rtv.trim());
            row.put("roomBedLine", sep > 0 ? rtv.substring(sep + 3).trim() : "");
        }
    }

    public static Map<String, Object> scaleSummary(List<Map<String, Object>> beds) {
        return scaleSummary(beds, List.of());
    }

    /** Groups beds and rooms into Building -> Floor -> Room hierarchy for the facility scale setting view. */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> scaleSummary(List<Map<String, Object>> beds, List<Map<String, Object>> rooms) {
        var buildingsMap = new LinkedHashMap<String, Map<String, Object>>();
        var floorKeys = new HashSet<String>();
        var roomKeys = new HashSet<String>();
        for (String fixedBld : Constants.FIXED_BUILDINGS) {
            var bNode = buildingsMap.computeIfAbsent(fixedBld, AdmissionService::newBuildingSummaryNode);
            var floorsMap = (Map<Integer, Map<String, Object>>) bNode.get("floorsMap");
            for (Integer fixedFloor : Constants.FIXED_FLOORS) {
                floorsMap.computeIfAbsent(fixedFloor, k -> newFloorSummaryNode(fixedBld, k));
                floorKeys.add(fixedBld + "#" + fixedFloor);
            }
        }
        for (var rm : rooms) {
            String bld = Objects.toString(rm.get("building"), "").trim();
            int flr = rm.get("floor") instanceof Number n ? n.intValue() : 0;
            String rn = Objects.toString(rm.get("room"), "").trim();
            var bNode = buildingsMap.computeIfAbsent(bld, AdmissionService::newBuildingSummaryNode);
            var floorsMap = (Map<Integer, Map<String, Object>>) bNode.get("floorsMap");
            var fNode = floorsMap.computeIfAbsent(flr, k -> newFloorSummaryNode(bld, k));
            var roomsMap = (Map<String, Map<String, Object>>) fNode.get("roomsMap");
            if (!roomsMap.containsKey(rn)) {
                roomsMap.put(rn, newRoomSummaryNode(rm, bld, flr, rn));
                bNode.put("roomCount", ((Integer) bNode.get("roomCount")) + 1);
            }
            floorKeys.add(bld + "#" + flr);
            roomKeys.add(bld + "#" + flr + "#" + rn);
        }
        for (var bed : beds) {
            String buildingName = Objects.toString(bed.get("building"), "").trim();
            int floorNum = bed.get("floor") instanceof Number n ? n.intValue() : 0;
            String roomNum = Objects.toString(bed.get("room"), "").trim();
            String status = Objects.toString(bed.get("status"), "");

            var bNode = buildingsMap.computeIfAbsent(buildingName, AdmissionService::newBuildingSummaryNode);
            var floorsMap = (Map<Integer, Map<String, Object>>) bNode.get("floorsMap");
            var fNode = floorsMap.computeIfAbsent(floorNum, k -> newFloorSummaryNode(buildingName, k));
            var roomsMap = (Map<String, Map<String, Object>>) fNode.get("roomsMap");
            boolean newRoom = !roomsMap.containsKey(roomNum);
            var rNode = roomsMap.computeIfAbsent(roomNum, k -> newRoomSummaryNode(bed, buildingName, floorNum, k));
            ((List<Map<String, Object>>) rNode.get("beds")).add(bed);
            rNode.put("total", ((Integer) rNode.get("total")) + 1);
            if ("AVAILABLE".equals(status)) {
                rNode.put("avail", ((Integer) rNode.get("avail")) + 1);
                fNode.put("availCount", ((Integer) fNode.get("availCount")) + 1);
                bNode.put("availCount", ((Integer) bNode.get("availCount")) + 1);
            } else if ("RESERVED".equals(status)) {
                rNode.put("reserved", ((Integer) rNode.get("reserved")) + 1);
                fNode.put("reservedCount", ((Integer) fNode.get("reservedCount")) + 1);
                bNode.put("reservedCount", ((Integer) bNode.get("reservedCount")) + 1);
            } else if ("OCCUPIED".equals(status)) {
                rNode.put("occupied", ((Integer) rNode.get("occupied")) + 1);
                fNode.put("occupiedCount", ((Integer) fNode.get("occupiedCount")) + 1);
                bNode.put("occupiedCount", ((Integer) bNode.get("occupiedCount")) + 1);
            } else if ("MAINTENANCE".equals(status)) {
                rNode.put("maintenance", ((Integer) rNode.get("maintenance")) + 1);
                fNode.put("maintCount", ((Integer) fNode.get("maintCount")) + 1);
                bNode.put("maintCount", ((Integer) bNode.get("maintCount")) + 1);
            }
            fNode.put("bedCount", ((Integer) fNode.get("bedCount")) + 1);
            bNode.put("bedCount", ((Integer) bNode.get("bedCount")) + 1);
            if (newRoom) {
                bNode.put("roomCount", ((Integer) bNode.get("roomCount")) + 1);
            }
            floorKeys.add(buildingName + "#" + floorNum);
            roomKeys.add(buildingName + "#" + floorNum + "#" + roomNum);
        }
        var buildings = new ArrayList<Map<String, Object>>();
        for (var b : buildingsMap.values()) {
            var floorsMap = (Map<Integer, Map<String, Object>>) b.remove("floorsMap");
            var floors = new ArrayList<Map<String, Object>>();
            for (var f : floorsMap.values()) {
                var roomsMap = (Map<String, Map<String, Object>>) f.remove("roomsMap");
                f.put("rooms", new ArrayList<>(roomsMap.values()));
                floors.add(f);
            }
            b.put("floors", floors);
            buildings.add(b);
        }
        return Map.of(
                "buildings", buildings,
                "buildingCount", buildings.size(),
                "floorCount", floorKeys.size(),
                "roomCount", roomKeys.size(),
                "bedCount", beds.size());
    }

    private static Map<String, Object> newBuildingSummaryNode(String name) {
        var m = new LinkedHashMap<String, Object>();
        m.put("name", name);
        m.put("floorsMap", new LinkedHashMap<Integer, Map<String, Object>>());
        m.put("bedCount", 0);
        m.put("availCount", 0);
        m.put("reservedCount", 0);
        m.put("occupiedCount", 0);
        m.put("maintCount", 0);
        m.put("roomCount", 0);
        return m;
    }

    private static Map<String, Object> newRoomSummaryNode(Map<String, Object> src, String buildingName, int floorNum, String roomNum) {
        var m = new LinkedHashMap<String, Object>();
        m.put("roomId", src.get("roomId"));
        m.put("building", buildingName);
        m.put("floor", floorNum);
        m.put("room", roomNum);
        m.put("roomTypeId", src.get("roomTypeId"));
        m.put("quality", src.get("quality"));
        m.put("roomTierLine", src.get("roomTierLine"));
        m.put("roomBedLine", src.get("roomBedLine"));
        m.put("capacity", src.get("roomCapacity") instanceof Number cap ? cap.intValue() : 1);
        m.put("monthlyPrice", src.get("monthlyPrice"));
        m.put("beds", new ArrayList<Map<String, Object>>());
        m.put("total", 0);
        m.put("avail", 0);
        m.put("reserved", 0);
        m.put("occupied", 0);
        m.put("maintenance", 0);
        return m;
    }

    private static Map<String, Object> newFloorSummaryNode(String buildingName, int floor) {
        var m = new LinkedHashMap<String, Object>();
        m.put("building", buildingName);
        m.put("floor", floor);
        m.put("roomsMap", new LinkedHashMap<String, Map<String, Object>>());
        m.put("bedCount", 0);
        m.put("availCount", 0);
        m.put("reservedCount", 0);
        m.put("occupiedCount", 0);
        m.put("maintCount", 0);
        return m;
    }

    public Map<String, Object> transferWorkspace(Account account) throws SQLException {
        Integer fam = account.role() == Role.FAMILY ? account.id() : null;
        Integer eld = account.role() == Role.ELDERLY ? account.id() : null;
        LocalDate today = LocalDate.now(CenterTime.ZONE);
        boolean isStaff = account.role() == Role.STAFF;
        boolean isManager = account.role() == Role.MANAGER;
        boolean canCreate = Set.of(Role.FAMILY, Role.ELDERLY, Role.STAFF, Role.MANAGER).contains(account.role());
        try (var connection = Database.connect()) {
            if (!account.isAdmissionsViewer()) throw new SecurityException();
            var rows = admissions.allTransferRequests(connection, fam, eld);
            Map<Object,List<Map<String,Object>>> occupantsByRoom = (isStaff || isManager) && !rows.isEmpty()
                    ? indexOccupantsByRoom(admissions.roomOccupantsMedicalProfiles(connection), today) : Map.of();
            for (var row : rows) {
                if (row.get("admissionId") != null) {
                    row.put("admissionCode", formatAdmissionCode(row.get("admissionId")));
                }
                if (row.get("requestedAt") != null) {
                    row.put("requestedAtVi", formatDateTimeVi(row.get("requestedAt")));
                }
                if (row.get("reviewedAt") != null) {
                    row.put("reviewedAtVi", formatDateTimeVi(row.get("reviewedAt")));
                }
                if (row.get("invoiceCode") instanceof String code) {
                    row.put("invoiceShortCode", shortCode(code));
                }
                if (row.get("familyName") instanceof String f) {
                    row.put("familyClean", cleanPersonName(f));
                }
                enrichMedicalSummary(row, "elderlyBirth", "elderlyHistory", "elderlyAllergies", "elderlyCare", "elderlyMedical", today);
                Object trRoomId = row.get("targetRoomId");
                Object rowAdmId = row.get("admissionId");
                List<Map<String, Object>> proposedOcc = trRoomId != null
                        ? occupantsByRoom.getOrDefault(trRoomId, List.of()).stream()
                                .filter(occ -> !Objects.equals(occ.get("admissionId"), rowAdmId))
                                .toList()
                        : List.of();
                if (isStaff || isManager) row.put("proposedRoomOccupants", proposedOcc);
                else row.put("proposedRoomOccupants", List.of());

                BigDecimal invTotal = row.get("invoiceTotal") instanceof BigDecimal t ? t : BigDecimal.ZERO;
                BigDecimal invVerified = row.get("invoiceVerified") instanceof BigDecimal v ? v : BigDecimal.ZERO;
                row.put("invoiceBalance", invTotal.subtract(invVerified).max(BigDecimal.ZERO));

                if (row.get("offerFee") instanceof BigDecimal fee && row.get("offerVat") instanceof BigDecimal vat) {
                    row.put("offerTotal", fee.add(vat));
                    row.put("offerExpired", StayLifecycle.elapsed(row.get("holdUntil"), LocalDateTime.now(CenterTime.ZONE)));
                }
                Object st = row.get("status");
                if (Set.of("PENDING", "UNDER_REVIEW", "AWAITING_FAMILY").contains(st)
                        && !transferPriceAllowed((BigDecimal) row.get("currentRoomPrice"), (BigDecimal) row.get("targetMonthlyPrice"))) {
                    row.put("priceBlocked", true);
                    continue; // Existing requests can still be declined, rejected or cancelled.
                }
                if (Set.of("PENDING", "UNDER_REVIEW").contains(st)
                        && row.get("starts") != null && row.get("ends") != null && today.isBefore(LocalDate.parse(row.get("ends").toString()))) {
                    LocalDate starts = LocalDate.parse(row.get("starts").toString());
                    LocalDate ends = LocalDate.parse(row.get("ends").toString());
                    BigDecimal curPrice = row.get("currentRoomPrice") instanceof BigDecimal cur ? cur : BigDecimal.ZERO;
                    BigDecimal tgtPrice = row.get("targetMonthlyPrice") instanceof BigDecimal tgt ? tgt : BigDecimal.ZERO;
                    UpgradeQuote quote = computeUpgradeQuote(curPrice, tgtPrice, starts, ends, today);
                    row.put("transferQuote", quote.toMap());
                    boolean needsBeds = (isStaff && "PENDING".equals(st))
                            || (isManager && "UNDER_REVIEW".equals(st));
                    if (needsBeds && row.get("familyId") instanceof Number famIdNum) {
                        int admissionId = ((Number) row.get("admissionId")).intValue();
                        Integer companionId = row.get("companionId") instanceof Number n ? n.intValue() : null;
                        String elderlyGender = row.get("elderlyGender") instanceof String g ? g : "";
                        var beds = admissions.availableBeds(connection, row.get("targetRoomTypeId"),
                                famIdNum.intValue(), admissionId, companionId, elderlyGender);
                        row.put("availableBeds", beds);
                        row.put("availableBedRooms", groupBedsByRoomWithOccupants(beds, occupantsByRoom));
                    }
                }
            }
            var eligible = canCreate
                    ? admissions.eligibleTransferStays(connection, fam, eld, today)
                    : List.<Map<String, Object>>of();
            var roomTypes = canCreate ? admissions.roomTypes(connection) : List.<Map<String, Object>>of();
            for (var rt : roomTypes) {
                if (!(rt.get("displayName") instanceof String s && !s.isBlank())) {
                    rt.put("displayName", formatRoomTypeVi((String) rt.get("label")));
                }
            }

            for (var stay : eligible) {
                if (stay.get("admissionId") != null) {
                    stay.put("admissionCode", formatAdmissionCode(stay.get("admissionId")));
                }
                if (stay.get("familyName") instanceof String f) {
                    stay.put("familyClean", cleanPersonName(f));
                }
                enrichMedicalSummary(stay, "elderlyBirth", "elderlyHistory", "elderlyAllergies", "elderlyCare", "elderlyMedical", today);
                LocalDate starts = LocalDate.parse(stay.get("starts").toString());
                LocalDate ends = LocalDate.parse(stay.get("ends").toString());
                var month = StayLifecycle.monthAt(starts, today);
                stay.put("cycleDays", month.days());
                stay.put("usedDays", ChronoUnit.DAYS.between(month.start(), today));
                stay.put("remainingDays", month.daysLeft(today, ends));
                stay.put("endsVi", formatDateVi(stay.get("ends")));
            }
            return Map.of("transfers", rows, "eligibleStays", eligible, "roomTypes", roomTypes);
        }
    }

    public List<Map<String,Object>> transferOptions(Account account, int requestId, int roomType) throws SQLException {
        if (!Set.of(Role.STAFF, Role.MANAGER).contains(account.role()) || !account.isAdmissionsOperator()) {
            throw new SecurityException();
        }
        try (var c=Database.connect()) {
            var request=visibleRequest(c,account,requestId,false);
            if (!"ADMITTED".equals(request.get("status"))) throw new NoSuchElementException();
            if (!transferPriceAllowed((BigDecimal) admissions.currentRoomBillingInfo(c, requestId).get("currentRoomPrice"),
                    admissions.roomTypePrice(c, roomType))) return List.of();
            var beds=admissions.availableBeds(c,roomType,(int)request.get("familyId"),requestId,
                    (Integer)request.get("companionId"), admissions.elderlyGender(c,request.get("elderlyId")));
            if (beds.isEmpty()) return List.of();
            var ids=beds.stream().map(b -> (Integer)b.get("roomId")).distinct().toList();
            var occupants=indexOccupantsByRoom(admissions.roomOccupantsMedicalProfiles(c,ids),LocalDate.now(CenterTime.ZONE));
            for (var list:occupants.values()) for (var occ:list) {
                occ.remove("medical");
                occ.remove("birth");
            }
            return groupBedsByRoomWithOccupants(beds,occupants);
        }
    }

    private static Map<Object, List<Map<String, Object>>> indexOccupantsByRoom(
            List<Map<String, Object>> rawOccupants,
            LocalDate today
    ) {
        var map = new LinkedHashMap<Object, List<Map<String, Object>>>();
        for (var occ : rawOccupants) {
            if (occ.get("admissionId") != null) {
                occ.put("admissionCode", formatAdmissionCode(occ.get("admissionId")));
            }
            enrichMedicalSummary(occ, "birth", "history", "allergies", "care", "medical", today);
            map.computeIfAbsent(occ.get("roomId"), k -> new ArrayList<>()).add(occ);
        }
        return map;
    }

    private static void enrichMedicalSummary(
            Map<String, Object> target,
            String birthKey,
            String historyKey,
            String allergiesKey,
            String careKey,
            String medicalKey,
            LocalDate today
    ) {
        Object bRaw = target.get(birthKey);
        if (bRaw != null) {
            try {
                LocalDate bd = LocalDate.parse(bRaw.toString());
                target.put("elderlyAge", Period.between(bd, today).getYears());
                target.put("elderlyBirthVi", bd.format(VI_DATE));
            } catch (RuntimeException ignored) {
                target.put("elderlyAge", null);
            }
        }
        target.put("hasMedicalFile", target.get(medicalKey) instanceof String m && !m.isBlank());
        if (!(target.get(historyKey) instanceof String hs) || hs.isBlank()) {
            target.put(historyKey, "Chưa ghi nhận bệnh lý");
        }
        if (!(target.get(allergiesKey) instanceof String al) || al.isBlank()) {
            target.put(allergiesKey, "Không dị ứng");
        }
        if (!(target.get(careKey) instanceof String ca) || ca.isBlank()) {
            target.put(careKey, "Chăm sóc tiêu chuẩn");
        }
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> groupBedsByRoomWithOccupants(
            List<Map<String, Object>> freeBeds,
            Map<Object, List<Map<String, Object>>> occupantsByRoom
    ) {
        var rooms = groupBedsByRoom(freeBeds);
        for (var rm : rooms) {
            rm.put("occupantsDetail", occupantsByRoom.getOrDefault(rm.get("roomId"), List.of()));
        }
        return rooms;
    }

    public int openTransferCount(Account account) throws SQLException {
        Integer fam = account.role() == Role.FAMILY ? account.id() : null;
        Integer eld = account.role() == Role.ELDERLY ? account.id() : null;
        try (var connection = Database.connect()) {
            return admissions.countOpenTransferRequests(connection, fam, eld);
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
                if ("CANCELLED".equals(contract.get("contractStatus")) && !"CANCELLED".equals(status)) {
                    contract = Map.of();
                }
                if (!contract.isEmpty()) {
                    enrichContract(contract);
                    if (!"CANCELLED".equals(contract.get("contractStatus"))) {
                        details.put("roomMonthlyPrice", contract.get("roomFee"));
                        details.put("careMonthlyPrice", contract.get("careFee"));
                    }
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
            boolean discharged = "ADMITTED".equals(statusText) && ("COMPLETED".equals(stay.get("status")) || "ENDED".equals(stay.get("status")));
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
            details.put("canCancel", !Set.of("ADMITTED", "REJECTED", "CANCELLED").contains(statusText) && !hasVerifiedPayment);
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
                    if (Set.of("PENDING", "UNDER_REVIEW", "AWAITING_FAMILY", "AWAITING_PAYMENT").contains(tr.get("status")) && openTransfer == null) {
                        openTransfer = tr;
                    }
                }
                details.put("transfers", transfers);
                details.put("openTransfer", openTransfer);
                var billingInfo = admissions.currentRoomBillingInfo(connection, id);
                BigDecimal currentRoomPrice = billingInfo.get("currentRoomPrice") instanceof BigDecimal cur
                        ? cur : roomMonthly;
                LocalDate cycleAnchor = starts;
                details.put("currentRoomPrice", currentRoomPrice);
                details.put("cycleAnchorVi", cycleAnchor.format(VI_DATE));

                boolean activeStayOpen = "ACTIVE".equals(stay.get("status")) && today.isBefore(ends);
                boolean canRequestTransfer = activeStayOpen && openTransfer == null
                        && Set.of(Role.FAMILY, Role.ELDERLY, Role.STAFF, Role.MANAGER).contains(account.role());
                details.put("canRequestTransfer", canRequestTransfer);
                if (canRequestTransfer) {
                    var rts = admissions.roomTypes(connection).stream()
                            .filter(rt -> transferPriceAllowed(currentRoomPrice, (BigDecimal) rt.get("price"))).toList();
                    for (var rt : rts) {
                        if (!(rt.get("displayName") instanceof String s && !s.isBlank())) {
                            rt.put("displayName", formatRoomTypeVi((String) rt.get("label")));
                        }
                        BigDecimal tgtPrice = rt.get("price") instanceof BigDecimal p ? p : BigDecimal.ZERO;
                        UpgradeQuote rtQuote = computeUpgradeQuote(currentRoomPrice, tgtPrice, cycleAnchor, ends, today);
                        rt.put("estimatedMonthlyDiff", rtQuote.monthlyDiff());
                        rt.put("estimatedProratedFee", rtQuote.proratedRoomFee());
                        rt.put("estimatedVatFee", rtQuote.vatFee());
                        rt.put("estimatedTotalDue", rtQuote.totalDue());
                        rt.put("estimatedUsedDays", rtQuote.usedDays());
                        rt.put("estimatedRemainingDays", rtQuote.remainingDays());
                        rt.put("requiresPayment", rtQuote.totalDue().signum() > 0);
                    }
                    details.put("transferRoomTypes", rts);
                }
                Map<String, Object> transferPayment = attachLatestTransferInvoice(connection, transfers, details);
                boolean priceAllowed = openTransfer != null
                        && transferPriceAllowed(currentRoomPrice, (BigDecimal) openTransfer.get("targetMonthlyPrice"));
                if (priceAllowed && today.isBefore(ends) && Set.of("PENDING","UNDER_REVIEW").contains(openTransfer.get("status"))) {
                    BigDecimal tgtPrice = openTransfer.get("targetMonthlyPrice") instanceof BigDecimal p
                            ? p : BigDecimal.ZERO;
                    UpgradeQuote quote = computeUpgradeQuote(currentRoomPrice, tgtPrice, cycleAnchor, ends, today);
                    details.put("transferQuote", quote.toMap());
                }
                if (openTransfer != null) {
                    boolean hasTrPaid = "AWAITING_PAYMENT".equals(openTransfer.get("status"))
                            && transferPayment.get("verified") instanceof BigDecimal pv && pv.signum() > 0;
                    details.put("canCancelTransfer", !hasTrPaid
                            && Set.of(Role.FAMILY, Role.ELDERLY, Role.STAFF).contains(account.role()));
                }
                if (priceAllowed && "PENDING".equals(openTransfer.get("status"))
                        && (account.role() == Role.STAFF || account.role() == Role.MANAGER)) {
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
            details.put("autoContractTerms", buildStandardContractTerms(details));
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
            if ("ADMITTED".equals(request.get("status"))) {
                attachLatestTransferInvoice(connection, admissions.transfersForRequest(connection, id), details);
            }
            enrichDisplayFields(details);
            details.put("autoContractTerms", buildStandardContractTerms(details));
            return details;
        }
    }

    private Map<String, Object> attachLatestTransferInvoice(
            Connection connection,
            List<Map<String, Object>> transfers,
            Map<String, Object> target
    ) throws SQLException {
        for (var tr : transfers) {
            if (Set.of("AWAITING_PAYMENT", "APPROVED").contains(tr.get("status"))
                    && tr.get("id") instanceof Integer transferId) {
                var trInvoice = payments.transferInvoice(connection, transferId, false);
                if (!trInvoice.isEmpty() && trInvoice.get("invoiceId") != null) {
                    AdmissionPaymentService.enrichSepay(trInvoice, SepayConfig.fromEnvironment());
                    if (trInvoice.get("code") instanceof String trCode) {
                        trInvoice.put("shortCode", shortCode(trCode));
                    }
                    target.put("transfer", tr);
                    target.put("transferPayment", trInvoice);
                    target.put("transferPaymentTransactions",
                            payments.verifiedPayments(connection, trInvoice.get("invoiceId")));
                    return trInvoice;
                }
            }
        }
        return Map.of();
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

    public void addBed(String building, int floor, String room, String bed, int roomType) throws SQLException {
        addBed(building, floor, room, bed, null, roomType);
    }

    /** Adds a bed with a unique identifier code, creating floor/room when needed. */
    public void addBed(String building, int floor, String room, String bed, String customBedCode, int roomType)
            throws SQLException {
        String normalizedBuilding = building == null ? "" : building.trim();
        if (!Constants.FIXED_BUILDINGS.contains(normalizedBuilding)) {
            throw new IllegalArgumentException(Message.BUILDING_INVALID);
        }
        if (!Constants.FIXED_FLOORS.contains(floor)) {
            throw new IllegalArgumentException(Message.FLOOR_INVALID);
        }
        transaction(connection -> {
            var type = admissions.roomTypeCapacity(connection, roomType);
            if (type.isEmpty()) {
                throw new IllegalArgumentException(Message.ROOM_TYPE_INVALID);
            }
            var location = admissions.lockFloor(connection, normalizedBuilding, floor);
            int floorId = location.isEmpty()
                    ? admissions.insertFloor(connection, normalizedBuilding, floor)
                    : (Integer) location.get("id");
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
            String bedCode = resolveUniqueBedCode(connection, normalizedBuilding, floor, room, bed, customBedCode, null);
            admissions.insertBed(connection, roomId, bed, bedCode);
            return null;
        });
    }

    /** Creates or extends a room with 1..N beds (using optional custom name/code when count == 1). Returns beds created. */
    public int addRoomWithBeds(
            String building,
            int floor,
            String room,
            int roomType,
            int bedCount,
            String customBedName,
            String customBedCode
    ) throws SQLException {
        if (bedCount <= 0) {
            throw new IllegalArgumentException(Message.ADMISSION_CHOICE_INVALID);
        }
        if (bedCount == 1 && customBedName != null && !customBedName.isBlank()) {
            addBed(building, floor, room, customBedName.trim(), customBedCode, roomType);
            return 1;
        }
        String normalizedBuilding = building == null ? "" : building.trim();
        if (!Constants.FIXED_BUILDINGS.contains(normalizedBuilding)) {
            throw new IllegalArgumentException(Message.BUILDING_INVALID);
        }
        if (!Constants.FIXED_FLOORS.contains(floor)) {
            throw new IllegalArgumentException(Message.FLOOR_INVALID);
        }
        return transaction(connection -> {
            var type = admissions.roomTypeCapacity(connection, roomType);
            if (type.isEmpty()) {
                throw new IllegalArgumentException(Message.ROOM_TYPE_INVALID);
            }
            int maxBeds = ((Number) type.get("maxBeds")).intValue();
            if (bedCount > maxBeds) {
                throw new IllegalStateException(Message.ROOM_FULL);
            }
            var location = admissions.lockFloor(connection, normalizedBuilding, floor);
            int floorId = location.isEmpty()
                    ? admissions.insertFloor(connection, normalizedBuilding, floor)
                    : (Integer) location.get("id");
            if (!location.isEmpty() && !"ACTIVE".equals(location.get("status"))) {
                throw new IllegalStateException(Message.FLOOR_INACTIVE);
            }
            var existing = admissions.lockRoom(connection, floorId, room);
            if (!existing.isEmpty() && (!Integer.valueOf(roomType).equals(existing.get("type"))
                    || !"AVAILABLE".equals(existing.get("status")))) {
                throw new IllegalStateException(Message.ROOM_CONFLICT);
            }
            int roomId = existing.isEmpty() ? admissions.insertRoom(connection, floorId, room, roomType) : (Integer) existing.get("id");
            int existingCount = admissions.countBeds(connection, roomId);
            if (existingCount + bedCount > maxBeds) {
                throw new IllegalStateException(Message.ROOM_FULL);
            }
            for (int i = 0; i < bedCount; i++) {
                String bedName = nextAutoBedNumber(connection, roomId);
                String bedCode = resolveUniqueBedCode(connection, normalizedBuilding, floor, room, bedName,
                        bedCount == 1 ? customBedCode : null, null);
                admissions.insertBed(connection, roomId, bedName, bedCode);
            }
            return bedCount;
        });
    }

    /** Adds a bed inside an existing room by roomId, optionally providing a custom identifier code. */
    public void addBedInRoom(int roomId, String bed, String customBedCode) throws SQLException {
        transaction(connection -> {
            var roomRow = admissions.lockRoomById(connection, roomId);
            if (roomRow.isEmpty()) {
                throw new IllegalArgumentException(Message.ROOM_NOT_FOUND);
            }
            int roomTypeId = ((Number) roomRow.get("roomTypeId")).intValue();
            var type = admissions.roomTypeCapacity(connection, roomTypeId);
            if (admissions.countBeds(connection, roomId) >= (Integer) type.get("maxBeds")) {
                throw new IllegalStateException(Message.ROOM_FULL);
            }
            if (admissions.bedExists(connection, roomId, bed)) {
                throw new IllegalStateException(Message.BED_EXISTS);
            }
            String building = Objects.toString(roomRow.get("building"), "");
            int floor = ((Number) roomRow.get("floor")).intValue();
            String roomNumber = Objects.toString(roomRow.get("roomNumber"), "");
            String bedCode = resolveUniqueBedCode(connection, building, floor, roomNumber, bed, customBedCode, null);
            admissions.insertBed(connection, roomId, bed, bedCode);
            return null;
        });
    }

    /** Updates bed number and unique identifier code inside a room. */
    public void updateBed(int bedId, String newBedNumber, String customBedCode) throws SQLException {
        transaction(connection -> {
            var bedRow = admissions.lockBed(connection, bedId);
            if (bedRow.isEmpty()) {
                throw new IllegalArgumentException(Message.BED_NOT_FOUND);
            }
            int roomId = ((Number) bedRow.get("roomId")).intValue();
            if (admissions.bedExistsExcluding(connection, roomId, newBedNumber, bedId)) {
                throw new IllegalStateException(Message.BED_EXISTS);
            }
            String building = Objects.toString(bedRow.get("building"), "");
            int floor = ((Number) bedRow.get("floor")).intValue();
            String roomNumber = Objects.toString(bedRow.get("roomNumber"), "");
            String bedCode = resolveUniqueBedCode(connection, building, floor, roomNumber, newBedNumber, customBedCode, bedId);
            if (admissions.updateBed(connection, bedId, newBedNumber, bedCode) != 1) {
                throw new IllegalArgumentException(Message.BED_NOT_FOUND);
            }
            return null;
        });
    }

    /** Removes or archives a free bed from its room so total bed count decreases cleanly. */
    public void removeBed(int bedId) throws SQLException {
        transaction(connection -> {
            var bedRow = admissions.lockBed(connection, bedId);
            if (bedRow.isEmpty()) {
                throw new IllegalArgumentException(Message.BED_NOT_FOUND);
            }
            String st = Objects.toString(bedRow.get("status"), "");
            if ((!"AVAILABLE".equals(st) && !"MAINTENANCE".equals(st))
                    || admissions.isBedActivelyUsed(connection, bedId)
                    || admissions.isBedHeldByOtherOpenTransfer(connection, bedId, null)) {
                throw new IllegalStateException(Message.BED_IN_USE);
            }
            if ("MAINTENANCE".equals(st)) {
                admissions.setBedStatus(connection, bedId, "MAINTENANCE", "AVAILABLE");
            }
            int affected = admissions.isBedReferenced(connection, bedId)
                    ? admissions.archiveBed(connection, bedId)
                    : admissions.deleteBed(connection, bedId);
            if (affected != 1) {
                throw new IllegalStateException(Message.BED_IN_USE);
            }
            return null;
        });
    }

    /** Toggles a free bed between AVAILABLE and MAINTENANCE without removing its code/slot. */
    public void toggleBedMaintenance(int bedId) throws SQLException {
        transaction(connection -> {
            var bedRow = admissions.lockBed(connection, bedId);
            if (bedRow.isEmpty()) {
                throw new IllegalArgumentException(Message.BED_NOT_FOUND);
            }
            String st = Objects.toString(bedRow.get("status"), "");
            if ("AVAILABLE".equals(st)) {
                if (admissions.isBedActivelyUsed(connection, bedId)
                        || admissions.isBedHeldByOtherOpenTransfer(connection, bedId, null)) {
                    throw new IllegalStateException(Message.BED_MAINT_BUSY);
                }
                checked(admissions.setBedStatus(connection, bedId, "AVAILABLE", "MAINTENANCE"));
            } else if ("MAINTENANCE".equals(st)) {
                checked(admissions.setBedStatus(connection, bedId, "MAINTENANCE", "AVAILABLE"));
            } else {
                throw new IllegalStateException(Message.BED_MAINT_BUSY);
            }
            return null;
        });
    }

    /** Decommissions or deletes an entire room when all its beds are unoccupied and unreserved. */
    public void removeRoom(int roomId) throws SQLException {
        transaction(connection -> {
            var roomRow = admissions.lockRoomById(connection, roomId);
            if (roomRow.isEmpty()) {
                throw new IllegalArgumentException(Message.ROOM_NOT_FOUND);
            }
            if (admissions.countRoomBusyBeds(connection, roomId) > 0) {
                throw new IllegalStateException(Message.ROOM_IN_USE);
            }
            if (admissions.isRoomReferenced(connection, roomId)) {
                admissions.archiveRoom(connection, roomId);
            } else {
                admissions.deleteRoom(connection, roomId);
            }
            return null;
        });
    }

    /** Updates room number, upgrades/changes room type, optionally syncs bed codes, and increases/decreases bed count. */
    public void updateRoom(int roomId, String newRoomNumber, int newRoomTypeId, Integer desiredBedCount, boolean syncBedCodes)
            throws SQLException {
        transaction(connection -> {
            var roomRow = admissions.lockRoomById(connection, roomId);
            if (roomRow.isEmpty()) {
                throw new IllegalArgumentException(Message.ROOM_NOT_FOUND);
            }
            var type = admissions.roomTypeCapacity(connection, newRoomTypeId);
            if (type.isEmpty()) {
                throw new IllegalArgumentException(Message.ROOM_TYPE_INVALID);
            }
            int floorId = ((Number) roomRow.get("floorId")).intValue();
            int oldRoomTypeId = ((Number) roomRow.get("roomTypeId")).intValue();
            int newMaxBeds = ((Number) type.get("maxBeds")).intValue();
            if (admissions.roomNumberExistsExcluding(connection, floorId, newRoomNumber, roomId)) {
                throw new IllegalStateException(Message.ROOM_NUMBER_TAKEN);
            }
            var currentBeds = admissions.listRoomActiveBeds(connection, roomId);
            int curCount = currentBeds.size();
            int busyCount = admissions.countRoomBusyBeds(connection, roomId);
            if (oldRoomTypeId != newRoomTypeId && busyCount > 0) {
                throw new IllegalStateException(Message.ROOM_OCCUPIED_TYPE);
            }
            int targetCount = desiredBedCount == null ? curCount : desiredBedCount;
            if (targetCount < busyCount || targetCount > newMaxBeds || targetCount < 0) {
                if (desiredBedCount == null && curCount > newMaxBeds) {
                    throw new IllegalStateException(Message.ROOM_DOWNGRADE_CAPACITY.formatted(curCount, newMaxBeds));
                }
                throw new IllegalArgumentException(Message.ROOM_BED_COUNT_INVALID.formatted(busyCount, newMaxBeds));
            }
            admissions.updateRoomInfo(connection, roomId, newRoomNumber, newRoomTypeId);

            String building = Objects.toString(roomRow.get("building"), "");
            int floor = ((Number) roomRow.get("floor")).intValue();
            if (syncBedCodes) {
                for (var b : currentBeds) {
                    int bId = ((Number) b.get("bedId")).intValue();
                    String bn = Objects.toString(b.get("bedNumber"), "");
                    String newCode = resolveUniqueBedCode(connection, building, floor, newRoomNumber, bn, null, bId);
                    admissions.updateBed(connection, bId, bn, newCode);
                }
            }
            if (targetCount > curCount) {
                int toAdd = targetCount - curCount;
                for (int i = 0; i < toAdd; i++) {
                    String bedName = nextAutoBedNumber(connection, roomId);
                    String bedCode = resolveUniqueBedCode(connection, building, floor, newRoomNumber, bedName, null, null);
                    admissions.insertBed(connection, roomId, bedName, bedCode);
                }
            } else if (targetCount < curCount) {
                int toRemove = curCount - targetCount;
                for (int i = currentBeds.size() - 1; i >= 0 && toRemove > 0; i--) {
                    var b = currentBeds.get(i);
                    int bId = ((Number) b.get("bedId")).intValue();
                    if ("AVAILABLE".equals(b.get("status"))
                            && !admissions.isBedActivelyUsed(connection, bId)
                            && !admissions.isBedHeldByOtherOpenTransfer(connection, bId, null)) {
                        int aff = admissions.isBedReferenced(connection, bId)
                                ? admissions.archiveBed(connection, bId)
                                : admissions.deleteBed(connection, bId);
                        if (aff == 1) {
                            toRemove--;
                        }
                    }
                }
                if (toRemove > 0) {
                    throw new IllegalStateException(Message.BED_IN_USE);
                }
            }
            return null;
        });
    }

    private String nextAutoBedNumber(Connection connection, int roomId) throws SQLException {
        for (int n = 1; n <= 99; n++) {
            String candidate = "G" + n;
            if (!admissions.bedExists(connection, roomId, candidate)) {
                return candidate;
            }
        }
        return "G" + System.currentTimeMillis() % 10000;
    }

    private String resolveUniqueBedCode(
            Connection connection,
            String building,
            int floor,
            String roomNumber,
            String bedNumber,
            String customBedCode,
            Integer excludeBedId
    ) throws SQLException {
        if (customBedCode != null && !customBedCode.isBlank()) {
            String cleaned = customBedCode.trim().toUpperCase(Locale.ROOT);
            if (cleaned.length() > 40 || !cleaned.matches("[A-Z0-9._-]+")) {
                throw new IllegalArgumentException(Message.BED_CODE_INVALID);
            }
            if (admissions.bedCodeExists(connection, cleaned, excludeBedId)) {
                throw new IllegalStateException(Message.BED_CODE_EXISTS);
            }
            return cleaned;
        }
        String bPrefix = building.contains("A") ? "A" : (building.contains("B") ? "B" : "T" + floor);
        String rClean = roomNumber == null ? "R" : roomNumber.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
        String gClean = bedNumber == null ? "G" : bedNumber.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
        String base = bPrefix + "-" + (rClean.isEmpty() ? "R" : rClean) + "-" + (gClean.isEmpty() ? "G" : gClean);
        if (base.length() > 34) {
            base = base.substring(0, 34);
        }
        if (!admissions.bedCodeExists(connection, base, excludeBedId)) {
            return base;
        }
        String withFloor = bPrefix + floor + "-" + (rClean.isEmpty() ? "R" : rClean) + "-" + (gClean.isEmpty() ? "G" : gClean);
        if (withFloor.length() > 34) {
            withFloor = withFloor.substring(0, 34);
        }
        if (!admissions.bedCodeExists(connection, withFloor, excludeBedId)) {
            return withFloor;
        }
        for (int i = 2; i < 1000; i++) {
            String seq = base + "-" + i;
            if (seq.length() <= 40 && !admissions.bedCodeExists(connection, seq, excludeBedId)) {
                return seq;
            }
        }
        throw new IllegalStateException(Message.BED_CODE_EXISTS);
    }

    public void updateRoomTypePrice(int roomTypeId, BigDecimal price, String description) throws SQLException {
        if (price == null || price.signum() <= 0 || price.scale() > 0 || price.compareTo(new BigDecimal("1000000000")) > 0) {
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

    private static boolean isApplicantRole(Role role) {
        return role == Role.FAMILY || role == Role.ELDERLY;
    }

    static void validateEnrollment(AdmissionEnrollment form, LocalDate today) {
        validateEnrollment(form, today, false);
    }

    static void validateEnrollment(AdmissionEnrollment form, LocalDate today, boolean selfRegistration) {
        if (form.name() == null || !ELDERLY_NAME.matcher(form.name().trim()).matches()) {
            throw new IllegalArgumentException(Message.ELDERLY_NAME_INVALID);
        }
        if (form.elderlyCccd() == null || !Constants.CCCD.matcher(form.elderlyCccd()).matches()
                || form.familyCccd() == null || !Constants.CCCD.matcher(form.familyCccd()).matches()) {
            throw new IllegalArgumentException(Message.CCCD_INVALID);
        }
        if (!selfRegistration && form.elderlyCccd().equals(form.familyCccd())) {
            throw new IllegalArgumentException(Message.CCCD_DUPLICATE_SAME);
        }
        if (form.birth() == null || form.birth().isAfter(today)) {
            throw new IllegalArgumentException(Message.ADMISSION_DATES_INCONSISTENT);
        }
        int age = Period.between(form.birth(), today).getYears();
        if (age < Constants.MIN_ELDERLY_AGE || age > Constants.MAX_ELDERLY_AGE) {
            throw new IllegalArgumentException(Message.ELDERLY_AGE_INVALID.formatted(
                    Constants.MIN_ELDERLY_AGE, Constants.MAX_ELDERLY_AGE));
        }
        if (form.starts() == null || form.ends() == null
                || form.starts().isBefore(today) || !form.ends().isAfter(form.starts())) {
            throw new IllegalArgumentException(Message.ADMISSION_DATES_INCONSISTENT);
        }
        if (form.starts().isAfter(today.plusMonths(Constants.MAX_FUTURE_ADMISSION_MONTHS))) {
            throw new IllegalArgumentException(Message.ADMISSION_START_TOO_FAR.formatted(
                    Constants.MAX_FUTURE_ADMISSION_MONTHS));
        }
    }

    private int insertEnrollmentRows(Connection connection, Account account, AdmissionEnrollment form) throws SQLException {
        boolean selfRegistration = account.role() == Role.ELDERLY;
        if (selfRegistration && admissions.hasActiveElderlyUserId(connection, account.id())) {
            throw new IllegalStateException(Message.ELDERLY_ACCOUNT_ACTIVE);
        }
        if (admissions.hasActiveElderlyCitizenId(connection, form.elderlyCccd())) {
            throw new IllegalStateException(Message.CCCD_ELDERLY_ACTIVE);
        }
        int elderly = admissions.insertElderly(connection, form, selfRegistration ? account.id() : null);
        admissions.insertFamilyRelationship(connection, account.id(), elderly, form);
        int id = admissions.insertRequest(connection, elderly, account.id(), form);
        StayLifecycle.audit(connection,id,account.id(),"CREATE","PENDING");
        for (int service : form.services()) {
            if (admissions.insertRequestService(connection, id, service) != 1) {
                throw new IllegalArgumentException(Message.SERVICE_UNAVAILABLE);
            }
        }
        // OCR is a preview. Only the clinical workflow records verified measurements.
        return id;
    }

    /** Creates the elderly profile, the contact link and the request for either a family member or the elderly resident. */
    public int create(Account account, AdmissionEnrollment form) throws SQLException {
        if (!isApplicantRole(account.role())) {
            throw new SecurityException();
        }
        boolean selfRegistration = account.role() == Role.ELDERLY;
        validateEnrollment(form, LocalDate.now(CenterTime.ZONE), selfRegistration);
        return transaction(connection -> {
            if (!admissions.roomTypeExists(connection, form.roomType())) {
                throw new IllegalArgumentException(Message.ROOM_TYPE_INVALID);
            }
            if (form.companionRequestId() != null
                    && !admissions.isValidCompanionRequest(connection, account.id(), form.companionRequestId())) {
                throw new IllegalArgumentException(Message.COMPANION_INVALID);
            }
            admissions.updateUserCitizenId(connection, account.id(),
                    selfRegistration ? form.elderlyCccd() : form.familyCccd());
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
                    shareRoom ? id1 : null, second.services(), second.proof(), second.medical());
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
            if (!account.isAdmissionsViewer()) throw new SecurityException();
            var current = visibleRequest(connection, account, id, true);
            String status = (String) current.get("status");
            int elderly = (Integer) current.get("elderlyId");
            int family = (Integer) current.get("familyId");
            var replacedFiles = new ArrayList<String>();
            String next;
            if (Set.of("draft","approveContract","reviseContract","confirm").contains(change.action())) {
                StayLifecycle.requireHold(connection, id);
                if (!LocalDate.now(CenterTime.ZONE).isBefore(LocalDate.parse(current.get("ends").toString()))) {
                    throw new IllegalStateException(Message.STAY_EXPIRED);
                }
            }
            if (change.transferId() != null) {
                var selected = admissions.findOpenTransfer(connection,id,true);
                if (!change.transferId().equals(selected.get("id"))) {
                    throw new IllegalStateException("Yêu cầu chuyển phòng đã thay đổi. Vui lòng tải lại danh sách.");
                }
            }
            if (Set.of("requestTransfer","proposeTransferBed","approveTransfer","acceptTransfer").contains(change.action())) {
                StayLifecycle.requireActive(connection,id,LocalDate.now(CenterTime.ZONE));
                if (!Jdbc.one(connection, """
                        SELECT TOP 1 RequestID FROM dbo.AdmissionRequests WHERE OriginalRequestID=?
                        AND RequestType IN ('EXTENSION','DISCHARGE') AND Status IN ('PENDING','APPROVED')
                        """,id).isEmpty()) throw new IllegalStateException("Đang xử lý gia hạn hoặc xuất viện.");
            }
            switch (change.action()) {
                case "supplement" -> {
                    requireApplicant(account, status, "NEEDS_DOCUMENTS");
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
                    String actorTitle = account.role() == Role.ELDERLY ? "Cư dân đã bổ sung giấy tờ" : "Gia đình đã bổ sung giấy tờ";
                    admissions.notifyStaffRole(connection, "Staff", "Receptionist",
                            actorTitle,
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
                    String terms = resolveDraftTerms(connection, id, current, change.note());
                    draftContract(connection, account.id(), id, terms);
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
                    requireApplicant(account, status, "WAITING_CONFIRMATION");
                    checked(admissions.confirmContract(connection, id));
                    freezeContract(connection, id, current);
                    payments.ensureInitialInvoice(connection, id);
                    admissions.notifyStaffRole(connection, "Staff", "Cashier",
                            "Hóa đơn đầu kỳ mới chờ đối soát",
                            Message.NOTICE_ADMISSION_PREFIX + id + " đã xác nhận hợp đồng.");
                    String whoConfirmed = account.role() == Role.ELDERLY ? "Cư dân" : "Gia đình";
                    admissions.notifyStaffRole(connection, "Staff", "Receptionist",
                            whoConfirmed + " đã xác nhận hợp đồng",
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
                    if (!Set.of(Role.FAMILY, Role.ELDERLY, Role.STAFF, Role.MANAGER).contains(account.role())) {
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
                    if (isApplicantRole(account.role())) {
                        admissions.notifyStaffRole(connection, "Staff", "Receptionist",
                                Message.NOTICE_ADMISSION_CANCELLED,
                                Message.NOTICE_ADMISSION_PREFIX + id + ": " + change.note());
                    } else {
                        notifyFamily(connection, family, id, Message.NOTICE_ADMISSION_CANCELLED, change.note());
                    }
                    next = "CANCELLED";
                }
                case "checkOut" -> throw new IllegalStateException("Vui lòng hoàn tất bàn giao trong Quá trình lưu trú.");
                case "requestTransfer" -> {
                    if (!Set.of(Role.FAMILY, Role.ELDERLY, Role.STAFF, Role.MANAGER).contains(account.role())) {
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
                    BigDecimal roomPrice = change.targetRoomType() == null ? null
                            : admissions.roomTypePrice(connection, change.targetRoomType());
                    if (roomPrice == null) throw new IllegalArgumentException(Message.ROOM_TYPE_INVALID);
                    requireTransferPrice((BigDecimal) admissions.currentRoomBillingInfo(connection, id).get("currentRoomPrice"),
                            roomPrice);
                    boolean operatorCreating = account.role() == Role.STAFF || account.role() == Role.MANAGER;
                    Integer proposedBed = operatorCreating ? change.bed() : null;
                    if (operatorCreating && proposedBed == null) {
                        throw new IllegalArgumentException(Message.ADMISSION_CHOICE_INVALID);
                    }
                    String initialStatus = operatorCreating ? "UNDER_REVIEW" : "PENDING";
                    if (proposedBed != null) {
                        validateProposedTransferBed(admissions, connection, proposedBed, change.targetRoomType(),
                                activeStay.get("bedId"), family, elderly, null);
                    }
                    int transferId = admissions.insertTransferRequest(connection, id, elderly, family, account.id(),
                            change.targetRoomType(), proposedBed, initialStatus, today, ends, change.note());
                    if (account.role() == Role.MANAGER) {
                        var created = admissions.findOpenTransfer(connection, id, true);
                        BigDecimal targetPrice = created.get("targetMonthlyPrice") instanceof BigDecimal tgt
                                ? tgt : BigDecimal.ZERO;
                        issueTransferOfferAndHoldBed(connection, id, transferId, account.id(), current, activeStay,
                                proposedBed, change.targetRoomType(), targetPrice, change.note(), family, today, ends);
                    } else if (proposedBed != null) {
                        String bedLabel = admissions.bedLocationLabel(connection, proposedBed);
                        admissions.notifyManagers(connection, Message.NOTICE_TRANSFER_UNDER_REVIEW,
                                Message.NOTICE_ADMISSION_PREFIX + id + ": Nhân viên đề xuất chuyển sang " + bedLabel
                                        + " (" + change.note() + ").");
                        notifyTransferParties(admissions, connection, family, current.get("elderlyUserId"),
                                id, Message.NOTICE_TRANSFER_UNDER_REVIEW,
                                "Nhân viên đã lập đề xuất chuyển sang " + bedLabel + " và gửi Quản lý xét duyệt.");
                    } else {
                        admissions.notifyStaffRole(connection, "Staff", "Receptionist",
                                Message.NOTICE_TRANSFER_REQUESTED,
                                Message.NOTICE_ADMISSION_PREFIX + id + ": " + change.note());
                    }
                    next = "ADMITTED";
                }
                case "proposeTransferBed" -> {
                    if (account.role() != Role.STAFF) {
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
                    if (!"PENDING".equals(openTransfer.get("status"))) {
                        throw new IllegalStateException(Message.TRANSFER_ALREADY_OPEN);
                    }
                    if (change.bed() == null) {
                        throw new IllegalArgumentException(Message.ADMISSION_CHOICE_INVALID);
                    }
                    requireTransferPrice((BigDecimal) admissions.currentRoomBillingInfo(connection, id).get("currentRoomPrice"),
                            (BigDecimal) openTransfer.get("targetMonthlyPrice"));
                    int proposedBed = change.bed();
                    validateProposedTransferBed(admissions, connection, proposedBed, openTransfer.get("roomTypeId"),
                            activeStay.get("bedId"), family, elderly, openTransfer.get("id"));
                    checked(admissions.updateTransferStatus(connection, openTransfer.get("id"),
                            "PENDING", "UNDER_REVIEW", account.id(), proposedBed, change.note()));
                    String bedLabel = admissions.bedLocationLabel(connection, proposedBed);
                    admissions.notifyManagers(connection, Message.NOTICE_TRANSFER_UNDER_REVIEW,
                            Message.NOTICE_ADMISSION_PREFIX + id + ": Đề xuất chuyển sang " + bedLabel
                                    + (change.note() == null || change.note().isBlank() ? "" : " (" + change.note() + ")"));
                    notifyTransferParties(admissions, connection, family, current.get("elderlyUserId"),
                            id, Message.NOTICE_TRANSFER_UNDER_REVIEW,
                            "Nhân viên đã chọn giường đề xuất (" + bedLabel + ") và chuyển Quản lý duyệt.");
                    next = "ADMITTED";
                }
                case "approveTransfer" -> {
                    if (account.role() != Role.MANAGER) {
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
                    String trStatus = String.valueOf(openTransfer.get("status"));
                    if (!"UNDER_REVIEW".equals(trStatus)) {
                        throw new IllegalStateException(Message.ADMISSION_WRONG_STEP);
                    }
                    Integer newBedObj = (Integer) openTransfer.get("bedId");
                    if (newBedObj == null || change.bed() != null && !newBedObj.equals(change.bed())) {
                        throw new IllegalArgumentException(Message.ADMISSION_CHOICE_INVALID);
                    }
                    int newBedId = newBedObj;
                    Object targetRoomTypeId = openTransfer.get("roomTypeId");
                    validateProposedTransferBed(admissions, connection, newBedId, targetRoomTypeId,
                            activeStay.get("bedId"), family, elderly, openTransfer.get("id"));
                    LocalDate today = LocalDate.now(CenterTime.ZONE);
                    LocalDate ends = LocalDate.parse(current.get("ends").toString());
                    BigDecimal targetPrice = openTransfer.get("targetMonthlyPrice") instanceof BigDecimal tgt
                            ? tgt : BigDecimal.ZERO;
                    int transferId = (int) openTransfer.get("id");
                    issueTransferOfferAndHoldBed(connection, id, transferId, account.id(), current, activeStay,
                            newBedId, targetRoomTypeId, targetPrice, change.note(), family, today, ends);
                    next = "ADMITTED";
                }
                case "acceptTransfer" -> {
                    if (account.role() != Role.FAMILY && account.role() != Role.ELDERLY) {
                        throw new SecurityException();
                    }
                    if (!"ADMITTED".equals(status)) {
                        throw new IllegalStateException(Message.ADMISSION_WRONG_STEP);
                    }
                    var tr = admissions.findOpenTransfer(connection,id,true);
                    var stay = admissions.lockActiveStay(connection,id);
                    if (!"AWAITING_FAMILY".equals(tr.get("status")) || change.transferId()==null
                            || !change.transferId().equals(tr.get("id")) || stay.isEmpty()) {
                        throw new IllegalStateException(Message.ADMISSION_WRONG_STEP);
                    }
                    int transferId = change.transferId();
                    // Use the approved price, even if the catalog has changed since the offer.
                    requireTransferPrice((BigDecimal) admissions.currentRoomBillingInfo(connection, id).get("currentRoomPrice"),
                            (BigDecimal) tr.get("targetMonthlyPrice"));
                    var accepted = admissions.acceptOffer(connection,id,transferId,account.id(),LocalDateTime.now(CenterTime.ZONE));
                    if (accepted.isEmpty()) {
                        throw new IllegalStateException("Đề xuất đã hết hạn hoặc thông tin lưu trú đã thay đổi.");
                    }
                    int newBed = (int) accepted.get("bedId");
                    BigDecimal total = (BigDecimal) accepted.get("total");
                    String actorLabel = account.role() == Role.ELDERLY ? "Người cao tuổi" : "Gia đình";
                    StayLifecycle.audit(connection,id,account.id(),
                            account.role() == Role.ELDERLY ? "ELDERLY_ACCEPTED" : "FAMILY_ACCEPTED",
                            "Đề xuất #" + transferId + " · Giường #" + newBed + " · " + formatVndAmount(total) + " ₫");
                    if (total.signum()>0) {
                        checked(admissions.updateTransferStatus(connection,transferId,"AWAITING_FAMILY",
                                "AWAITING_PAYMENT",account.id(),newBed,(String)tr.get("reviewNote")));
                        String code = payments.issueTransferInvoice(connection,transferId);
                        notifyTransferParties(admissions,connection,family,current.get("elderlyUserId"),id,
                                Message.NOTICE_TRANSFER_AWAITING_PAYMENT, actorLabel + " đã đồng ý. Vui lòng thanh toán "
                                        + formatVndAmount(total) + " ₫ theo hóa đơn " + shortCode(code)
                                        + " trước " + formatDateTimeVi(tr.get("offerDeadline")) + " để chuyển phòng.");
                    } else {
                        checked(admissions.occupyBedForTransfer(connection,newBed,tr.get("roomTypeId")));
                        finalizeTransferSwap(admissions,connection,id,tr,stay,newBed,account.id(),
                                (String)tr.get("reviewNote"),family,current.get("elderlyUserId"));
                    }
                    next = "ADMITTED";
                }
                case "declineTransfer" -> {
                    if (account.role() != Role.FAMILY && account.role() != Role.ELDERLY) {
                        throw new SecurityException();
                    }
                    if (!"ADMITTED".equals(status)) {
                        throw new IllegalStateException(Message.ADMISSION_WRONG_STEP);
                    }
                    var tr = admissions.findOpenTransfer(connection,id,true);
                    if (!"AWAITING_FAMILY".equals(tr.get("status")) || !Objects.equals(change.transferId(),tr.get("id"))) {
                        throw new IllegalStateException(Message.ADMISSION_WRONG_STEP);
                    }
                    String actorLabel = account.role() == Role.ELDERLY ? "Người cao tuổi" : "Gia đình";
                    String reason = actorLabel + " từ chối đề xuất #" + tr.get("id") + ". Cư dân tiếp tục ở giường cũ.";
                    abortOpenTransfer(admissions,payments,connection,tr,"REJECTED",account.id(),reason);
                    admissions.notifyStaffRole(connection,"Staff","Receptionist",Message.NOTICE_TRANSFER_REJECTED,reason);
                    admissions.notifyManagers(connection,Message.NOTICE_TRANSFER_REJECTED,reason);
                    notifyTransferParties(admissions,connection,family,current.get("elderlyUserId"),id,
                            Message.NOTICE_TRANSFER_REJECTED,reason);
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
                    String trStatus = String.valueOf(openTransfer.get("status"));
                    if (account.role() == Role.STAFF && !"PENDING".equals(trStatus)) {
                        throw new IllegalStateException(Message.ADMISSION_WRONG_STEP);
                    }
                    if (account.role() == Role.MANAGER && !"UNDER_REVIEW".equals(trStatus)) {
                        throw new IllegalStateException(Message.ADMISSION_WRONG_STEP);
                    }
                    abortOpenTransfer(admissions, payments, connection, openTransfer,
                            "REJECTED", account.id(), change.note());
                    notifyTransferParties(admissions, connection, family, current.get("elderlyUserId"),
                            id, Message.NOTICE_TRANSFER_REJECTED, change.note());
                    next = "ADMITTED";
                }
                case "cancelTransfer" -> {
                    if (!Set.of(Role.FAMILY, Role.ELDERLY, Role.STAFF, Role.MANAGER).contains(account.role())) {
                        throw new SecurityException();
                    }
                    if (!"ADMITTED".equals(status)) {
                        throw new IllegalStateException(Message.ADMISSION_WRONG_STEP);
                    }
                    var openTransfer = admissions.findOpenTransfer(connection, id, true);
                    if (openTransfer.isEmpty()) {
                        throw new IllegalStateException(Message.ADMISSION_WRONG_STEP);
                    }
                    String prevStatus = String.valueOf(openTransfer.get("status"));
                    if ("AWAITING_FAMILY".equals(prevStatus)
                            && account.role()!=Role.MANAGER && account.role()!=Role.STAFF) {
                        throw new IllegalStateException("Gia đình vui lòng dùng nút từ chối đề xuất.");
                    }
                    abortOpenTransfer(admissions, payments, connection, openTransfer,
                            "CANCELLED", account.id(), change.note());
                    String cancelText = change.note() == null || change.note().isBlank()
                            ? "Yêu cầu đổi phòng đã được hủy."
                            : "Yêu cầu đổi phòng đã hủy: " + change.note();
                    if (account.role() == Role.STAFF || account.role() == Role.MANAGER) {
                        notifyTransferParties(admissions, connection, family, current.get("elderlyUserId"),
                                id, Message.NOTICE_TRANSFER_CANCELLED, cancelText);
                    } else {
                        admissions.notifyStaffRole(connection, "Staff", "Receptionist",
                                Message.NOTICE_TRANSFER_CANCELLED,
                                Message.NOTICE_ADMISSION_PREFIX + id + ": " + cancelText);
                        if (Set.of("UNDER_REVIEW", "AWAITING_FAMILY", "AWAITING_PAYMENT").contains(prevStatus)) {
                            admissions.notifyManagers(connection, Message.NOTICE_TRANSFER_CANCELLED,
                                    Message.NOTICE_ADMISSION_PREFIX + id + ": " + cancelText);
                        }
                    }
                    next = "ADMITTED";
                }
                default -> throw new IllegalArgumentException(Message.INVALID_ACTION);
            }
            checked(admissions.setStatus(connection, id, next));
            StayLifecycle.audit(connection,id,account.id(),change.action(),status + " → " + next
                    + (change.bed()==null ? "" : " · Giường #" + change.bed()));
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
        admissions.lockRoomForBed(connection,bed);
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

    private void issueTransferOfferAndHoldBed(
            Connection connection,
            int originalId,
            int transferId,
            int managerId,
            Map<String, Object> current,
            Map<String, Object> activeStay,
            int newBedId,
            Object targetRoomTypeId,
            BigDecimal targetPrice,
            String note,
            int family,
            LocalDate today,
            LocalDate ends
    ) throws SQLException {
        var billing = admissions.currentRoomBillingInfo(connection, originalId);
        if (billing.get("contractId") == null) {
            throw new IllegalStateException(Message.INVOICE_MISSING);
        }
        LocalDate cycleAnchor = LocalDate.parse(billing.get("contractStart").toString());
        BigDecimal currentPrice = billing.get("currentRoomPrice") instanceof BigDecimal cur
                ? cur : BigDecimal.ZERO;
        UpgradeQuote quote = computeUpgradeQuote(currentPrice, targetPrice, cycleAnchor, ends, today);
        StayLifecycle.billCycles(connection, originalId, today);
        checked(Jdbc.update(connection, """
                UPDATE dbo.AdmissionRequests SET ApprovedRoomFee=?, TransferApprover=?
                WHERE RequestID=? AND Status='UNDER_REVIEW'
                """, targetPrice, managerId, transferId));
        if (admissions.reserveBedForTransfer(connection, newBedId, targetRoomTypeId) != 1) {
            throw new IllegalStateException(Message.BED_UNAVAILABLE);
        }
        var periodEnd = today.plusDays(quote.remainingDays());
        var deadline = LocalDateTime.now(CenterTime.ZONE).withNano(0).plusHours(Constants.BED_RESERVATION_HOURS);
        if (deadline.isAfter(periodEnd.atStartOfDay())) {
            deadline = periodEnd.atStartOfDay();
        }
        checked(admissions.saveOffer(connection, transferId, billing.get("contractId"), activeStay.get("id"),
                newBedId, currentPrice, quote.proratedRoomFee(), quote.vatFee(), today, periodEnd, deadline));
        checked(admissions.updateTransferStatus(connection, transferId, "UNDER_REVIEW", "AWAITING_FAMILY",
                managerId, newBedId, note));
        String text = "Đã giữ " + admissions.bedLocationLabel(connection, newBedId)
                + " đến " + deadline.format(VI_DATETIME) + ". Phí chuyển phòng "
                + formatVndAmount(quote.totalDue()) + " ₫. Gia đình hoặc người cao tuổi vui lòng xem và xác nhận tại Yêu cầu chuyển giường.";
        notifyTransferParties(admissions, connection, family, current.get("elderlyUserId"),
                originalId, "Chuyển phòng chờ gia đình / cư dân xác nhận", text);
    }

    /** Drafts the contract with automatic terms, optionally edited in CONTRACT_CHANGES or extended by note. */
    public static String buildStandardContractTerms(Map<String, Object> d) {
        String elderly = Objects.toString(d.get("elderly"), "—");
        String eCccd = Objects.toString(d.get("elderlyCccd"), "").trim();
        String family = Objects.toString(d.get("familyClean") != null ? d.get("familyClean") : d.get("family"), "—");
        String fCccd = Objects.toString(d.get("familyCccd"), "").trim();
        String starts = Objects.toString(d.get("startsVi"), Objects.toString(d.get("starts"), "—"));
        String ends = Objects.toString(d.get("endsVi"), Objects.toString(d.get("ends"), "—"));
        String building = Objects.toString(d.get("building"), "").trim();
        String floor = Objects.toString(d.get("floor"), "").trim();
        String room = Objects.toString(d.get("room"), "").trim();
        String bed = Objects.toString(d.get("bed"), "").trim();
        String roomLoc = building.isEmpty()
                ? "Theo phân bổ phòng của trung tâm"
                : building + " · Tầng " + floor + " · Phòng " + room + " · Giường " + bed;
        BigDecimal sub = d.get("subtotalMonthly") instanceof BigDecimal b ? b : BigDecimal.ZERO;
        BigDecimal vat = d.get("vatMonthly") instanceof BigDecimal v ? v : BigDecimal.ZERO;
        BigDecimal total = d.get("totalWithVatMonthly") instanceof BigDecimal t ? t : sub.add(vat);
        String relationship = Objects.toString(d.get("relationship"), "").trim();
        String partyLine = "Bản thân".equals(relationship)
                ? "1. Cư dân tự đăng ký lưu trú: " + elderly + (eCccd.isEmpty() ? "" : " (CCCD: " + eCccd + ")") + "."
                : "1. Cư dân lưu trú: " + elderly + (eCccd.isEmpty() ? "" : " (CCCD: " + eCccd + ")")
                        + " — Đại diện gia đình: " + family + (fCccd.isEmpty() ? "" : " (CCCD: " + fCccd + ")") + ".";
        return String.join("\n",
                partyLine,
                "2. Thời hạn lưu trú: từ " + starts + " đến " + ends + ".",
                "3. Vị trí lưu trú đã thống nhất: " + roomLoc + ".",
                "4. Chi phí mỗi tháng: tạm tính " + formatVndAmount(sub)
                        + " ₫ + thuế VAT (10%) " + formatVndAmount(vat)
                        + " ₫ = " + formatVndAmount(total) + " ₫/kỳ (bao gồm phí phòng và các dịch vụ kèm theo đã đăng ký).",
                "5. Chu kỳ thanh toán & giữ giường: Kỳ đầu thu trước khi tiếp nhận. Các kỳ tiếp theo bắt đầu vào ngày tương ứng với ngày bắt đầu hợp đồng mỗi tháng, hoặc ngày cuối tháng nếu tháng đó thiếu ngày. Không tính ngày kết thúc. Kỳ lẻ và phí nâng hạng tính theo số ngày áp dụng trên tổng số ngày thực tế của kỳ. Giường được giữ tối đa 72 giờ kể từ khi chốt phòng.",
                "6. Quyền, nghĩa vụ & xuất viện: Trung tâm đảm bảo chăm sóc, theo dõi sức khỏe ban đầu và định kỳ theo kế hoạch; gia đình phối hợp thanh toán đúng hạn và cung cấp đầy đủ thông tin y tế. Khi kết thúc lưu trú hoặc xuất viện sớm, hai bên bàn giao phòng và đối soát chi phí phát sinh (nếu có).");
    }

    private String resolveDraftTerms(Connection connection, int id, Map<String, Object> request, String submittedNote)
            throws SQLException {
        String cleanNote = submittedNote == null ? "" : submittedNote.trim();
        if (!cleanNote.isEmpty() && "CONTRACT_CHANGES".equals(request.get("status"))) {
            return cleanNote;
        }
        var details = admissions.details(connection, id);
        details.putAll(request);
        enrichDisplayFields(details);
        BigDecimal roomMonthly = details.get("roomMonthlyPrice") instanceof BigDecimal rm ? rm : BigDecimal.ZERO;
        BigDecimal careMonthly = details.get("careMonthlyPrice") instanceof BigDecimal cm ? cm : BigDecimal.ZERO;
        BigDecimal subMonthly = roomMonthly.add(careMonthly);
        BigDecimal vatMonthly = AdmissionPaymentService.vatAmount(subMonthly);
        details.put("subtotalMonthly", subMonthly);
        details.put("vatMonthly", vatMonthly);
        details.put("totalWithVatMonthly", subMonthly.add(vatMonthly));
        String baseTerms = buildStandardContractTerms(details);
        if (cleanNote.isEmpty()) {
            return baseTerms;
        }
        String merged = baseTerms + "\n7. Ghi chú / Điều khoản bổ sung: " + cleanNote;
        return merged.length() > 12000 ? merged.substring(0, 12000) : merged;
    }

    /** Legacy contracts have no stored original. Preserve their current version before any further change. */
    public static void preserveLegacyContract(Connection c,int root) throws SQLException {
        if (!Jdbc.one(c, """
                SELECT ContractID FROM dbo.Contracts WITH (UPDLOCK,HOLDLOCK)
                WHERE RequestID=? AND Status='CONFIRMED' AND SignedPdf IS NULL
                """,root).isEmpty()) {
            var service=new AdmissionService();
            service.freezeContract(c,root,service.admissions.findRequest(c,root,false));
        }
    }

    private void freezeContract(Connection c, int id, Map<String,Object> request) throws SQLException {
        var entry = admissions.details(c,id);
        entry.putAll(request);
        entry.put("status","CONFIRMED");
        enrichDisplayFields(entry);
        var contract = admissions.latestContract(c,id);
        enrichContract(contract);
        entry.put("contract",contract);
        var services = admissions.requestServices(c,id);
        for (var s : services) s.put("labelVi",formatServiceVi((String)s.get("label")));
        entry.put("services",services);
        try {
            checked(Jdbc.update(c,"UPDATE dbo.Contracts SET SignedPdf=? WHERE RequestID=? AND Status='CONFIRMED'",
                    AdmissionPdfDocuments.contractPdf(entry),id));
        } catch (java.io.IOException ex) {
            throw new SQLException("Không thể lưu hợp đồng PDF",ex);
        }
    }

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
        // Keep the contractual billing dates even on a late arrival.
        StayLifecycle.billCycles(connection, id, now.toLocalDate());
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

    private static void requireApplicant(Account account, String status, String... valid) {
        if (!isApplicantRole(account.role())) {
            throw new SecurityException();
        }
        if (!Set.of(valid).contains(status)) {
            throw new IllegalStateException(Message.ADMISSION_WRONG_STEP);
        }
    }

    /** Prorated room upgrade difference on the current calendar billing cycle plus 10% VAT. */
    public record UpgradeQuote(
            BigDecimal currentMonthly,
            BigDecimal targetMonthly,
            BigDecimal monthlyDiff,
            int usedDays,
            int cycleDays,
            int remainingDays,
            BigDecimal proratedRoomFee,
            BigDecimal vatFee,
            BigDecimal totalDue
    ) {
        public Map<String, Object> toMap() {
            var map = new LinkedHashMap<String, Object>();
            map.put("currentMonthly", currentMonthly);
            map.put("targetMonthly", targetMonthly);
            map.put("monthlyDiff", monthlyDiff);
            map.put("usedDays", usedDays);
            map.put("cycleDays", cycleDays);
            map.put("remainingDays", remainingDays);
            map.put("proratedRoomFee", proratedRoomFee);
            map.put("vatFee", vatFee);
            map.put("totalDue", totalDue);
            return map;
        }
    }

    private static boolean transferPriceAllowed(BigDecimal current, BigDecimal target) {
        return current != null && target != null && target.compareTo(current) >= 0;
    }

    private static void requireTransferPrice(BigDecimal current, BigDecimal target) {
        if (!transferPriceAllowed(current, target)) {
            throw new IllegalStateException(Message.TRANSFER_PRICE_TOO_LOW);
        }
    }

    public static UpgradeQuote computeUpgradeQuote(
            BigDecimal currentMonthly,
            BigDecimal targetMonthly,
            LocalDate cycleAnchor,
            LocalDate stayEnd,
            LocalDate today
    ) {
        if (stayEnd != null && !today.isBefore(stayEnd)) {
            throw new IllegalStateException(Message.STAY_EXPIRED);
        }
        requireTransferPrice(currentMonthly, targetMonthly);
        LocalDate anchor = cycleAnchor == null ? today : cycleAnchor;
        var month = StayLifecycle.monthAt(anchor, today);
        int usedDays = (int) ChronoUnit.DAYS.between(month.start(), today);
        int chargeableDays = month.daysLeft(today, stayEnd);
        BigDecimal monthlyDiff = targetMonthly.subtract(currentMonthly);
        if (monthlyDiff.signum() == 0) {
            return new UpgradeQuote(currentMonthly, targetMonthly, BigDecimal.ZERO, usedDays, month.days(), chargeableDays,
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        }
        BigDecimal prorated = month.prorate(monthlyDiff, chargeableDays);
        BigDecimal vat = AdmissionPaymentService.vatAmount(prorated);
        return new UpgradeQuote(currentMonthly, targetMonthly, monthlyDiff, usedDays, month.days(), chargeableDays,
                prorated, vat, prorated.add(vat));
    }

    public boolean hasTransferInStatus(int requestId, String expectedStatus) throws SQLException {
        try (var connection = Database.connect()) {
            var tr = admissions.findOpenTransfer(connection, requestId, false);
            return expectedStatus.equals(tr.get("status"));
        }
    }

    private static void validateProposedTransferBed(
            AdmissionRepository admissions,
            Connection connection,
            int newBedId,
            Object targetRoomTypeId,
            Object currentBedId,
            int family,
            Object elderly,
            Object excludeTransferId
    ) throws SQLException {
        if (Integer.valueOf(newBedId).equals(currentBedId)) {
            throw new IllegalStateException(Message.TRANSFER_BED_SAME);
        }
        String elderlyGender = admissions.elderlyGender(connection, elderly);
        admissions.lockRoomForBed(connection,newBedId);
        if (admissions.hasForeignGenderConflict(connection, newBedId, family, elderlyGender)) {
            throw new IllegalStateException(Message.BED_GENDER_CONFLICT);
        }
        if (!admissions.isBedAvailableForTransfer(connection, newBedId, targetRoomTypeId)) {
            throw new IllegalStateException(Message.BED_UNAVAILABLE);
        }
        if (admissions.isBedHeldByOtherOpenTransfer(connection, newBedId, excludeTransferId)) {
            throw new IllegalStateException(Message.TRANSFER_BED_HELD);
        }
    }

    /** Completes a payment-gated transfer inside the caller's transaction once TRF-<id>-... settles. */
    public static void completeAwaitingTransferOnPayment(Connection connection, String invoiceCode, int actorId)
            throws SQLException {
        int transferId = parseTransferIdFromInvoiceCode(invoiceCode);
        if (transferId <= 0) {
            return;
        }
        var admissions = new AdmissionRepository();
        var transfer = admissions.findTransferById(connection, transferId, true);
        if (transfer.isEmpty() || !"AWAITING_PAYMENT".equals(transfer.get("status"))) {
            throw new IllegalStateException(Message.ADMISSION_WRONG_STEP);
        }
        int originalId = ((Number) transfer.get("originalId")).intValue();
        var activeStay = admissions.lockActiveStay(connection, originalId);
        if (activeStay.isEmpty() || !(transfer.get("bedId") instanceof Number bedNum)) {
            throw new IllegalStateException(Message.ADMISSION_WRONG_STEP);
        }
        StayLifecycle.requireActive(connection, originalId, LocalDate.now(CenterTime.ZONE));
        if (StayLifecycle.expiredUpgrade(connection,originalId,transferId,LocalDateTime.now(CenterTime.ZONE))) {
            throw new IllegalStateException(Message.STAY_EXPIRED);
        }
        StayLifecycle.billCycles(connection,originalId,LocalDate.now(CenterTime.ZONE));
        int newBedId = bedNum.intValue();
        if (admissions.occupyBedForTransfer(connection, newBedId, transfer.get("roomTypeId")) != 1) {
            throw new IllegalStateException(Message.BED_UNAVAILABLE);
        }
        int familyId = ((Number) transfer.get("familyId")).intValue();
        finalizeTransferSwap(admissions, connection, originalId, transfer, activeStay, newBedId,
                actorId, (String) transfer.get("reviewNote"), familyId, transfer.get("elderlyUserId"));
    }

    private static int parseTransferIdFromInvoiceCode(String invoiceCode) {
        if (invoiceCode == null || !invoiceCode.startsWith("TRF-")) {
            return -1;
        }
        String rest = invoiceCode.substring(4);
        int dash = rest.indexOf('-');
        String idPart = dash > 0 ? rest.substring(0, dash) : rest;
        try {
            return Integer.parseInt(idPart);
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    private static void finalizeTransferSwap(
            AdmissionRepository admissions,
            Connection connection,
            int originalRequestId,
            Map<String, Object> transfer,
            Map<String, Object> activeStay,
            int newBedId,
            int actorId,
            String note,
            int familyId,
            Object elderlyUserId
    ) throws SQLException {
        Object targetRoomTypeId = transfer.get("roomTypeId");
        Object elderlyId = transfer.get("elderlyId");
        if (elderlyId == null) {
            elderlyId = admissions.findRequest(connection, originalRequestId, false).get("elderlyId");
        }
        checked(admissions.setBedStatus(connection,(int)activeStay.get("bedId"),"OCCUPIED","AVAILABLE"));
        var now = LocalDateTime.now(CenterTime.ZONE).withNano(0);
        String newBedLabel = admissions.bedLocationLabel(connection, newBedId);
        checked(admissions.closeStayForTransfer(connection, activeStay.get("id"), now,
                "Chuyển phòng sang " + newBedLabel));
        int residency = admissions.insertActiveStayAfterTransfer(connection, elderlyId, originalRequestId, newBedId,
                transfer.get("approver") instanceof Integer reviewer ? reviewer : actorId,
                now, activeStay.get("plannedEnd"), activeStay.get("checkedInAt"));
        preserveLegacyContract(connection,originalRequestId);
        admissions.updateRequestRoomAndBed(connection, originalRequestId, targetRoomTypeId, newBedId);
        String oldBedLabel = admissions.bedLocationLabel(connection, ((Number)activeStay.get("bedId")).intValue());
        checked(Jdbc.update(connection, """
                INSERT INTO dbo.StayAnnex(ChangeID,ContractID,Kind,EffectiveAt,ApprovedBy,OldLocation,NewLocation,OldFee,NewFee,InvoiceID)
                SELECT tr.RequestID,c.ContractID,'TRANSFER',?,tr.TransferApprover,?,?,c.RoomFee,tr.ApprovedRoomFee,i.InvoiceID
                FROM dbo.Contracts c JOIN dbo.AdmissionRequests tr ON tr.OriginalRequestID=c.RequestID
                JOIN dbo.TransferOffers o ON o.TransferID=tr.RequestID AND o.ContractID=c.ContractID
                    AND o.AcceptedBy=tr.FamilyUserID AND o.AcceptedAt IS NOT NULL AND o.TargetBedID=tr.RequestedBedID
                LEFT JOIN dbo.Invoices i ON i.TransferRequestID=tr.RequestID
                WHERE c.Status='CONFIRMED' AND tr.RequestID=? AND tr.ApprovedRoomFee IS NOT NULL
                    AND ((o.RoomDifference+o.Vat=0 AND tr.Status='AWAITING_FAMILY' AND i.InvoiceID IS NULL)
                      OR (tr.Status='AWAITING_PAYMENT' AND i.Status='PAID' AND i.TotalAmount=o.RoomDifference+o.Vat))
                """,now,oldBedLabel,newBedLabel,transfer.get("id")));
        checked(Jdbc.update(connection, """
                UPDATE c SET RoomFee=x.NewFee, ResidencyID=? FROM dbo.Contracts c
                JOIN dbo.StayAnnex x ON x.ContractID=c.ContractID WHERE x.ChangeID=? AND c.Status='CONFIRMED'
                """,residency,transfer.get("id")));
        StayLifecycle.audit(connection,originalRequestId,actorId==0 ? null : actorId,"TRANSFERRED",oldBedLabel + " → " + newBedLabel);
        String expectedStatus = String.valueOf(transfer.get("status"));
        checked(admissions.updateTransferStatus(connection, transfer.get("id"),
                expectedStatus, "APPROVED", transfer.get("approver") instanceof Integer reviewer ? reviewer : actorId, newBedId, note));
        String transferMsg = "Đã chuyển sang " + newBedLabel
                + (note == null || note.isBlank() ? "" : " (" + note + ")");
        notifyTransferParties(admissions, connection, familyId, elderlyUserId,
                originalRequestId, Message.NOTICE_TRANSFER_APPROVED, transferMsg);
        admissions.notifyStaffRole(connection, "Staff", "Receptionist",
                Message.NOTICE_TRANSFER_APPROVED,
                Message.NOTICE_ADMISSION_PREFIX + originalRequestId + ": " + transferMsg);
    }

    private static void abortOpenTransfer(
            AdmissionRepository admissions,
            AdmissionPaymentService payments,
            Connection connection,
            Map<String, Object> openTransfer,
            String targetStatus,
            int actorId,
            String note
    ) throws SQLException {
        int transferId = ((Number) openTransfer.get("id")).intValue();
        String currentStatus = String.valueOf(openTransfer.get("status"));
        if ("AWAITING_PAYMENT".equals(currentStatus)) {
            var inv = payments.transferInvoice(connection, transferId, true);
            if (inv.get("verified") instanceof BigDecimal paid && paid.signum() > 0) {
                throw new IllegalStateException(Message.TRANSFER_CANCEL_PAID);
            }
            payments.cancelTransferInvoices(connection, transferId);
        }
        if (Set.of("AWAITING_FAMILY","AWAITING_PAYMENT").contains(currentStatus)) {
            checked(admissions.setBedStatus(connection,(int)openTransfer.get("bedId"),"RESERVED","AVAILABLE"));
        }
        checked(admissions.updateTransferStatus(connection, transferId,
                currentStatus, targetStatus, actorId, null, note));
    }

    private static void notifyTransferParties(
            AdmissionRepository admissions,
            Connection connection,
            int familyId,
            Object elderlyUserId,
            int requestId,
            String title,
            String detail
    ) throws SQLException {
        String body = Message.NOTICE_ADMISSION_PREFIX + requestId
                + (detail == null || detail.isBlank() ? "." : ": " + detail);
        admissions.insertNotification(connection, familyId, title, body);
        if (elderlyUserId instanceof Number elderlyUid && elderlyUid.intValue() != familyId) {
            admissions.insertNotification(connection, elderlyUid.intValue(), title, body);
        }
    }

    private static String formatVndAmount(BigDecimal value) {
        if (value == null) {
            return "0";
        }
        NumberFormat fmt = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN"));
        fmt.setMaximumFractionDigits(0);
        return fmt.format(value);
    }

    /** Exactly one row must have changed; otherwise someone else changed the request first. */
    private static void checked(int changed) {
        if (changed != 1) {
            throw new IllegalStateException(Message.ADMISSION_CHANGED);
        }
    }
}

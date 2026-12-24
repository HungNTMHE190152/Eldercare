package com.eldercare.service;

import com.eldercare.constants.CenterTime;
import com.eldercare.constants.Constants;
import com.eldercare.model.Account;
import com.eldercare.model.Role;
import com.eldercare.repository.ReportRepository;
import com.eldercare.utils.Database;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Business logic for Section 4.14 (Report Management for Manager):
 * <ul>
 *   <li>Screen 1 — Financial, Cost &amp; Debt Report ({@code /reports/finance})</li>
 *   <li>Screen 2 — Users, Residents &amp; Staff Performance Report ({@code /reports/users})</li>
 *   <li>Screen 3 — Rooms/Beds, Facility &amp; Clinical/Incident Report ({@code /reports/operations})</li>
 * </ul>
 */
public final class ReportService {
    private static final DateTimeFormatter YM_FMT = DateTimeFormatter.ofPattern("yyyy-MM");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private static final Map<String, String> INVOICE_STATUS_LABELS = Map.of(
            "PAID", "Đã thanh toán",
            "UNPAID", "Chưa thanh toán",
            "OVERDUE", "Quá hạn",
            "PARTIAL", "Thanh toán một phần",
            "CANCELLED", "Đã hủy");

    private static final Map<String, String> ROOM_TYPE_LABELS = Map.of(
            "SINGLE", "Phòng đơn",
            "DOUBLE", "Phòng đôi",
            "VIP", "Phòng VIP");

    private static final Map<String, String> QUALITY_LABELS = Map.of(
            "STANDARD", "Tiêu chuẩn",
            "PREMIUM", "Cao cấp");

    private static final Map<String, String> EQUIPMENT_STATUS_LABELS = Map.of(
            "AVAILABLE", "Sẵn sàng",
            "IN_USE", "Đang sử dụng",
            "ACTIVE", "Hoạt động tốt",
            "MAINTENANCE", "Đang bảo trì",
            "BROKEN", "Hỏng · cần sửa",
            "RETIRED", "Ngưng sử dụng");

    private static final Map<String, String> SEVERITY_LABELS = Map.of(
            "CRITICAL", "Khẩn cấp",
            "HIGH", "Cao",
            "MEDIUM", "Trung bình",
            "LOW", "Thấp");

    private static final Map<String, String> INCIDENT_STATUS_LABELS = Map.of(
            "OPEN", "Mới ghi nhận",
            "IN_PROGRESS", "Đang xử lý",
            "RESOLVED", "Đã xử lý",
            "CLOSED", "Đã đóng");

    private static final Map<String, String> ELDERLY_STATUS_LABELS = Map.of(
            "ACTIVE", "Đang lưu trú",
            "PENDING", "Chờ tiếp nhận",
            "DISCHARGED", "Đã xuất viện",
            "INACTIVE", "Ngưng hoạt động");

    private final ReportRepository repo = new ReportRepository();

    // -------------------------------------------------------------------------
    // Screen 1: Financial, Cost & Debt Report (/reports/finance)
    // -------------------------------------------------------------------------

    public Map<String, Object> financeReport(Account manager, String fromMonthRaw, String toMonthRaw,
                                             String statusFilterRaw, String search) throws SQLException {
        requireManager(manager);
        YearMonth currentYm = YearMonth.now(CenterTime.ZONE);
        YearMonth fromYm = parseYearMonth(fromMonthRaw, currentYm.minusMonths(5));
        YearMonth toYm = parseYearMonth(toMonthRaw, currentYm);
        if (toYm.isBefore(fromYm)) {
            YearMonth tmp = fromYm;
            fromYm = toYm;
            toYm = tmp;
        }
        String statusFilter = normalizeChoice(statusFilterRaw, List.of("ALL", "PAID", "UNPAID", "OVERDUE"), "ALL");
        String query = search == null ? "" : search.trim();

        LocalDate fromDate = fromYm.atDay(1);
        LocalDate toDateExcl = toYm.plusMonths(1).atDay(1);

        try (var connection = Database.connect()) {
            var invSummary = repo.financeSummary(connection, fromDate, toDateExcl);
            var paySummary = repo.paymentSummary(connection, fromDate, toDateExcl);
            var monthly = repo.monthlyFinanceTrend(connection, fromDate, toDateExcl);
            var services = repo.serviceRevenueBreakdown(connection);
            var invoices = repo.invoiceRows(connection, fromDate, toDateExcl, statusFilter, query);

            BigDecimal totalBilled = money(invSummary.get("totalBilled"));
            BigDecimal collected = money(paySummary.get("collectedAmount"));
            BigDecimal unpaid = money(invSummary.get("unpaidAmount"));
            BigDecimal overdue = money(invSummary.get("overdueAmount"));
            BigDecimal roomFeeTotal = money(invSummary.get("roomFeeTotal"));
            BigDecimal careFeeTotal = money(invSummary.get("careFeeTotal"));
            BigDecimal additionalFeeTotal = money(invSummary.get("additionalFeeTotal"));
            BigDecimal discountTotal = money(invSummary.get("discountTotal"));
            long invoiceCount = count(invSummary.get("invoiceCount"));
            long paidCount = count(invSummary.get("paidCount"));
            long unpaidCount = count(invSummary.get("unpaidCount"));
            long overdueCount = count(invSummary.get("overdueCount"));
            int collectionRate = totalBilled.compareTo(BigDecimal.ZERO) > 0
                    ? collected.multiply(BigDecimal.valueOf(100))
                        .divide(totalBilled, 0, RoundingMode.HALF_UP)
                        .min(BigDecimal.valueOf(100))
                        .intValue()
                    : 0;

            for (var inv : invoices) {
                boolean isOverdue = count(inv.get("isOverdue")) > 0;
                String st = String.valueOf(inv.get("status"));
                String effectiveStatus = isOverdue ? "OVERDUE" : st;
                inv.put("effectiveStatus", effectiveStatus);
                inv.put("statusLabel", INVOICE_STATUS_LABELS.getOrDefault(effectiveStatus, effectiveStatus));
                inv.put("canRemind", !"PAID".equals(st) && !"CANCELLED".equals(st));
                inv.put("remainingAmount", money(inv.get("totalAmount")).subtract(money(inv.get("paidAmount"))).max(BigDecimal.ZERO));
            }

            // Build chart JSON safely
            var monthLabels = new ArrayList<String>();
            var billedSeries = new ArrayList<BigDecimal>();
            var collectedSeries = new ArrayList<BigDecimal>();
            var unpaidSeries = new ArrayList<BigDecimal>();
            for (var row : monthly) {
                monthLabels.add(String.valueOf(row.get("periodKey")));
                billedSeries.add(money(row.get("billed")));
                collectedSeries.add(money(row.get("collected")));
                unpaidSeries.add(money(row.get("unpaid")));
            }
            String trendChartJson = "{\"labels\":" + jsonStrings(monthLabels)
                    + ",\"billed\":" + jsonNumbers(billedSeries)
                    + ",\"collected\":" + jsonNumbers(collectedSeries)
                    + ",\"unpaid\":" + jsonNumbers(unpaidSeries) + "}";

            String costChartJson = "{\"labels\":[\"Tiền phòng\",\"Phí chăm sóc\",\"Phụ phí\",\"Chiết khấu\"]"
                    + ",\"values\":" + jsonNumbers(List.of(roomFeeTotal, careFeeTotal, additionalFeeTotal, discountTotal)) + "}";

            var data = new LinkedHashMap<String, Object>();
            data.put("fromMonth", YM_FMT.format(fromYm));
            data.put("toMonth", YM_FMT.format(toYm));
            data.put("selectedStatus", statusFilter);
            data.put("searchQuery", query);
            data.put("invoiceCount", invoiceCount);
            data.put("paidCount", paidCount);
            data.put("unpaidCount", unpaidCount);
            data.put("overdueCount", overdueCount);
            data.put("totalBilled", totalBilled);
            data.put("collectedAmount", collected);
            data.put("unpaidAmount", unpaid);
            data.put("overdueAmount", overdue);
            data.put("cashAmount", money(paySummary.get("cashAmount")));
            data.put("transferAmount", money(paySummary.get("transferAmount")));
            data.put("roomFeeTotal", roomFeeTotal);
            data.put("careFeeTotal", careFeeTotal);
            data.put("additionalFeeTotal", additionalFeeTotal);
            data.put("discountTotal", discountTotal);
            data.put("collectionRate", collectionRate);
            data.put("monthlyTrend", monthly);
            data.put("services", services);
            data.put("invoices", invoices);
            data.put("trendChartJson", trendChartJson);
            data.put("costChartJson", costChartJson);
            return data;
        }
    }

    public String sendPaymentReminder(Account manager, int invoiceId) throws SQLException {
        requireManager(manager);
        try (var connection = Database.connect()) {
            var inv = repo.findInvoiceForReminder(connection, invoiceId);
            if (inv.isEmpty()) {
                throw new NoSuchElementException("Không tìm thấy hóa đơn.");
            }
            String status = String.valueOf(inv.get("status"));
            if ("PAID".equals(status) || "CANCELLED".equals(status)) {
                throw new IllegalStateException("Chỉ gửi nhắc thanh toán cho hóa đơn chưa đóng hoặc quá hạn.");
            }
            int familyUserId = (Integer) inv.get("familyUserId");
            String code = String.valueOf(inv.get("invoiceCode"));
            String elderly = String.valueOf(inv.get("elderlyName"));
            String amountText = formatVnd(money(inv.get("totalAmount")));
            String dueText = formatDate(inv.get("dueDate"));

            String title = "Nhắc thanh toán hóa đơn " + code;
            String content = "Quản lý " + manager.fullName() + " gửi nhắc thanh toán hóa đơn " + code
                    + " của cư dân " + elderly + " (số tiền " + amountText + " VNĐ, hạn thanh toán " + dueText
                    + "). Vui lòng hoàn tất thanh toán đúng hạn.";
            repo.insertNotification(connection, familyUserId, title, content, "PAYMENT_REMINDER",
                    LocalDateTime.now(CenterTime.ZONE));
            return code;
        }
    }

    public String exportFinanceCsv(Account manager, String fromMonthRaw, String toMonthRaw,
                                   String statusFilterRaw, String search) throws SQLException {
        var data = financeReport(manager, fromMonthRaw, toMonthRaw, statusFilterRaw, search);
        @SuppressWarnings("unchecked")
        var invoices = (List<Map<String, Object>>) data.get("invoices");

        var csv = new StringBuilder("\uFEFF");
        csv.append("Ma hoa don,Ma hop dong,Cu dan,Nguoi than,Ky thanh toan,Tien phong (VND),Phi cham soc (VND),Phu phi (VND),Chiet khau (VND),Tong cong (VND),Da thanh toan (VND),Con no (VND),Han dong,Trang thai\r\n");
        for (var inv : invoices) {
            csv.append(csvCell(inv.get("invoiceCode"))).append(',')
               .append(csvCell(inv.get("contractCode"))).append(',')
               .append(csvCell(inv.get("elderlyName"))).append(',')
               .append(csvCell(inv.get("familyName"))).append(',')
               .append(csvCell(formatYearMonth(inv.get("billingMonth")))).append(',')
               .append(csvCell(money(inv.get("roomFee")).toPlainString())).append(',')
               .append(csvCell(money(inv.get("careFee")).toPlainString())).append(',')
               .append(csvCell(money(inv.get("additionalFee")).toPlainString())).append(',')
               .append(csvCell(money(inv.get("discount")).toPlainString())).append(',')
               .append(csvCell(money(inv.get("totalAmount")).toPlainString())).append(',')
               .append(csvCell(money(inv.get("paidAmount")).toPlainString())).append(',')
               .append(csvCell(money(inv.get("remainingAmount")).toPlainString())).append(',')
               .append(csvCell(formatDate(inv.get("dueDate")))).append(',')
               .append(csvCell(inv.get("statusLabel"))).append("\r\n");
        }
        return csv.toString();
    }

    // -------------------------------------------------------------------------
    // Screen 2: Users, Residents & Staff Performance Report (/reports/users)
    // -------------------------------------------------------------------------

    public Map<String, Object> usersReport(Account manager, String fromDateRaw, String toDateRaw,
                                           String roleFilterRaw, String statusFilterRaw, String search)
            throws SQLException {
        requireManager(manager);
        LocalDate today = LocalDate.now(CenterTime.ZONE);
        LocalDate fromDate = parseDate(fromDateRaw, today.minusMonths(6).withDayOfMonth(1));
        LocalDate toDate = parseDate(toDateRaw, today);
        if (toDate.isBefore(fromDate)) {
            LocalDate tmp = fromDate;
            fromDate = toDate;
            toDate = tmp;
        }
        LocalDate toDateExcl = toDate.plusDays(1);
        LocalDateTime fromAt = fromDate.atStartOfDay();
        LocalDateTime toAtExcl = toDateExcl.atStartOfDay();

        String roleFilter = normalizeChoice(roleFilterRaw,
                List.of("ALL", "Administrator", "Manager", "Staff", "Doctor", "Family", "Elderly"), "ALL");
        String statusFilter = normalizeChoice(statusFilterRaw, List.of("ALL", "ACTIVE", "INACTIVE"), "ALL");
        String query = search == null ? "" : search.trim();

        try (var connection = Database.connect()) {
            var uSum = repo.userSummary(connection, fromAt, toAtExcl);
            var rSum = repo.residencySummary(connection);
            var relSum = repo.relationshipSummary(connection);
            var careSum = repo.careAndDiarySummary(connection, fromAt, toAtExcl, fromDate, toDateExcl);
            var byRole = repo.usersByRole(connection);
            var byPosition = repo.staffByPosition(connection);
            var growth = repo.monthlyUserGrowth(connection, fromAt, toAtExcl);
            var staffPerf = repo.staffPerformance(connection, fromDate, toDateExcl, fromAt, toAtExcl);
            var residents = repo.residentSummaryRows(connection);
            var directory = repo.filteredUsers(connection, roleFilter, statusFilter, query);

            long totalRel = count(relSum.get("totalRelationships"));
            long verifiedRel = count(relSum.get("verifiedCount"));
            int verifiedRate = percent(verifiedRel, totalRel);

            long totalTasks = count(careSum.get("totalTasks"));
            long completedTasks = count(careSum.get("completedTasks"));
            int taskCompletionRate = percent(completedTasks, totalTasks);

            var roleLabels = new ArrayList<String>();
            var roleCounts = new ArrayList<BigDecimal>();
            for (var row : byRole) {
                String code = String.valueOf(row.get("roleName"));
                String label = Constants.ROLE_LABELS.getOrDefault(code, code);
                row.put("roleLabel", label);
                roleLabels.add(label);
                roleCounts.add(BigDecimal.valueOf(count(row.get("totalCount"))));
            }

            var posLabels = new ArrayList<String>();
            var posCounts = new ArrayList<BigDecimal>();
            for (var row : byPosition) {
                String pos = String.valueOf(row.get("position"));
                String label = Constants.POSITION_LABELS.getOrDefault(pos, "Chưa phân vị trí");
                row.put("positionLabel", label);
                posLabels.add(label);
                posCounts.add(BigDecimal.valueOf(count(row.get("totalCount"))));
            }

            var growthLabels = new ArrayList<String>();
            var growthCounts = new ArrayList<BigDecimal>();
            for (var row : growth) {
                growthLabels.add(String.valueOf(row.get("periodKey")));
                growthCounts.add(BigDecimal.valueOf(count(row.get("userCount"))));
            }

            for (var row : staffPerf) {
                String pos = String.valueOf(row.get("position"));
                row.put("positionLabel", Constants.POSITION_LABELS.getOrDefault(pos, "Khác"));
                long tt = count(row.get("totalTasks"));
                long ct = count(row.get("completedTasks"));
                row.put("completionRate", percent(ct, tt));
            }

            for (var row : residents) {
                String st = String.valueOf(row.get("status"));
                row.put("statusLabel", ELDERLY_STATUS_LABELS.getOrDefault(st, st));
            }

            for (var row : directory) {
                String rn = String.valueOf(row.get("roleName"));
                row.put("roleLabel", Constants.ROLE_LABELS.getOrDefault(rn, rn));
                Object pos = row.get("position");
                row.put("positionLabel", pos == null ? "—" : Constants.POSITION_LABELS.getOrDefault(pos.toString(), pos.toString()));
            }

            String roleChartJson = "{\"labels\":" + jsonStrings(roleLabels) + ",\"values\":" + jsonNumbers(roleCounts) + "}";
            String growthChartJson = "{\"labels\":" + jsonStrings(growthLabels) + ",\"values\":" + jsonNumbers(growthCounts) + "}";

            var data = new LinkedHashMap<String, Object>();
            data.put("fromDate", fromDate.toString());
            data.put("toDate", toDate.toString());
            data.put("selectedRole", roleFilter);
            data.put("selectedStatus", statusFilter);
            data.put("searchQuery", query);
            data.put("totalUsers", count(uSum.get("totalUsers")));
            data.put("activeUsers", count(uSum.get("activeUsers")));
            data.put("inactiveUsers", count(uSum.get("inactiveUsers")));
            data.put("newUsersInRange", count(uSum.get("newUsersInRange")));
            data.put("totalElderly", count(rSum.get("totalElderly")));
            data.put("activeElderly", count(rSum.get("activeElderly")));
            data.put("pendingElderly", count(rSum.get("pendingElderly")));
            data.put("activeResidencies", count(rSum.get("activeResidencies")));
            data.put("totalRelationships", totalRel);
            data.put("verifiedRelationships", verifiedRel);
            data.put("pendingRelationships", count(relSum.get("pendingCount")));
            data.put("verifiedRate", verifiedRate);
            data.put("activePlans", count(careSum.get("activePlans")));
            data.put("totalPlans", count(careSum.get("totalPlans")));
            data.put("totalTasks", totalTasks);
            data.put("completedTasks", completedTasks);
            data.put("notCompletedTasks", count(careSum.get("notCompletedTasks")));
            data.put("taskCompletionRate", taskCompletionRate);
            data.put("totalDiaries", count(careSum.get("totalDiaries")));
            data.put("publishedDiaries", count(careSum.get("publishedDiaries")));
            data.put("pendingDiaries", count(careSum.get("pendingDiaries")));
            data.put("usersByRole", byRole);
            data.put("staffByPosition", byPosition);
            data.put("staffPerformance", staffPerf);
            data.put("residents", residents);
            data.put("directory", directory);
            data.put("roleChartJson", roleChartJson);
            data.put("growthChartJson", growthChartJson);
            return data;
        }
    }

    public String exportUsersCsv(Account manager, String fromDateRaw, String toDateRaw,
                                 String roleFilterRaw, String statusFilterRaw, String search) throws SQLException {
        var data = usersReport(manager, fromDateRaw, toDateRaw, roleFilterRaw, statusFilterRaw, search);
        @SuppressWarnings("unchecked")
        var directory = (List<Map<String, Object>>) data.get("directory");
        @SuppressWarnings("unchecked")
        var staffPerf = (List<Map<String, Object>>) data.get("staffPerformance");

        var csv = new StringBuilder("\uFEFF");
        csv.append("=== DANH SACH TAI KHOAN HE THONG ===\r\n");
        csv.append("ID,Ho va ten,Email,Dien thoai,Vai tro,Vi tri,Trang thai,Ngay tao\r\n");
        for (var u : directory) {
            csv.append(csvCell(u.get("id"))).append(',')
               .append(csvCell(u.get("fullName"))).append(',')
               .append(csvCell(u.get("email"))).append(',')
               .append(csvCell(u.get("phone"))).append(',')
               .append(csvCell(u.get("roleLabel"))).append(',')
               .append(csvCell(u.get("positionLabel"))).append(',')
               .append(csvCell(u.get("status"))).append(',')
               .append(csvCell(formatDateTime(u.get("createdAt")))).append("\r\n");
        }
        csv.append("\r\n=== HIEU SUAT NHAN SU CHAM SOC ===\r\n");
        csv.append("Ho va ten,Vi tri,So ca truc,Tong cong viec,Hoan thanh,Chua hoan thanh,Ty le (%),Ho tro goi video\r\n");
        for (var s : staffPerf) {
            csv.append(csvCell(s.get("fullName"))).append(',')
               .append(csvCell(s.get("positionLabel"))).append(',')
               .append(csvCell(s.get("shiftCount"))).append(',')
               .append(csvCell(s.get("totalTasks"))).append(',')
               .append(csvCell(s.get("completedTasks"))).append(',')
               .append(csvCell(s.get("notCompletedTasks"))).append(',')
               .append(csvCell(s.get("completionRate"))).append(',')
               .append(csvCell(s.get("videoCallCount"))).append("\r\n");
        }
        return csv.toString();
    }

    // -------------------------------------------------------------------------
    // Screen 3: Room/Bed, Facility & Clinical/Incident Report (/reports/operations)
    // -------------------------------------------------------------------------

    public Map<String, Object> operationsReport(Account manager, String floorIdRaw, String roomTypeIdRaw,
                                                String fromDateRaw, String toDateRaw) throws SQLException {
        requireManager(manager);
        LocalDate today = LocalDate.now(CenterTime.ZONE);
        LocalDate fromDate = parseDate(fromDateRaw, today.minusMonths(3).withDayOfMonth(1));
        LocalDate toDate = parseDate(toDateRaw, today);
        if (toDate.isBefore(fromDate)) {
            LocalDate tmp = fromDate;
            fromDate = toDate;
            toDate = tmp;
        }
        LocalDateTime fromAt = fromDate.atStartOfDay();
        LocalDateTime toAtExcl = toDate.plusDays(1).atStartOfDay();

        Integer floorId = parseOptionalId(floorIdRaw);
        Integer roomTypeId = parseOptionalId(roomTypeIdRaw);

        try (var connection = Database.connect()) {
            var floors = repo.floors(connection);
            var roomTypes = repo.roomTypes(connection);
            var bedSum = repo.bedAndRoomSummary(connection, floorId, roomTypeId);
            var byRoomType = repo.occupancyByRoomType(connection, floorId);
            var roomDetails = repo.roomOccupancyDetails(connection, floorId, roomTypeId);
            var eqStatus = repo.equipmentByStatus(connection, floorId);
            var eqList = repo.equipmentList(connection, floorId);
            var clinical = repo.clinicalSummary(connection, fromAt, toAtExcl);
            var incSum = repo.incidentSummary(connection, fromAt, toAtExcl);
            var incSeverity = repo.incidentsBySeverity(connection, fromAt, toAtExcl);
            var incidents = repo.recentIncidents(connection, fromAt, toAtExcl);

            long totalBeds = count(bedSum.get("totalBeds"));
            long occupiedBeds = count(bedSum.get("occupiedBeds"));
            long availableBeds = count(bedSum.get("availableBeds"));
            long reservedBeds = count(bedSum.get("reservedBeds"));
            long maintenanceBeds = count(bedSum.get("maintenanceBeds"));
            int occupancyRate = percent(occupiedBeds, totalBeds);

            long totalMedDoses = count(clinical.get("totalMedDoses"));
            long givenMedDoses = count(clinical.get("givenMedDoses"));
            int medComplianceRate = percent(givenMedDoses, totalMedDoses);

            long totalEquipment = 0;
            long issueEquipment = 0;
            var eqLabels = new ArrayList<String>();
            var eqCounts = new ArrayList<BigDecimal>();
            for (var row : eqStatus) {
                String st = String.valueOf(row.get("status"));
                long c = count(row.get("totalCount"));
                totalEquipment += c;
                if (!List.of("AVAILABLE", "IN_USE", "ACTIVE").contains(st)) {
                    issueEquipment += c;
                }
                String label = EQUIPMENT_STATUS_LABELS.getOrDefault(st, st);
                row.put("statusLabel", label);
                eqLabels.add(label);
                eqCounts.add(BigDecimal.valueOf(c));
            }
            for (var eq : eqList) {
                String st = String.valueOf(eq.get("status"));
                eq.put("statusLabel", EQUIPMENT_STATUS_LABELS.getOrDefault(st, st));
                eq.put("isIssue", !List.of("AVAILABLE", "IN_USE", "ACTIVE").contains(st));
            }

            var rtLabels = new ArrayList<String>();
            var rtOccupied = new ArrayList<BigDecimal>();
            var rtReserved = new ArrayList<BigDecimal>();
            var rtAvailable = new ArrayList<BigDecimal>();
            for (var row : byRoomType) {
                String label = roomTypeLabel(row.get("roomType"), row.get("quality"));
                row.put("typeLabel", label);
                long tb = count(row.get("totalBeds"));
                long ob = count(row.get("occupiedBeds"));
                row.put("occupancyRate", percent(ob, tb));
                rtLabels.add(label);
                rtOccupied.add(BigDecimal.valueOf(ob));
                rtReserved.add(BigDecimal.valueOf(count(row.get("reservedBeds"))));
                rtAvailable.add(BigDecimal.valueOf(count(row.get("availableBeds"))));
            }

            for (var rt : roomTypes) {
                rt.put("typeLabel", roomTypeLabel(rt.get("roomType"), rt.get("quality")));
            }
            for (var rm : roomDetails) {
                rm.put("typeLabel", roomTypeLabel(rm.get("roomType"), rm.get("quality")));
                long tb = count(rm.get("totalBeds"));
                long ob = count(rm.get("occupiedBeds"));
                rm.put("occupancyRate", percent(ob, tb));
            }

            var sevLabels = new ArrayList<String>();
            var sevCounts = new ArrayList<BigDecimal>();
            for (var row : incSeverity) {
                String sev = String.valueOf(row.get("severity"));
                String label = SEVERITY_LABELS.getOrDefault(sev, sev);
                row.put("severityLabel", label);
                sevLabels.add(label);
                sevCounts.add(BigDecimal.valueOf(count(row.get("totalCount"))));
            }
            for (var inc : incidents) {
                String sev = String.valueOf(inc.get("severity"));
                String st = String.valueOf(inc.get("status"));
                String cat = String.valueOf(inc.get("category"));
                inc.put("severityLabel", SEVERITY_LABELS.getOrDefault(sev, sev));
                inc.put("statusLabel", INCIDENT_STATUS_LABELS.getOrDefault(st, st));
                inc.put("categoryLabel", "HEALTH".equals(cat) ? "Sức khỏe" : "Cơ sở vật chất");
                inc.put("isOpen", "OPEN".equals(st) || "IN_PROGRESS".equals(st));
            }

            String bedChartJson = "{\"labels\":" + jsonStrings(rtLabels)
                    + ",\"occupied\":" + jsonNumbers(rtOccupied)
                    + ",\"reserved\":" + jsonNumbers(rtReserved)
                    + ",\"available\":" + jsonNumbers(rtAvailable) + "}";

            String eqChartJson = "{\"labels\":" + jsonStrings(eqLabels)
                    + ",\"values\":" + jsonNumbers(eqCounts) + "}";

            String incidentChartJson = "{\"labels\":" + jsonStrings(sevLabels)
                    + ",\"values\":" + jsonNumbers(sevCounts) + "}";

            var data = new LinkedHashMap<String, Object>();
            data.put("fromDate", fromDate.toString());
            data.put("toDate", toDate.toString());
            data.put("selectedFloorId", floorId);
            data.put("selectedRoomTypeId", roomTypeId);
            data.put("floors", floors);
            data.put("roomTypes", roomTypes);
            data.put("totalRooms", count(bedSum.get("totalRooms")));
            data.put("totalBeds", totalBeds);
            data.put("occupiedBeds", occupiedBeds);
            data.put("availableBeds", availableBeds);
            data.put("reservedBeds", reservedBeds);
            data.put("maintenanceBeds", maintenanceBeds);
            data.put("occupancyRate", occupancyRate);
            data.put("totalEquipment", totalEquipment);
            data.put("issueEquipment", issueEquipment);
            data.put("healthRecordCount", count(clinical.get("healthRecordCount")));
            data.put("abnormalVitalCount", repo.vitals(connection, fromAt, toAtExcl).stream()
                    .filter(reading -> !HealthThresholds.flags(reading).isEmpty()).count());
            data.put("totalExams", count(clinical.get("totalExams")));
            data.put("completedExams", count(clinical.get("completedExams")));
            data.put("scheduledExams", count(clinical.get("scheduledExams")));
            data.put("activePrescriptions", count(clinical.get("activePrescriptions")));
            data.put("totalMedDoses", totalMedDoses);
            data.put("givenMedDoses", givenMedDoses);
            data.put("missedMedDoses", count(clinical.get("missedMedDoses")));
            data.put("medComplianceRate", medComplianceRate);
            data.put("totalIncidents", count(incSum.get("totalIncidents")));
            data.put("healthIncidents", count(incSum.get("healthIncidents")));
            data.put("maintenanceIncidents", count(incSum.get("maintenanceIncidents")));
            data.put("openIncidents", count(incSum.get("openIncidents")));
            data.put("resolvedIncidents", count(incSum.get("resolvedIncidents")));
            data.put("byRoomType", byRoomType);
            data.put("roomDetails", roomDetails);
            data.put("equipmentByStatus", eqStatus);
            data.put("equipmentList", eqList);
            data.put("incidentsBySeverity", incSeverity);
            data.put("recentIncidents", incidents);
            data.put("bedChartJson", bedChartJson);
            data.put("eqChartJson", eqChartJson);
            data.put("incidentChartJson", incidentChartJson);
            return data;
        }
    }

    public String exportOperationsCsv(Account manager, String floorIdRaw, String roomTypeIdRaw,
                                      String fromDateRaw, String toDateRaw) throws SQLException {
        var data = operationsReport(manager, floorIdRaw, roomTypeIdRaw, fromDateRaw, toDateRaw);
        @SuppressWarnings("unchecked")
        var rooms = (List<Map<String, Object>>) data.get("roomDetails");
        @SuppressWarnings("unchecked")
        var incidents = (List<Map<String, Object>>) data.get("recentIncidents");

        var csv = new StringBuilder("\uFEFF");
        csv.append("=== CONG SUAT PHONG VA GIUONG ===\r\n");
        csv.append("Toa nha,Tang,So phong,Loai phong,Gia thang (VND),Tong giuong,Dang o,Da giu,Trong,Lap day (%),Thiet bi,Thiet bi can sua\r\n");
        for (var rm : rooms) {
            csv.append(csvCell(rm.get("building"))).append(',')
               .append(csvCell(rm.get("floorNumber"))).append(',')
               .append(csvCell(rm.get("roomNumber"))).append(',')
               .append(csvCell(rm.get("typeLabel"))).append(',')
               .append(csvCell(money(rm.get("monthlyPrice")).toPlainString())).append(',')
               .append(csvCell(rm.get("totalBeds"))).append(',')
               .append(csvCell(rm.get("occupiedBeds"))).append(',')
               .append(csvCell(rm.get("reservedBeds"))).append(',')
               .append(csvCell(rm.get("availableBeds"))).append(',')
               .append(csvCell(rm.get("occupancyRate"))).append(',')
               .append(csvCell(rm.get("equipmentCount"))).append(',')
               .append(csvCell(rm.get("equipmentIssueCount"))).append("\r\n");
        }
        csv.append("\r\n=== BAO CAO SU CO ===\r\n");
        csv.append("ID,Nhom,Loai su co,Muc do,Thoi gian,Cu dan / Phong,Nguoi bao cao,Nguoi xu ly,Trang thai,Mo ta\r\n");
        for (var inc : incidents) {
            String target = inc.get("elderlyName") != null
                    ? String.valueOf(inc.get("elderlyName"))
                    : (inc.get("equipmentName") != null ? String.valueOf(inc.get("equipmentName"))
                    : (inc.get("roomNumber") != null ? "Phong " + inc.get("roomNumber") : "—"));
            csv.append(csvCell(inc.get("id"))).append(',')
               .append(csvCell(inc.get("categoryLabel"))).append(',')
               .append(csvCell(inc.get("incidentType"))).append(',')
               .append(csvCell(inc.get("severityLabel"))).append(',')
               .append(csvCell(formatDateTime(inc.get("incidentTime")))).append(',')
               .append(csvCell(target)).append(',')
               .append(csvCell(inc.get("reporterName"))).append(',')
               .append(csvCell(inc.get("handlerName"))).append(',')
               .append(csvCell(inc.get("statusLabel"))).append(',')
               .append(csvCell(inc.get("description"))).append("\r\n");
        }
        return csv.toString();
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static void requireManager(Account account) {
        if (account == null || account.role() != Role.MANAGER) {
            throw new SecurityException();
        }
    }

    private static String roomTypeLabel(Object roomType, Object quality) {
        String rt = ROOM_TYPE_LABELS.getOrDefault(String.valueOf(roomType), String.valueOf(roomType));
        String q = QUALITY_LABELS.getOrDefault(String.valueOf(quality), String.valueOf(quality));
        return rt + " · " + q;
    }

    private static YearMonth parseYearMonth(String raw, YearMonth fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return YearMonth.parse(raw.trim(), YM_FMT);
        } catch (DateTimeParseException ignored) {
            return fallback;
        }
    }

    private static LocalDate parseDate(String raw, LocalDate fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException ignored) {
            return fallback;
        }
    }

    private static Integer parseOptionalId(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            int val = Integer.parseInt(raw.trim());
            return val > 0 ? val : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static String normalizeChoice(String raw, List<String> allowed, String fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String trimmed = raw.trim();
        for (String option : allowed) {
            if (option.equalsIgnoreCase(trimmed)) {
                return option;
            }
        }
        return fallback;
    }

    private static BigDecimal money(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        if (value instanceof BigDecimal bd) {
            return bd;
        }
        if (value instanceof Number n) {
            return BigDecimal.valueOf(n.doubleValue());
        }
        return new BigDecimal(value.toString());
    }

    private static long count(Object value) {
        if (value == null) {
            return 0L;
        }
        if (value instanceof Number n) {
            return n.longValue();
        }
        return Long.parseLong(value.toString());
    }

    private static int percent(long part, long total) {
        if (total <= 0) {
            return 0;
        }
        return (int) Math.min(100, Math.round((part * 100.0) / total));
    }

    private static String formatVnd(BigDecimal amount) {
        var symbols = new DecimalFormatSymbols(Locale.forLanguageTag("vi-VN"));
        symbols.setGroupingSeparator('.');
        return new DecimalFormat("#,##0", symbols).format(amount);
    }

    private static String formatDate(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof Date d) {
            return DATE_FMT.format(d.toLocalDate());
        }
        if (value instanceof Timestamp ts) {
            return DATE_FMT.format(ts.toLocalDateTime().toLocalDate());
        }
        if (value instanceof LocalDate ld) {
            return DATE_FMT.format(ld);
        }
        return value.toString();
    }

    private static String formatYearMonth(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof Date d) {
            return YM_FMT.format(d.toLocalDate());
        }
        if (value instanceof Timestamp ts) {
            return YM_FMT.format(ts.toLocalDateTime().toLocalDate());
        }
        if (value instanceof LocalDate ld) {
            return YM_FMT.format(ld);
        }
        return value.toString();
    }

    private static String formatDateTime(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof Timestamp ts) {
            return DATETIME_FMT.format(ts.toLocalDateTime());
        }
        if (value instanceof LocalDateTime ldt) {
            return DATETIME_FMT.format(ldt);
        }
        return value.toString();
    }

    private static String csvCell(Object raw) {
        String text = raw == null ? "" : raw.toString().replace("\r", " ").replace("\n", " ");
        if (!text.isEmpty()) {
            char first = text.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@') {
                text = "'" + text;
            }
        }
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }

    private static String jsonStrings(List<String> items) {
        var sb = new StringBuilder("[");
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append('"').append(escapeJson(items.get(i))).append('"');
        }
        return sb.append(']').toString();
    }

    private static String jsonNumbers(List<BigDecimal> items) {
        var sb = new StringBuilder("[");
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(items.get(i).stripTrailingZeros().toPlainString());
        }
        return sb.append(']').toString();
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        var sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                case '<' -> sb.append("\\u003c");
                case '>' -> sb.append("\\u003e");
                case '&' -> sb.append("\\u0026");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }
}

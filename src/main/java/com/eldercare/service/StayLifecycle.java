package com.eldercare.service;

import com.eldercare.constants.CenterTime;
import com.eldercare.repository.AdmissionRepository;
import com.eldercare.utils.Database;
import com.eldercare.utils.Jdbc;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.eldercare.utils.Jdbc.*;

/** Serialise all stay decisions on the original admission, including timer and gateway work. */
public final class StayLifecycle {
    private StayLifecycle() {}

    public static void audit(Connection c, Object root, Integer actor, String action, String detail) throws SQLException {
        update(c, "INSERT INTO dbo.StayAudit(RequestID,ActorID,ActionName,Detail) VALUES(?,?,?,?)",
                root, actor, action, detail);
    }

    static boolean elapsed(Object deadline, LocalDateTime now) {
        if (deadline instanceof java.sql.Timestamp stamp) deadline = stamp.toLocalDateTime();
        return deadline instanceof LocalDateTime time && !now.isBefore(time);
    }

    static void requireActive(Connection c, int id, LocalDate today) throws SQLException {
        if (one(c, """
                SELECT c.ContractID FROM dbo.Contracts c WITH (UPDLOCK,HOLDLOCK)
                JOIN dbo.ResidencyRecords r ON c.ResidencyID=r.ResidencyID AND r.Status='ACTIVE'
                WHERE c.RequestID=? AND c.Status='CONFIRMED' AND c.EndDate>?
                """, id, today).isEmpty()) {
            throw new IllegalStateException("Hợp đồng không còn hiệu lực. Vui lòng kiểm tra gia hạn.");
        }
    }

    static void requireHold(Connection c, int root) throws SQLException {
        var stay = new AdmissionRepository().latestStay(c, root);
        if (!"RESERVED".equals(stay.get("status")) || elapsed(stay.get("reservedUntil"), LocalDateTime.now(CenterTime.ZONE))) {
            throw new IllegalStateException("Đã hết hạn giữ giường. Vui lòng xếp lại phòng.");
        }
    }

    /** Compute each anniversary from the original day, including after a short February. */
    record Month(LocalDate start, LocalDate end) {
        int days() { return (int) ChronoUnit.DAYS.between(start, end); }

        int daysLeft(LocalDate from, LocalDate expiry) {
            LocalDate until = expiry != null && expiry.isBefore(end) ? expiry : end;
            return (int) ChronoUnit.DAYS.between(from, until);
        }

        BigDecimal prorate(BigDecimal rate, int days) {
            if (days < 0 || days > days()) throw new IllegalArgumentException("Số ngày tính phí không hợp lệ.");
            return rate.multiply(BigDecimal.valueOf(days)).divide(BigDecimal.valueOf(days()), 0, RoundingMode.HALF_UP);
        }
    }

    static Month monthAt(LocalDate anchor, LocalDate day) {
        long offset = ChronoUnit.MONTHS.between(YearMonth.from(anchor), YearMonth.from(day));
        if (anchor.plusMonths(offset).isAfter(day)) offset--;
        return new Month(anchor.plusMonths(offset), anchor.plusMonths(offset + 1));
    }

    static List<LocalDate> cycles(LocalDate anchor, LocalDate end, LocalDate today, LocalDate coveredUntil) {
        var starts = new ArrayList<LocalDate>();
        LocalDate next = anchor.plusMonths(1);
        if (coveredUntil != null && coveredUntil.isAfter(next)) next = coveredUntil;
        while (next.isBefore(end) && !next.isAfter(today)) {
            starts.add(next);
            next = monthAt(anchor, next).end();
        }
        return starts;
    }

    // Honor periods already issued. A full legacy 30-day bill consumes a calendar
    // installment even if its recorded end precedes the corresponding anniversary.
    static LocalDate coverage(LocalDate anchor, LocalDate initial, LocalDate latest, LocalDate until) {
        if (latest == null) return until;
        if (until == null) until = latest.plusMonths(1);
        if (initial != null && !monthAt(anchor,latest).start().equals(latest) && until.equals(latest.plusDays(30))) {
            long elapsed = ChronoUnit.DAYS.between(initial, latest);
            if (elapsed > 0 && elapsed % 30 == 0) {
                LocalDate anniversary = anchor.plusMonths(elapsed / 30 + 1);
                if (anniversary.isAfter(until)) return anniversary;
            }
        }
        return until;
    }

    private static LocalDate dateOf(Object value) {
        return value == null ? null : LocalDate.parse(value.toString());
    }

    /** The first cycle was collected at confirmation. Each subsequent started cycle is billed once. */
    public static void billCycles(Connection c, int root, LocalDate today) throws SQLException {
        var stay = one(c, """
                SELECT c.ContractID AS contractId,c.RoomFee AS roomFee,c.CareFee AS careFee,c.CreatedBy AS author,
                    c.EndDate AS ends,c.StartDate AS anchor,a.FamilyUserID AS family
                FROM dbo.Contracts c WITH (UPDLOCK,HOLDLOCK)
                JOIN dbo.AdmissionRequests a ON a.RequestID=c.RequestID
                JOIN dbo.ResidencyRecords r ON r.ResidencyID=c.ResidencyID
                WHERE c.RequestID=? AND c.Status='CONFIRMED' AND r.Status='ACTIVE'
                """, root);
        if (stay.get("anchor")==null || stay.get("ends")==null) return;
        var end = LocalDate.parse(stay.get("ends").toString());
        var contract = stay.get("contractId");
        var anchor = dateOf(stay.get("anchor"));
        var last = one(c, """
                SELECT TOP (1) i.PeriodStart AS starts,i.PeriodEnd AS ends,init.PeriodStart AS initial
                FROM dbo.Invoices i WITH (UPDLOCK,HOLDLOCK)
                JOIN dbo.Invoices init ON init.ContractID=i.ContractID AND init.InvoiceKind='INITIAL'
                    AND init.Status<>'CANCELLED'
                WHERE i.ContractID=? AND i.InvoiceKind IN ('INITIAL','MONTHLY') AND i.Status<>'CANCELLED'
                ORDER BY i.PeriodStart DESC,i.InvoiceID DESC
                """,contract);
        if (last.isEmpty()) throw new IllegalStateException("Thiếu hóa đơn đầu kỳ của hợp đồng.");
        var covered = coverage(anchor, dateOf(last.get("initial")), dateOf(last.get("starts")), dateOf(last.get("ends")));
        for (var date : cycles(anchor, end, today, covered)) {
            var period = monthAt(anchor,date);
            int days = period.daysLeft(date,end);
            LocalDate until = date.plusDays(days);
            var room = period.prorate((BigDecimal)stay.get("roomFee"),days);
            var care = period.prorate((BigDecimal)stay.get("careFee"),days);
            var vat = AdmissionPaymentService.vatAmount(room.add(care));
            update(c, """
                    INSERT INTO dbo.Invoices(ContractID,InvoiceCode,BillingMonth,InvoiceKind,PeriodStart,PeriodEnd,
                        RoomFee,CareFee,AdditionalFee,DueDate,CreatedBy)
                    VALUES(?,?,?,'MONTHLY',?,?,?,?,?,?,?)
                    """, contract, "MO-" + UUID.randomUUID(), date.withDayOfMonth(1), date, until,
                    room, care, vat, date, stay.get("author"));
            new AdmissionRepository().insertNotification(c, (int)stay.get("family"), "Hóa đơn lưu trú mới",
                    "Hồ sơ #" + root + " · kỳ từ " + AdmissionService.formatDateVi(date) + ". Xem mục Hóa đơn và phụ lục.");
            audit(c,root,null,"MONTHLY",date.toString());
        }
    }

    static void releaseInitial(Connection c, int root, int family, String reason) throws SQLException {
        var repo = new AdmissionRepository();
        var stay = repo.latestStay(c, root);
        if (!"RESERVED".equals(stay.get("status"))) throw new IllegalStateException("Trạng thái giường đã thay đổi.");
        repo.cancelUnpaidInvoices(c, root);
        repo.cancelContracts(c, root);
        repo.cancelReservedStay(c, root, reason);
        if (repo.setBedStatus(c,(int)stay.get("bedId"),"RESERVED","AVAILABLE")!=1)
            throw new IllegalStateException("Giường đã đổi trạng thái.");
        repo.setRequestedBed(c, root, null);
        repo.setStatus(c,root,"APPROVED");
        repo.insertNotification(c,family,"Đã thu hồi giường", "Hồ sơ #" + root + ". " + reason);
        audit(c,root,null,"RELEASE_HOLD",reason);
    }

    static void releaseUpgrade(Connection c, int root, int family, Map<String,Object> tr, String reason)
            throws SQLException {
        var repo = new AdmissionRepository();
        if ("AWAITING_PAYMENT".equals(tr.get("status"))) {
            new AdmissionPaymentService().cancelTransferInvoices(c, (int)tr.get("id"));
        }
        if ("AWAITING_FAMILY".equals(tr.get("status")) || "AWAITING_PAYMENT".equals(tr.get("status"))) {
            if (repo.setBedStatus(c,(int)tr.get("bedId"),"RESERVED","AVAILABLE")!=1)
                throw new IllegalStateException("Giường đề xuất đã đổi trạng thái.");
        }
        update(c,"UPDATE dbo.AdmissionRequests SET Status='CANCELLED',ReviewNote=? WHERE RequestID=?",
                reason,tr.get("id"));
        repo.insertNotification(c,family,"Đã đóng yêu cầu chuyển phòng","Hồ sơ #" + root + ". " + reason);
        audit(c,root,null,"CLOSE_TRANSFER","#" + tr.get("id") + " · " + reason);
    }

    static boolean expiredUpgrade(Connection c, int root, Object transfer, LocalDateTime now) throws SQLException {
        return one(c, """
                SELECT i.InvoiceID FROM dbo.Invoices i JOIN dbo.Contracts ct ON ct.ContractID=i.ContractID
                JOIN dbo.TransferOffers o ON o.TransferID=i.TransferRequestID AND o.ContractID=ct.ContractID
                WHERE ct.RequestID=? AND i.TransferRequestID=? AND i.Status<>'CANCELLED'
                  AND o.AcceptedAt IS NOT NULL AND o.AcceptedBy IS NOT NULL
                  AND ct.Status='CONFIRMED' AND ct.EndDate>? AND i.HoldUntil>?
                """, root, transfer, now.toLocalDate(),now).isEmpty();
    }

    static void tick(Connection c, int root, LocalDateTime now) throws SQLException {
        var repo = new AdmissionRepository();
        var row = repo.findRequest(c,root,true);
        if (row.isEmpty()) return;
        int family = (int) row.get("familyId");
        if (!"ADMITTED".equals(row.get("status"))) {
            var stay = repo.latestStay(c,root);
            if (!"RESERVED".equals(stay.get("status")) || !elapsed(stay.get("reservedUntil"),now)) return;
            var invoice = new AdmissionPaymentService().initialInvoice(c,root,true);
            if (Boolean.TRUE.equals(invoice.get("paid")) || Boolean.TRUE.equals(invoice.get("conflict"))) return;
            releaseInitial(c,root,family,"Quá 72 giờ. Khoản đã thu một phần được giữ trong sổ đối soát hoàn tiền.");
            return;
        }
        billCycles(c,root,now.toLocalDate());
        var tr = repo.findOpenTransfer(c,root,true);
        if (!tr.isEmpty() && (!now.toLocalDate().isBefore(LocalDate.parse(row.get("ends").toString()))
                || "AWAITING_FAMILY".equals(tr.get("status")) && elapsed(tr.get("offerDeadline"),now)
                || "AWAITING_PAYMENT".equals(tr.get("status")) && expiredUpgrade(c,root,tr.get("id"),now))) {
            releaseUpgrade(c,root,family,tr,"Đã hết hạn giữ chỗ hoặc lưu trú. Kiểm tra khoản đã thu trong sổ đối soát.");
        }
    }

    public static void runDue() throws SQLException {
        runDue(LocalDateTime.now(CenterTime.ZONE).withNano(0));
    }

    static void runDue(LocalDateTime now) throws SQLException {
        List<Map<String,Object>> due;
        try (var c = Database.connect()) {
            due = rows(c, """
                    SELECT DISTINCT a.RequestID AS id FROM dbo.AdmissionRequests a
                    JOIN dbo.ResidencyRecords r ON r.RequestID=a.RequestID
                    LEFT JOIN dbo.Contracts ct ON ct.ResidencyID=r.ResidencyID AND ct.Status='CONFIRMED'
                    WHERE a.RequestType='ADMISSION' AND (
                        (r.Status='RESERVED' AND r.ReservedUntil<=? AND a.Status IN
                            ('ROOM_SELECTED','WAITING_CONTRACT_APPROVAL','CONTRACT_CHANGES','WAITING_CONFIRMATION','CONFIRMED')
                            AND NOT EXISTS (SELECT 1 FROM dbo.Invoices b WHERE b.ContractID=ct.ContractID
                                AND b.InvoiceKind='INITIAL' AND b.Status='PAID'))
                        OR (r.Status='ACTIVE' AND a.Status='ADMITTED' AND
                            ((ct.ContractID IS NOT NULL AND DATEADD(month,1,ct.StartDate)<=?
                              AND DATEADD(month,1,ct.StartDate)<ct.EndDate
                              AND NOT EXISTS (
                                  SELECT 1 FROM dbo.Invoices b WHERE b.ContractID=ct.ContractID
                                  AND b.InvoiceKind IN ('INITIAL','MONTHLY') AND b.Status<>'CANCELLED'
                                  AND (b.PeriodEnd>? OR b.PeriodEnd>=ct.EndDate)))
                              OR EXISTS(
                              SELECT 1 FROM dbo.AdmissionRequests tr WHERE tr.OriginalRequestID=a.RequestID
                                AND tr.RequestType='TRANSFER' AND tr.Status IN ('PENDING','UNDER_REVIEW','AWAITING_FAMILY','AWAITING_PAYMENT')))))
                    """, now, now.toLocalDate(), now.toLocalDate());
        }
        for (var item:due) {
            try {
                Jdbc.transaction(c -> { tick(c,(int)item.get("id"),now); return null; });
            } catch (SQLException | RuntimeException e) {
                System.getLogger("eldercare").log(System.Logger.Level.ERROR,"Stay task #" + item.get("id"), e);
            }
        }
    }
}

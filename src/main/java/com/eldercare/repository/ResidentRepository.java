package com.eldercare.repository;

import com.eldercare.constants.CenterTime;
import com.eldercare.constants.ResidentLabels;
import com.eldercare.dto.ResidentRequest;
import com.eldercare.service.AdmissionPaymentService;
import com.eldercare.service.AdmissionService;
import com.eldercare.service.StayLifecycle;
import com.eldercare.model.Account;
import com.eldercare.model.Role;
import com.eldercare.utils.Database;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

import static com.eldercare.utils.Jdbc.insert;
import static com.eldercare.utils.Jdbc.one;
import static com.eldercare.utils.Jdbc.rows;
import static com.eldercare.utils.Jdbc.transaction;
import static com.eldercare.utils.Jdbc.update;

public final class ResidentRepository {
    private static final String STAYS = """
            SELECT a.RequestID AS id,a.ElderlyID AS elderlyId,e.FullName AS name,a.FamilyUserID AS familyId,
                   c.ContractID AS contractId,c.ContractCode AS contractCode,COALESCE(c.EndDate,r.PlannedEndDate) AS ends,
                   c.Status AS contractStatus,
                   c.CreatedBy AS contractAuthor,r.ResidencyID AS stayId,r.Status AS stayStatus,r.BedID AS bedId,
                   pending.RequestID AS pendingId,pending.RequestType AS pendingType,pending.Status AS pendingStatus,
                   rm.RoomTypeID AS currentType,CONCAT(f.BuildingName,N' · Tầng ',f.FloorNumber,
                   N' · Phòng ',rm.RoomNumber,N' · Giường ',b.BedNumber) AS location
            FROM dbo.AdmissionRequests a JOIN dbo.ElderlyProfiles e ON e.ElderlyID=a.ElderlyID
            JOIN dbo.Contracts c ON c.RequestID=a.RequestID AND c.Status IN ('CONFIRMED','ENDED','COMPLETED')
            JOIN dbo.ResidencyRecords r ON r.ResidencyID=c.ResidencyID
            JOIN dbo.Beds b ON b.BedID=r.BedID JOIN dbo.Rooms rm ON rm.RoomID=b.RoomID
            JOIN dbo.FacilityLocations f ON f.FloorID=rm.FloorID
            OUTER APPLY (SELECT TOP(1) q.RequestID,q.RequestType,q.Status FROM dbo.AdmissionRequests q
                         WHERE q.OriginalRequestID=a.RequestID AND q.RequestType IN ('EXTENSION','TRANSFER','DISCHARGE')
                           AND ((q.RequestType='TRANSFER' AND q.Status IN ('PENDING','UNDER_REVIEW','AWAITING_FAMILY','AWAITING_PAYMENT'))
                             OR (q.RequestType<>'TRANSFER' AND q.Status IN ('PENDING','APPROVED'))) ORDER BY q.RequestID DESC) pending
            WHERE a.RequestType='ADMISSION' AND a.Status='ADMITTED'
            """;
    private static final String FAMILY_ACCESS = """
            AND EXISTS (SELECT 1 FROM dbo.FamilyRelationships f WHERE f.ElderlyID=a.ElderlyID
                        AND f.FamilyUserID=? AND f.VerificationStatus='VERIFIED')
            """;
    private static final String REQUESTS = """
            SELECT q.RequestID AS id,q.OriginalRequestID AS root,q.RequestType AS type,q.Status AS status,
                   q.CareRequirements AS reason,q.ReviewNote AS reviewNote,q.ProcessingNote AS processingNote,
                   q.RequestDate AS created,q.ReviewedAt AS reviewed,q.ProcessedAt AS processed,q.PriorEndDate AS priorEnd,
                   q.ExpectedEndDate AS requestedEnd,q.RoomTypeID AS roomTypeId,q.SystemGenerated AS automated,
                   CONCAT(t.RoomType,N' / ',t.Quality) AS roomType,u.FullName AS requester,
                   m.FullName AS reviewer,s.FullName AS processor
            FROM dbo.AdmissionRequests q JOIN dbo.RoomTypes t ON t.RoomTypeID=q.RoomTypeID
            JOIN dbo.Users u ON u.UserID=q.RegisteredBy LEFT JOIN dbo.Users m ON m.UserID=q.ReviewedBy
            LEFT JOIN dbo.Users s ON s.UserID=q.ProcessedBy
            WHERE q.RequestType IN ('EXTENSION','TRANSFER','DISCHARGE')
            """;

    public List<Map<String, Object>> list(Account actor) throws SQLException {
        try (var c = Database.connect()) {
            String order = " ORDER BY CASE WHEN pending.RequestID IS NOT NULL THEN 0 WHEN r.Status='ACTIVE' THEN 1 ELSE 2 END,e.FullName,a.RequestID DESC";
            return actor.role() == Role.FAMILY
                    ? rows(c, STAYS + FAMILY_ACCESS + order, actor.id()) : rows(c, STAYS + order);
        }
    }

    /** Only the family that registered the admission can open its documents and ledger. */
    private static Map<String, Object> staySummary(Connection c, Account actor, int root) throws SQLException {
        if (!actor.isAdmissionsOperator()) throw new SecurityException();
        var stay = visibleStay(c, actor, root);
        var today = LocalDate.now(CenterTime.ZONE);
        stay.put("code", AdmissionService.formatAdmissionCode(root));
        stay.put("endsVi", AdmissionService.formatDateVi(stay.get("ends")));
        if (stay.get("ends") != null) {
            var end = date(stay.get("ends"));
            stay.put("daysLeft", ChronoUnit.DAYS.between(today, end));
            stay.put("minExtension", (today.isAfter(end) ? today : end).plusDays(1));
        }
        var profile = one(c, """
                SELECT ep.DateOfBirth AS birth,ep.Gender AS gender,r.CheckedInAt AS checkedIn,
                       r.CheckedOutAt AS checkedOut,ct.StartDate AS starts,
                       b.BedNumber AS bed,rm.RoomNumber AS room,f.BuildingName AS building,f.FloorNumber AS floor,
                       rt.DisplayName AS typeName,CONCAT(rt.RoomType,' / ',rt.Quality) AS roomType
                FROM dbo.ResidencyRecords r JOIN dbo.Contracts ct ON ct.ResidencyID=r.ResidencyID
                JOIN dbo.ElderlyProfiles ep ON ep.ElderlyID=r.ElderlyID
                JOIN dbo.Beds b ON b.BedID=r.BedID JOIN dbo.Rooms rm ON rm.RoomID=b.RoomID
                JOIN dbo.RoomTypes rt ON rt.RoomTypeID=rm.RoomTypeID
                JOIN dbo.FacilityLocations f ON f.FloorID=rm.FloorID
                WHERE r.ResidencyID=? AND ct.ContractID=? AND ct.RequestID=?
                """, stay.get("stayId"),stay.get("contractId"),root);
        stay.putAll(required(profile));
        stay.put("startsVi", AdmissionService.formatDateVi(stay.get("starts")));
        stay.put("birthVi", AdmissionService.formatDateVi(stay.get("birth")));
        if (stay.get("birth") != null && !date(stay.get("birth")).isAfter(today)) {
            stay.put("age", ChronoUnit.YEARS.between(date(stay.get("birth")), today));
        }
        if (stay.get("typeName") == null || stay.get("typeName").toString().isBlank()) {
            stay.put("typeName", AdmissionService.formatRoomTypeVi((String)stay.get("roomType")));
        }
        boolean canView = actor.role() != Role.FAMILY || Integer.valueOf(actor.id()).equals(stay.get("familyId"));
        stay.put("canViewDossier", canView);
        if (canView) {
            var balances = outstanding(c,stay.get("contractId"),false);
            stay.put("balances", balances);
            stay.put("balance", balances.stream().map(i -> (BigDecimal)i.get("balance"))
                    .reduce(BigDecimal.ZERO, BigDecimal::add));
        }
        return stay;
    }

    public Map<String, Object> detail(Account actor, int root) throws SQLException {
        try (var c = Database.connect()) {
            var stay = staySummary(c, actor, root);
            if (Boolean.TRUE.equals(stay.get("canViewDossier"))) {
                var terms = required(one(c, """
                        SELECT ct.RoomFee AS roomFee,ct.CareFee AS careFee,u.FullName AS familyName,
                               u.Phone AS familyPhone,fr.RelationshipType AS relationship
                        FROM dbo.Contracts ct JOIN dbo.AdmissionRequests a ON a.RequestID=ct.RequestID
                        JOIN dbo.Users u ON u.UserID=a.FamilyUserID
                        LEFT JOIN dbo.FamilyRelationships fr ON fr.FamilyUserID=a.FamilyUserID AND fr.ElderlyID=a.ElderlyID
                        WHERE ct.ContractID=? AND ct.RequestID=?
                        """, stay.get("contractId"),root));
                stay.putAll(terms);
                var room = (BigDecimal)terms.get("roomFee");
                var care = (BigDecimal)terms.get("careFee");
                stay.put("vat", AdmissionPaymentService.vatAmount(room.add(care)));
                stay.put("monthly", AdmissionPaymentService.totalWithVat(room,care));
                stay.put("vatPercent", com.eldercare.constants.Constants.VAT_PERCENT);
                var services = new AdmissionRepository().requestServices(c,root);
                services.forEach(item -> item.put("name",AdmissionService.formatServiceVi((String)item.get("label"))));
                stay.put("services", services);
            }
            stay.put("requests", rows(c, REQUESTS + " AND q.OriginalRequestID=? ORDER BY q.RequestID DESC", root));
            stay.put("history", rows(c, """
                    SELECT r.Status AS status,r.StartDate AS started,r.EndDate AS ended,
                           r.CheckedOutAt AS checkedOut,r.ResidencyID AS stayId,
                           r.PlannedEndDate AS plannedEnd,CONCAT(f.BuildingName,N' · Tầng ',f.FloorNumber,
                           N' · Phòng ',rm.RoomNumber,N' · Giường ',b.BedNumber) AS location
                    FROM dbo.ResidencyRecords r JOIN dbo.AdmissionRequests a ON a.RequestID=r.RequestID
                    JOIN dbo.Beds b ON b.BedID=r.BedID JOIN dbo.Rooms rm ON rm.RoomID=b.RoomID
                    JOIN dbo.FacilityLocations f ON f.FloorID=rm.FloorID
                    WHERE (a.RequestID=? OR (a.OriginalRequestID=? AND a.RequestType='TRANSFER'))
                      AND r.Status NOT IN ('CANCELLED','RESERVED')
                    ORDER BY r.ResidencyID DESC
                    """, root, root));
            stay.put("notifications", actor.role() == Role.FAMILY ? rows(c, """
                    SELECT TOP(8) Title AS title,Content AS content
                    FROM dbo.Notifications WHERE UserID=? AND NotificationType=?
                    ORDER BY NotificationID DESC
                    """, actor.id(), "RESIDENCY:" + root) : List.of());
            return stay;
        }
    }

    public Map<String, Object> request(Account actor, int id) throws SQLException {
        try (var c = Database.connect()) {
            var request = required(one(c, REQUESTS + " AND q.RequestID=?", id));
            int root = (Integer) request.get("root");
            var stay = actor.isAdmissionsOperator()
                    ? staySummary(c, actor, root) : visibleStay(c, actor, root);
            request.put("stay", stay);
            request.put("roomType", AdmissionService.formatRoomTypeVi((String)request.get("roomType")));
            if (actor.role() == Role.STAFF && "APPROVED".equals(request.get("status"))) {
                if ("TRANSFER".equals(request.get("type"))) {
                    request.put("beds", rows(c, """
                            SELECT b.BedID AS id,CONCAT(f.BuildingName,N' · Tầng ',f.FloorNumber,
                                   N' · Phòng ',rm.RoomNumber,N' · Giường ',b.BedNumber) AS label
                            FROM dbo.Beds b JOIN dbo.Rooms rm ON rm.RoomID=b.RoomID
                            JOIN dbo.FacilityLocations f ON f.FloorID=rm.FloorID
                            WHERE b.Status='AVAILABLE' AND rm.Status='AVAILABLE' AND f.Status='ACTIVE' AND rm.RoomTypeID=?
                              AND NOT EXISTS (SELECT 1 FROM dbo.ResidencyRecords r WHERE r.BedID=b.BedID AND r.Status IN ('ACTIVE','RESERVED'))
                              AND NOT EXISTS (SELECT 1 FROM dbo.Notifications issue
                                              CROSS APPLY (SELECT CASE WHEN ISJSON(issue.Content)=1 THEN issue.Content ELSE N'{}' END AS safeContent) safe
                                              WHERE issue.NotificationType='EQUIPMENT_ISSUE'
                                                AND JSON_VALUE(safe.safeContent,'$.resourceType')='BED'
                                                AND TRY_CONVERT(int,JSON_VALUE(safe.safeContent,'$.resourceId'))=b.BedID
                                                AND JSON_VALUE(safe.safeContent,'$.issueStatus') IN ('PENDING','IN_PROGRESS','WAITING_INSPECTION'))
                            ORDER BY f.BuildingName,f.FloorNumber,rm.RoomNumber,b.BedNumber
                            """, request.get("roomTypeId")));
                } else if ("DISCHARGE".equals(request.get("type"))) {
                    request.put("balances", stay.get("balances"));
                }
            }
            return request;
        }
    }

    public int create(Account actor, int root, ResidentRequest request) throws SQLException {
        if (!("DISCHARGE".equals(request.type()) || "EXTENSION".equals(request.type()))
                || actor.role() != Role.FAMILY && !("DISCHARGE".equals(request.type()) && actor.isAdmissionsOperator())) {
            throw new SecurityException();
        }
        return transaction(c -> {
            lockRoot(c, root);
            var stay = visibleStay(c, actor, root);
            active(stay);
            if (!open(c, root).isEmpty()) {
                throw new IllegalStateException("Đang có yêu cầu lưu trú chờ xử lý.");
            }
            LocalDate priorEnd = date(stay.get("ends"));
            LocalDate today = LocalDate.now(CenterTime.ZONE);
            int room = (Integer) stay.get("currentType");
            LocalDate requestedEnd = today.plusDays(1);
            if ("EXTENSION".equals(request.type())) {
                requestedEnd = request.requestedEnd();
                if (requestedEnd == null || !requestedEnd.isAfter(priorEnd) || !requestedEnd.isAfter(today)) {
                    throw new IllegalArgumentException("Ngày kết thúc mới phải sau ngày hết hạn hiện tại và ngày hôm nay.");
                }
            }
            int family = actor.role() == Role.FAMILY ? actor.id() : (Integer) stay.get("familyId");
            int changeId = insertRequest(c, root, stay, family, actor.id(), request.type(), request.reason(), today,
                    requestedEnd, priorEnd, room, false);
            StayLifecycle.audit(c, root, actor.id(), request.type(), "#" + changeId);
            return changeId;
        });
    }

    public void review(Account manager, int id, boolean approve, String note) throws SQLException {
        if (manager.role() != Role.MANAGER) {
            throw new SecurityException();
        }
        transaction(c -> {
            var request = lockRequest(c, id);
            state(request, "PENDING");
            int root = (Integer) request.get("root");
            var stay = visibleStay(c, manager, root);
            active(stay);
            StayLifecycle.audit(c, root, manager.id(), approve ? "APPROVE" : "REJECT", "#" + id);
            update(c, """
                    UPDATE dbo.AdmissionRequests SET Status=?,ReviewedBy=?,ReviewedAt=GETDATE(),ReviewNote=?
                    WHERE RequestID=?
                    """, approve ? "APPROVED" : "REJECTED", manager.id(), note, id);
            notifyFamily(c, stay, root, approve ? "Yêu cầu lưu trú đã được duyệt" : "Yêu cầu lưu trú bị từ chối",
                    request.get("type"), id, note);
            return null;
        });
    }

    public void revoke(Account manager, int id, String reason) throws SQLException {
        if (manager.role() != Role.MANAGER) {
            throw new SecurityException();
        }
        transaction(c -> {
            var request = lockRequest(c, id);
            state(request, "APPROVED");
            StayLifecycle.audit(c, request.get("root"), manager.id(), "REVOKE", "#" + id);
            int root = (Integer) request.get("root");
            var stay = visibleStay(c, manager, root);
            update(c, """
                    UPDATE dbo.AdmissionRequests SET Status='CANCELLED',ProcessedBy=?,ProcessedAt=GETDATE(),ProcessingNote=?
                    WHERE RequestID=?
                    """, manager.id(), reason, id);
            notifyFamily(c, stay, root, "Yêu cầu lưu trú đã được hủy", request.get("type"), id, reason);
            return null;
        });
    }

    public void complete(Account staff, int id, Integer bed, String note, boolean confirmed) throws SQLException {
        if (staff.role() != Role.STAFF || !staff.isAdmissionsOperator()) {
            throw new SecurityException();
        }
        transaction(c -> {
            var request = lockRequest(c, id);
            state(request, "APPROVED");
            int root = (Integer) request.get("root");
            var stay = visibleStay(c, staff, root);
            active(stay);
            var now = LocalDateTime.now(CenterTime.ZONE).withNano(0);
            String type = (String) request.get("type");
            StayLifecycle.audit(c, root, staff.id(), "COMPLETE_" + type, "#" + id);
            switch (type) {
                case "EXTENSION" -> extend(c, stay, request, now.toLocalDate());
                case "DISCHARGE" -> discharge(c, stay, note, confirmed, now);
                default -> throw new IllegalStateException("Yêu cầu không hợp lệ.");
            }
            update(c, """
                    UPDATE dbo.AdmissionRequests SET Status='COMPLETED',ProcessedBy=?,ProcessedAt=GETDATE(),ProcessingNote=?
                    WHERE RequestID=?
                    """, staff.id(), note, id);
            notifyFamily(c, stay, root, "Đã hoàn tất yêu cầu lưu trú", type, id, null);
            return null;
        });
    }

    private static void extend(Connection c, Map<String, Object> stay, Map<String, Object> request, LocalDate today)
            throws SQLException {
        LocalDate newEnd = date(request.get("requestedEnd"));
        if (!newEnd.isAfter(date(stay.get("ends"))) || !newEnd.isAfter(today)) {
            throw new IllegalStateException("Ngày gia hạn đã không còn phù hợp với hợp đồng.");
        }
        com.eldercare.service.AdmissionService.preserveLegacyContract(c,(int)stay.get("id"));
        update(c, """
                INSERT INTO dbo.StayAnnex(ChangeID,ContractID,Kind,EffectiveAt,ApprovedBy,OldEnd,NewEnd)
                SELECT RequestID,?,'EXTENSION',SYSDATETIME(),ReviewedBy,?,? FROM dbo.AdmissionRequests WHERE RequestID=?
                """, stay.get("contractId"), stay.get("ends"), newEnd, request.get("id"));
        update(c, "UPDATE dbo.AdmissionRequests SET ExpectedEndDate=? WHERE RequestID=?", newEnd, stay.get("id"));
        update(c, "UPDATE dbo.Contracts SET EndDate=? WHERE ContractID=?", newEnd, stay.get("contractId"));
        update(c, "UPDATE dbo.ResidencyRecords SET PlannedEndDate=? WHERE ResidencyID=?", newEnd, stay.get("stayId"));
        StayLifecycle.billCycles(c,(int)stay.get("id"),today);
    }

    private static void transfer(Connection c, Map<String, Object> stay, Map<String, Object> request, int staff,
                                 Integer bed, LocalDateTime now) throws SQLException {
        if (bed == null || !now.toLocalDate().isBefore(date(stay.get("ends")))) {
            throw new IllegalStateException("Chọn giường mới trong thời hạn hợp đồng.");
        }
        if (update(c, """
                UPDATE b SET Status='OCCUPIED' FROM dbo.Beds b
                JOIN dbo.Rooms rm ON rm.RoomID=b.RoomID JOIN dbo.FacilityLocations f ON f.FloorID=rm.FloorID
                WHERE b.BedID=? AND b.Status='AVAILABLE' AND rm.Status='AVAILABLE' AND f.Status='ACTIVE' AND rm.RoomTypeID=?
                  AND NOT EXISTS (SELECT 1 FROM dbo.ResidencyRecords r WHERE r.BedID=b.BedID AND r.Status IN ('ACTIVE','RESERVED'))
                  AND NOT EXISTS (SELECT 1 FROM dbo.Notifications issue
                                  CROSS APPLY (SELECT CASE WHEN ISJSON(issue.Content)=1 THEN issue.Content ELSE N'{}' END AS safeContent) safe
                                  WHERE issue.NotificationType='EQUIPMENT_ISSUE'
                                    AND JSON_VALUE(safe.safeContent,'$.resourceType')='BED'
                                    AND TRY_CONVERT(int,JSON_VALUE(safe.safeContent,'$.resourceId'))=b.BedID
                                    AND JSON_VALUE(safe.safeContent,'$.issueStatus') IN ('PENDING','IN_PROGRESS','WAITING_INSPECTION'))
                """, bed, request.get("roomTypeId")) != 1) {
            throw new IllegalStateException("Giường đã chọn không còn trống hoặc không đúng loại phòng đã duyệt.");
        }
        closeStay(c, stay, "TRANSFERRED", "Chuyển phòng theo yêu cầu #" + request.get("id"), now);
        int next = insert(c, """
                INSERT INTO dbo.ResidencyRecords (ElderlyID,RequestID,BedID,AssignedBy,StartDate,PlannedEndDate,CheckedInAt,Status)
                OUTPUT inserted.ResidencyID VALUES (?,?,?,?,?,?,?,'ACTIVE')
                """, stay.get("elderlyId"), request.get("id"), bed, staff, now, stay.get("ends"), now);
        update(c, "UPDATE dbo.Contracts SET ResidencyID=? WHERE ContractID=?", next, stay.get("contractId"));
        update(c, "UPDATE dbo.AdmissionRequests SET RequestedBedID=? WHERE RequestID=?", bed, request.get("id"));
        update(c, """
                INSERT INTO dbo.RequestServices (RequestID,ServiceID,AgreedMonthlyPrice)
                SELECT ?,ServiceID,AgreedMonthlyPrice FROM dbo.RequestServices WHERE RequestID=?
                """, request.get("id"), stay.get("id"));
    }

    private static void discharge(Connection c, Map<String, Object> stay, String note, boolean confirmed, LocalDateTime now)
            throws SQLException {
        if (!confirmed) {
            throw new IllegalArgumentException("Xác nhận đã kiểm tra bàn giao, giấy tờ và nghĩa vụ còn lại.");
        }
        StayLifecycle.billCycles(c, (int) stay.get("id"), now.toLocalDate());
        if (!outstanding(c, stay.get("contractId"), true).isEmpty()
                || !one(c, """
                    SELECT TOP 1 RequestID FROM dbo.AdmissionRequests WHERE OriginalRequestID=?
                    AND RequestType='TRANSFER' AND Status IN ('PENDING','UNDER_REVIEW','AWAITING_FAMILY','AWAITING_PAYMENT')
                    """, stay.get("id")).isEmpty()) {
            throw new IllegalStateException("Còn hóa đơn chưa thanh toán đủ. Cần đối soát trước khi check-out.");
        }
        closeStay(c, stay, "COMPLETED", note, now);
        update(c, "UPDATE dbo.Contracts SET Status='COMPLETED' WHERE ContractID=?", stay.get("contractId"));
        update(c, "UPDATE dbo.ElderlyProfiles SET Status='DISCHARGED' WHERE ElderlyID=?", stay.get("elderlyId"));
        update(c, "UPDATE dbo.CarePlans SET Status='COMPLETED' WHERE ElderlyID=? AND Status IN ('ACTIVE','CONFIRMED')",
                stay.get("elderlyId"));
        update(c, """
                UPDATE dbo.CarePlans SET Status='CANCELLED' WHERE ElderlyID=?
                AND Status IN ('WAITING_FEEDBACK','REVISION_REQUIRED','FAMILY_ACCEPTED')
                """, stay.get("elderlyId"));
    }

    private static void closeStay(Connection c, Map<String, Object> stay, String status, String reason, LocalDateTime now)
            throws SQLException {
        if (update(c, "UPDATE dbo.Beds SET Status='AVAILABLE' WHERE BedID=? AND Status='OCCUPIED'", stay.get("bedId")) != 1
                || update(c, """
                UPDATE dbo.ResidencyRecords SET Status=?,EndDate=?,CheckedOutAt=?,EndReason=?
                WHERE ResidencyID=? AND Status='ACTIVE'
                """, status, now, now, reason, stay.get("stayId")) != 1) {
            throw new IllegalStateException("Dữ liệu giường hoặc hồ sơ lưu trú đã thay đổi.");
        }
    }

    private static List<Map<String, Object>> outstanding(Connection c, Object contract, boolean lock) throws SQLException {
        String hint = lock ? " WITH (HOLDLOCK)" : "";
        return rows(c, """
                SELECT i.InvoiceID AS id,i.InvoiceCode AS code,i.DueDate AS due,i.TotalAmount-COALESCE(t.paid,0) AS balance
                FROM dbo.Invoices i%s
                OUTER APPLY (SELECT SUM(p.Amount) AS paid FROM dbo.Payments p%s
                     WHERE p.InvoiceID=i.InvoiceID AND p.Status='SUCCESS' AND p.VerifiedAt IS NOT NULL) t
                WHERE i.ContractID=? AND i.Status NOT IN ('DRAFT','CANCELLED') AND i.TotalAmount>COALESCE(t.paid,0)
                ORDER BY i.DueDate,i.InvoiceID
                """.formatted(hint, hint), contract);
    }

    public void queueExpiredContracts() throws SQLException {
        LocalDate today = LocalDate.now(CenterTime.ZONE);
        List<Map<String, Object>> expired;
        try (var c = Database.connect()) {
            expired = rows(c, STAYS + " AND c.Status='CONFIRMED' AND r.Status='ACTIVE' AND c.EndDate<=?", today);
        }
        for (var item : expired) {
            int root = (Integer) item.get("id");
            transaction(c -> {
                lockRoot(c, root);
                var stay = one(c, STAYS + " AND a.RequestID=? AND r.Status='ACTIVE' AND c.Status='CONFIRMED' AND c.EndDate<=?",
                        root, today);
                if (stay.isEmpty()) {
                    return null;
                }
                var open = open(c, root);
                if (!open.isEmpty()) {
                    return null;
                }
                if (!one(c, """
                        SELECT TOP(1) RequestID FROM dbo.AdmissionRequests
                        WHERE OriginalRequestID=? AND RequestType='DISCHARGE' AND SystemGenerated=1 AND PriorEndDate=?
                        """, root, stay.get("ends")).isEmpty()) {
                    return null;
                }
                int id = insertRequest(c, root, stay, (Integer) stay.get("familyId"), (Integer) stay.get("contractAuthor"),
                        "DISCHARGE", "Hợp đồng đã hết hạn.", today, today.plusDays(1), date(stay.get("ends")),
                        (Integer) stay.get("currentType"), true);
                StayLifecycle.audit(c, root, null, "EXPIRED", "#" + id);
                notifyFamily(c, stay, root, "Hợp đồng đã hết hạn", "DISCHARGE", id, "Quản lý sẽ xem xét thủ tục kết thúc lưu trú.");
                return null;
            });
        }
    }

    private static int insertRequest(Connection c, int root, Map<String, Object> stay, int family, int actor,
                                     String type, String reason, LocalDate start, LocalDate end, LocalDate prior,
                                     int room, boolean automated) throws SQLException {
        return insert(c, """
                INSERT INTO dbo.AdmissionRequests (ElderlyID,FamilyUserID,RegisteredBy,RoomTypeID,RequestType,
                    OriginalRequestID,CareRequirements,ExpectedAdmissionDate,ExpectedEndDate,PriorEndDate,SystemGenerated)
                OUTPUT inserted.RequestID VALUES (?,?,?,?,?,?,?,?,?,?,?)
                """, stay.get("elderlyId"), family, actor, room, type, root, reason, start, end, prior, automated);
    }

    private static void notifyFamily(Connection c, Map<String, Object> stay, int root, String title,
                                     Object type, int id, String note) throws SQLException {
        String message = ResidentLabels.TYPES.get(type) + " #" + id + (note == null ? "." : ". " + note);
        update(c, """
                INSERT INTO dbo.Notifications (UserID,Title,Content,NotificationType)
                SELECT f.FamilyUserID,?,?,? FROM dbo.FamilyRelationships f
                WHERE f.ElderlyID=? AND f.VerificationStatus='VERIFIED'
                """, title, message, "RESIDENCY:" + root, stay.get("elderlyId"));
    }

    private static Map<String, Object> open(Connection c, int root) throws SQLException {
        return one(c, """
                SELECT TOP(1) RequestID AS id,RequestType AS type FROM dbo.AdmissionRequests
                WHERE OriginalRequestID=? AND RequestType IN ('EXTENSION','TRANSFER','DISCHARGE') AND ((RequestType='TRANSFER' AND Status IN ('PENDING','UNDER_REVIEW','AWAITING_FAMILY','AWAITING_PAYMENT'))
                    OR (RequestType<>'TRANSFER' AND Status IN ('PENDING','APPROVED')))
                """, root);
    }

    private static Map<String, Object> lockRequest(Connection c, int id) throws SQLException {
        var request = required(one(c, REQUESTS + " AND q.RequestID=?", id));
        if ("TRANSFER".equals(request.get("type"))) {
            throw new IllegalStateException("Vui lòng xử lý tại mục Chuyển giường.");
        }
        lockRoot(c, (Integer) request.get("root"));
        return required(one(c, REQUESTS + " AND q.RequestID=?", id));
    }

    private static void lockRoot(Connection c, int root) throws SQLException {
        required(one(c, """
                SELECT RequestID FROM dbo.AdmissionRequests WITH (UPDLOCK,HOLDLOCK)
                WHERE RequestID=? AND RequestType='ADMISSION' AND Status='ADMITTED'
                """, root));
    }

    private static Map<String, Object> visibleStay(Connection c, Account actor, int root) throws SQLException {
        String query = STAYS + " AND a.RequestID=?";
        return required(actor.role() == Role.FAMILY ? one(c, query + FAMILY_ACCESS, root, actor.id()) : one(c, query, root));
    }

    private static LocalDate date(Object date) {
        return LocalDate.parse(date.toString());
    }

    private static void state(Map<String, Object> request, String expected) {
        if (!expected.equals(request.get("status"))) {
            throw new IllegalStateException("Yêu cầu đã thay đổi hoặc chưa đến bước này.");
        }
    }

    private static void active(Map<String, Object> stay) {
        if (!"ACTIVE".equals(stay.get("stayStatus")) || !"CONFIRMED".equals(stay.get("contractStatus"))
                || stay.get("ends") == null) {
            throw new IllegalStateException("Hồ sơ lưu trú hiện không thể cập nhật.");
        }
    }

    private static Map<String, Object> required(Map<String, Object> data) {
        if (data.isEmpty()) {
            throw new NoSuchElementException();
        }
        return data;
    }
}

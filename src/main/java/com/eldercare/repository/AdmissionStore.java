package com.eldercare.repository;

import com.eldercare.dto.AdmissionChange;
import com.eldercare.dto.AdmissionEnrollment;

import com.eldercare.model.Account;
import com.eldercare.model.Role;
import com.eldercare.constants.CenterTime;

import com.eldercare.utils.Database;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.eldercare.utils.Jdbc.insert;
import static com.eldercare.utils.Jdbc.one;
import static com.eldercare.utils.Jdbc.rows;
import static com.eldercare.utils.Jdbc.transaction;
import static com.eldercare.utils.Jdbc.update;

public final class AdmissionStore {
    public static final Map<String, String> STATUS_LABELS = Map.ofEntries(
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
    private static final String SUMMARY = """
            SELECT a.RequestID AS id, a.Status AS status, e.FullName AS elderly,
                   a.ExpectedAdmissionDate AS starts, a.ExpectedEndDate AS ends, u.FullName AS family,
                   CONCAT(t.RoomType, ' / ', t.Quality) AS roomType
            FROM dbo.AdmissionRequests a
            JOIN dbo.ElderlyProfiles e ON e.ElderlyID = a.ElderlyID
            JOIN dbo.Users u ON u.UserID = a.FamilyUserID
            JOIN dbo.RoomTypes t ON t.RoomTypeID = a.RoomTypeID
            WHERE a.RequestType = 'ADMISSION'
            """;
    private static final Set<String> UNVERIFIED = Set.of("PENDING", "NEEDS_DOCUMENTS");



    public List<Map<String, Object>> list(Account account) throws SQLException {
        try (var connection = Database.connect()) {
            String order = " ORDER BY a.RequestID DESC";
            return switch (account.role()) {
                case FAMILY -> rows(connection, SUMMARY + " AND a.FamilyUserID = ?" + order, account.id());
                case MANAGER -> rows(connection, SUMMARY + " AND a.Status NOT IN ('PENDING','NEEDS_DOCUMENTS')" + order);
                case STAFF -> rows(connection, SUMMARY + order);
                default -> throw new SecurityException();
            };
        }
    }

    public Map<String, Object> catalog() throws SQLException {
        try (var connection = Database.connect()) {
            return Map.of("roomTypes", rows(connection, """
                    SELECT RoomTypeID AS id, CONCAT(RoomType, ' / ', Quality) AS label, MonthlyPrice AS price
                    FROM dbo.RoomTypes ORDER BY Capacity, MonthlyPrice
                    """), "services", rows(connection, """
                    SELECT ServiceID AS id, ServiceName AS label, MonthlyPrice AS price
                    FROM dbo.Services WHERE IsActive = 1 ORDER BY ServiceName
                    """));
        }
    }

    public List<Map<String, Object>> notifications(int family) throws SQLException {
        try (var connection = Database.connect()) {
            return rows(connection, """
                    SELECT TOP (8) Title AS title, Content AS content, CreatedAt AS created
                    FROM dbo.Notifications WHERE UserID = ? AND NotificationType = 'ADMISSION'
                    ORDER BY NotificationID DESC
                    """, family);
        }
    }

    public List<Map<String, Object>> inventory() throws SQLException {
        try (var connection = Database.connect()) {
            return rows(connection, """
                    SELECT l.BuildingName AS building, l.FloorNumber AS floor, r.RoomNumber AS room,
                           b.BedNumber AS bed, CONCAT(t.RoomType, ' / ', t.Quality) AS roomType, b.Status AS status
                    FROM dbo.Beds b JOIN dbo.Rooms r ON r.RoomID = b.RoomID
                    JOIN dbo.FacilityLocations l ON l.FloorID = r.FloorID
                    JOIN dbo.RoomTypes t ON t.RoomTypeID = r.RoomTypeID
                    ORDER BY l.BuildingName, l.FloorNumber, r.RoomNumber, b.BedNumber
                    """);
        }
    }

    public void addBed(String building, int floor, String room, String bed, int roomType) throws SQLException {
        transaction(connection -> {
            var type = one(connection, "SELECT Capacity AS maxBeds FROM dbo.RoomTypes WHERE RoomTypeID = ?", roomType);
            if (type.isEmpty()) {
                throw new IllegalArgumentException("Loại phòng không hợp lệ.");
            }
            var location = one(connection, """
                    SELECT FloorID AS id, Status AS status FROM dbo.FacilityLocations WITH (UPDLOCK, HOLDLOCK)
                    WHERE BuildingName = ? AND FloorNumber = ?
                    """, building, floor);
            int floorId = location.isEmpty() ? insert(connection, """
                    INSERT INTO dbo.FacilityLocations (BuildingName, FloorNumber)
                    OUTPUT inserted.FloorID VALUES (?, ?)
                    """, building, floor) : (Integer) location.get("id");
            if (!location.isEmpty() && !"ACTIVE".equals(location.get("status"))) {
                throw new IllegalStateException("Tầng đã ngừng hoạt động.");
            }
            var existing = one(connection, """
                    SELECT RoomID AS id, RoomTypeID AS type, Status AS status FROM dbo.Rooms WITH (UPDLOCK, HOLDLOCK)
                    WHERE FloorID = ? AND RoomNumber = ?
                    """, floorId, room);
            if (!existing.isEmpty() && (!Integer.valueOf(roomType).equals(existing.get("type"))
                    || !"AVAILABLE".equals(existing.get("status")))) {
                throw new IllegalStateException("Phòng đã tồn tại với loại phòng khác hoặc đang ngừng sử dụng.");
            }
            int roomId = existing.isEmpty() ? insert(connection, """
                    INSERT INTO dbo.Rooms (FloorID, RoomNumber, RoomTypeID)
                    OUTPUT inserted.RoomID VALUES (?, ?, ?)
                    """, floorId, room, roomType) : (Integer) existing.get("id");
            var count = one(connection, "SELECT COUNT(*) AS beds FROM dbo.Beds WHERE RoomID = ?", roomId);
            if ((Integer) count.get("beds") >= (Integer) type.get("maxBeds")) {
                throw new IllegalStateException("Phòng đã đủ số giường theo loại phòng.");
            }
            if (!one(connection, "SELECT BedID FROM dbo.Beds WHERE RoomID = ? AND BedNumber = ?", roomId, bed).isEmpty()) {
                throw new IllegalStateException("Mã giường đã tồn tại trong phòng.");
            }
            update(connection, "INSERT INTO dbo.Beds (RoomID, BedNumber) VALUES (?, ?)", roomId, bed);
            return null;
        });
    }

    public Map<String, Object> detail(Account account, int id) throws SQLException {
        try (var connection = Database.connect()) {
            var request = request(connection, account, id, false);
            var details = one(connection, """
                    SELECT e.FullName AS elderly, e.DateOfBirth AS birth, e.Gender AS gender, e.Address AS address,
                           e.MedicalHistory AS history, e.Allergies AS allergies, a.CareRequirements AS care,
                           a.ReviewNote AS reviewNote, f.RelationshipType AS relationship,
                           f.RepresentativeAuthority AS authority, f.VerificationDocumentPath AS proof,
                           a.MedicalDocumentPath AS medical, u.FullName AS family, u.Email AS email, u.Phone AS phone,
                           CONCAT(t.RoomType,' / ',t.Quality) AS roomType, b.BedNumber AS bed, r.RoomNumber AS room,
                           l.BuildingName AS building, l.FloorNumber AS floor
                    FROM dbo.AdmissionRequests a
                    JOIN dbo.ElderlyProfiles e ON e.ElderlyID = a.ElderlyID
                    JOIN dbo.FamilyRelationships f ON f.ElderlyID = a.ElderlyID AND f.FamilyUserID = a.FamilyUserID
                    JOIN dbo.Users u ON u.UserID = a.FamilyUserID
                    JOIN dbo.RoomTypes t ON t.RoomTypeID = a.RoomTypeID
                    LEFT JOIN dbo.Beds b ON b.BedID = a.RequestedBedID
                    LEFT JOIN dbo.Rooms r ON r.RoomID = b.RoomID
                    LEFT JOIN dbo.FacilityLocations l ON l.FloorID = r.FloorID
                    WHERE a.RequestID = ?
                    """, id);
            details.putAll(request);
            details.put("services", rows(connection, """
                    SELECT s.ServiceName AS label, rs.AgreedMonthlyPrice AS price
                    FROM dbo.RequestServices rs JOIN dbo.Services s ON s.ServiceID = rs.ServiceID
                    WHERE rs.RequestID = ? ORDER BY s.ServiceName
                    """, id));
            if (account.role() != Role.FAMILY || Set.of("WAITING_CONFIRMATION", "CONFIRMED", "ADMITTED").contains(request.get("status"))) {
                details.put("contract", one(connection, """
                        SELECT TOP (1) ContractCode AS code, RoomFee AS roomFee, CareFee AS careFee,
                               Terms AS terms, ApprovalNote AS note, ConfirmedAt AS confirmedAt
                        FROM dbo.Contracts WHERE RequestID = ? ORDER BY ContractID DESC
                        """, id));
            }
            if (account.role() == Role.STAFF && "APPROVED".equals(request.get("status"))) {
                details.put("beds", rows(connection, """
                        SELECT b.BedID AS id, CONCAT(l.BuildingName, N' · Tầng ', l.FloorNumber,
                               N' · Phòng ', r.RoomNumber, N' · Giường ', b.BedNumber) AS label
                        FROM dbo.Beds b JOIN dbo.Rooms r ON r.RoomID = b.RoomID
                        JOIN dbo.FacilityLocations l ON l.FloorID = r.FloorID
                        WHERE r.RoomTypeID = ? AND r.Status = 'AVAILABLE' AND l.Status = 'ACTIVE'
                          AND b.Status = 'AVAILABLE' AND NOT EXISTS (
                              SELECT 1 FROM dbo.ResidencyRecords rr WHERE rr.BedID = b.BedID
                              AND rr.Status IN ('RESERVED','ACTIVE','OCCUPIED'))
                        ORDER BY l.BuildingName, l.FloorNumber, r.RoomNumber, b.BedNumber
                        """, request.get("roomTypeId")));
            }
            if ("ADMITTED".equals(request.get("status"))) {
                details.put("examination", one(connection, """
                        SELECT TOP (1) ScheduledAt AS at FROM dbo.MedicalRecords
                        WHERE ElderlyID = ? AND ExaminationType = 'INITIAL' ORDER BY MedicalRecordID DESC
                        """, request.get("elderlyId")));
            }
            if (Set.of("CONFIRMED", "ADMITTED").contains(request.get("status"))) {
                details.put("initialPayment", AdmissionPayments.initialInvoice(connection, id, false));
            }
            return details;
        }
    }

    public int create(Account account, AdmissionEnrollment form) throws SQLException {
        if (account.role() != Role.FAMILY) {
            throw new SecurityException();
        }
        return transaction(connection -> {
            if (one(connection, "SELECT RoomTypeID FROM dbo.RoomTypes WHERE RoomTypeID = ?", form.roomType()).isEmpty()) {
                throw new IllegalArgumentException("Loại phòng không hợp lệ.");
            }
            int elderly = insert(connection, """
                    INSERT INTO dbo.ElderlyProfiles (FullName, DateOfBirth, Gender, Address, MedicalHistory, Allergies)
                    OUTPUT inserted.ElderlyID VALUES (?, ?, ?, ?, ?, ?)
                    """, form.name(), form.birth(), form.gender(), form.address(), form.history(), form.allergies());
            update(connection, """
                    INSERT INTO dbo.FamilyRelationships (FamilyUserID, ElderlyID, RelationshipType, IsPrimaryContact,
                        VerificationDocumentPath, RepresentativeAuthority) VALUES (?, ?, ?, 1, ?, ?)
                    """, account.id(), elderly, form.relationship(), form.proof(), form.authority());
            int id = insert(connection, """
                    INSERT INTO dbo.AdmissionRequests (ElderlyID, FamilyUserID, ExpectedAdmissionDate, ExpectedEndDate,
                        CareRequirements, RoomTypeID, RegisteredBy, MedicalDocumentPath)
                    OUTPUT inserted.RequestID VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """, elderly, account.id(), form.starts(), form.ends(), form.care(), form.roomType(), account.id(), form.medical());
            for (int service : form.services()) {
                if (update(connection, """
                        INSERT INTO dbo.RequestServices (RequestID, ServiceID, AgreedMonthlyPrice)
                        SELECT ?, ServiceID, MonthlyPrice FROM dbo.Services WHERE ServiceID = ? AND IsActive = 1
                        """, id, service) != 1) {
                    throw new IllegalArgumentException("Một dịch vụ đã chọn không còn khả dụng.");
                }
            }
            return id;
        });
    }

    public List<String> advance(Account account, int id, AdmissionChange change) throws SQLException {
        return transaction(connection -> {
            var current = request(connection, account, id, true);
            String status = (String) current.get("status");
            int elderly = (Integer) current.get("elderlyId");
            int family = (Integer) current.get("familyId");
            var replacedFiles = new ArrayList<String>();
            String next;
            switch (change.action()) {
                case "supplement" -> {
                    require(account, Role.FAMILY, status, "NEEDS_DOCUMENTS");
                    Object previousProof = one(connection, """
                            SELECT VerificationDocumentPath AS proof FROM dbo.FamilyRelationships
                            WHERE FamilyUserID = ? AND ElderlyID = ?
                            """, family, elderly).get("proof");
                    if (previousProof instanceof String key) {
                        replacedFiles.add(key);
                    }
                    update(connection, """
                            UPDATE dbo.FamilyRelationships SET VerificationStatus = 'PENDING', VerificationDocumentPath = ?
                            WHERE FamilyUserID = ? AND ElderlyID = ?
                            """, change.proof(), family, elderly);
                    if (change.medical() != null) {
                        if (current.get("medical") instanceof String key) {
                            replacedFiles.add(key);
                        }
                        update(connection, "UPDATE dbo.AdmissionRequests SET MedicalDocumentPath = ? WHERE RequestID = ?", change.medical(), id);
                    }
                    update(connection, "UPDATE dbo.AdmissionRequests SET ReviewNote = NULL WHERE RequestID = ?", id);
                    next = "PENDING";
                }
                case "verify", "requestDocuments" -> {
                    require(account, Role.STAFF, status, "PENDING");
                    boolean verified = change.action().equals("verify");
                    update(connection, """
                            UPDATE dbo.FamilyRelationships SET VerificationStatus = ?, VerifiedBy = ?, VerifiedAt = SYSDATETIME()
                            WHERE FamilyUserID = ? AND ElderlyID = ?
                            """, verified ? "VERIFIED" : "REJECTED", account.id(), family, elderly);
                    update(connection, "UPDATE dbo.AdmissionRequests SET ReviewNote = ? WHERE RequestID = ?", change.note(), id);
                    if (!verified) {
                        notifyFamily(connection, family, id, "Cần bổ sung giấy tờ", change.note());
                    }
                    next = verified ? "UNDER_REVIEW" : "NEEDS_DOCUMENTS";
                }
                case "approve", "reject" -> {
                    require(account, Role.MANAGER, status, "UNDER_REVIEW");
                    boolean approved = change.action().equals("approve");
                    update(connection, """
                            UPDATE dbo.AdmissionRequests SET ReviewedBy = ?, ReviewedAt = GETDATE(), ReviewNote = ? WHERE RequestID = ?
                            """, account.id(), change.note(), id);
                    notifyFamily(connection, family, id, approved ? "Yêu cầu lưu trú đã được duyệt" : "Yêu cầu lưu trú bị từ chối", change.note());
                    next = approved ? "APPROVED" : "REJECTED";
                }
                case "reserve" -> {
                    require(account, Role.STAFF, status, "APPROVED");
                    reserve(connection, account.id(), id, current, change.bed());
                    next = "ROOM_SELECTED";
                }
                case "draft" -> {
                    require(account, Role.STAFF, status, "ROOM_SELECTED", "CONTRACT_CHANGES");
                    draft(connection, account.id(), id, change.note());
                    next = "WAITING_CONTRACT_APPROVAL";
                }
                case "approveContract", "reviseContract" -> {
                    require(account, Role.MANAGER, status, "WAITING_CONTRACT_APPROVAL");
                    boolean approved = change.action().equals("approveContract");
                    checked(update(connection, """
                            UPDATE dbo.Contracts SET Status = ?, ApprovedBy = ?, ApprovedAt = ?, ApprovalNote = ?
                            WHERE RequestID = ? AND Status = 'PENDING_APPROVAL'
                            """, approved ? "APPROVED" : "CHANGES_REQUIRED", approved ? account.id() : null,
                            approved ? LocalDateTime.now(CenterTime.ZONE) : null, change.note(), id));
                    if (approved) {
                        notifyFamily(connection, family, id, "Hợp đồng đã được duyệt", "Vui lòng xem và xác nhận hợp đồng trong hồ sơ lưu trú.");
                    }
                    next = approved ? "WAITING_CONFIRMATION" : "CONTRACT_CHANGES";
                }
                case "confirm" -> {
                    require(account, Role.FAMILY, status, "WAITING_CONFIRMATION");
                    checked(update(connection, """
                            UPDATE dbo.Contracts SET Status = 'CONFIRMED', ConfirmedAt = GETDATE()
                            WHERE RequestID = ? AND Status = 'APPROVED'
                            """, id));
                    next = "CONFIRMED";
                }
                case "checkIn" -> {
                    require(account, Role.STAFF, status, "CONFIRMED");
                    checkIn(connection, id, current);
                    notifyFamily(connection, family, id, "Đã tiếp nhận người cao tuổi", "Lịch khám ban đầu được hiển thị trong hồ sơ lưu trú.");
                    next = "ADMITTED";
                }
                default -> throw new IllegalArgumentException("Thao tác không hợp lệ.");
            }
            checked(update(connection, "UPDATE dbo.AdmissionRequests SET Status = ? WHERE RequestID = ?", next, id));
            return replacedFiles;
        });
    }

    private static void reserve(Connection connection, int staff, int id, Map<String, Object> request, int bed) throws SQLException {
        if (!LocalDate.now(CenterTime.ZONE).isBefore(LocalDate.parse(request.get("ends").toString()))) {
            throw new IllegalStateException("Đã quá thời gian lưu trú dự kiến của hồ sơ này.");
        }
        if (update(connection, """
                UPDATE b SET Status = 'RESERVED'
                FROM dbo.Beds b JOIN dbo.Rooms r ON r.RoomID = b.RoomID
                JOIN dbo.FacilityLocations l ON l.FloorID = r.FloorID
                WHERE b.BedID = ? AND b.Status = 'AVAILABLE' AND r.Status = 'AVAILABLE'
                  AND l.Status = 'ACTIVE' AND r.RoomTypeID = ?
                  AND NOT EXISTS (SELECT 1 FROM dbo.ResidencyRecords rr WHERE rr.BedID = b.BedID
                                  AND rr.Status IN ('RESERVED','ACTIVE','OCCUPIED'))
                """, bed, request.get("roomTypeId")) != 1) {
            throw new IllegalStateException("Giường không còn khả dụng. Vui lòng chọn giường khác.");
        }
        update(connection, """
                INSERT INTO dbo.ResidencyRecords (ElderlyID, RequestID, BedID, AssignedBy, StartDate, PlannedEndDate)
                VALUES (?, ?, ?, ?, ?, ?)
                """, request.get("elderlyId"), id, bed, staff, request.get("starts"), request.get("ends"));
        update(connection, "UPDATE dbo.AdmissionRequests SET RequestedBedID = ? WHERE RequestID = ?", bed, id);
    }

    private static void draft(Connection connection, int staff, int id, String terms) throws SQLException {
        if (update(connection, """
                UPDATE dbo.Contracts SET Terms = ?, Status = 'PENDING_APPROVAL', ApprovalNote = NULL,
                    ApprovedBy = NULL, ApprovedAt = NULL WHERE RequestID = ? AND Status = 'CHANGES_REQUIRED'
                """, terms, id) == 1) {
            return;
        }
        checked(update(connection, """
                INSERT INTO dbo.Contracts (RequestID, CreatedBy, ContractCode, StartDate, EndDate, RoomFee, CareFee,
                    Terms, Status, ResidencyID)
                SELECT a.RequestID, ?, ?, a.ExpectedAdmissionDate, a.ExpectedEndDate, t.MonthlyPrice,
                    COALESCE((SELECT SUM(rs.AgreedMonthlyPrice) FROM dbo.RequestServices rs WHERE rs.RequestID = a.RequestID), 0),
                    ?, 'PENDING_APPROVAL', rr.ResidencyID
                FROM dbo.AdmissionRequests a JOIN dbo.RoomTypes t ON t.RoomTypeID = a.RoomTypeID
                JOIN dbo.ResidencyRecords rr ON rr.RequestID = a.RequestID AND rr.Status = 'RESERVED'
                WHERE a.RequestID = ?
                """, staff, "EC-" + UUID.randomUUID(), terms, id));
    }

    private static void checkIn(Connection connection, int id, Map<String, Object> request) throws SQLException {
        var now = LocalDateTime.now(CenterTime.ZONE).withNano(0);
        LocalDate ends = LocalDate.parse(request.get("ends").toString());
        if (now.toLocalDate().isBefore(LocalDate.parse(request.get("starts").toString())) || !now.toLocalDate().isBefore(ends)) {
            throw new IllegalStateException("Chỉ check-in trong khoảng thời gian lưu trú đã xác nhận.");
        }
        if (!Boolean.TRUE.equals(AdmissionPayments.initialInvoice(connection, id, true).get("paid"))) {
            throw new IllegalStateException("Chưa xác minh thanh toán đủ hóa đơn ban đầu. Vui lòng liên hệ Thu ngân trước khi check-in.");
        }
        checked(update(connection, "UPDATE dbo.Beds SET Status = 'OCCUPIED' WHERE BedID = ? AND Status = 'RESERVED'", request.get("bedId")));
        checked(update(connection, """
                UPDATE dbo.ResidencyRecords SET Status = 'ACTIVE', CheckedInAt = ?, StartDate = ?
                WHERE RequestID = ? AND Status = 'RESERVED'
                """, now, now, id));
        update(connection, "UPDATE dbo.ElderlyProfiles SET Status = 'ACTIVE' WHERE ElderlyID = ?", request.get("elderlyId"));
        update(connection, """
                INSERT INTO dbo.MedicalRecords (ElderlyID, ScheduledAt, ExaminationType) VALUES (?, ?, 'INITIAL')
                """, request.get("elderlyId"), now.plusHours(1));
    }

    private static void notifyFamily(Connection connection, int family, int id, String title, String note) throws SQLException {
        update(connection, """
                INSERT INTO dbo.Notifications (UserID, Title, Content, NotificationType) VALUES (?, ?, ?, 'ADMISSION')
                """, family, title, "Hồ sơ #" + id + (note == null || note.isBlank() ? "." : ": " + note));
    }

    private static void require(Account account, Role role, String status, String... valid) {
        if (account.role() != role) {
            throw new SecurityException();
        }
        if (!Set.of(valid).contains(status)) {
            throw new IllegalStateException("Hồ sơ đã thay đổi hoặc chưa đến bước này.");
        }
    }

    private static void checked(int changed) {
        if (changed != 1) {
            throw new IllegalStateException("Dữ liệu hồ sơ đã thay đổi. Vui lòng mở lại hồ sơ.");
        }
    }

    private static Map<String, Object> request(Connection connection, Account account, int id, boolean lock) throws SQLException {
        var row = one(connection, """
                SELECT RequestID AS id, FamilyUserID AS familyId, ElderlyID AS elderlyId, Status AS status,
                       ExpectedAdmissionDate AS starts, ExpectedEndDate AS ends, RoomTypeID AS roomTypeId,
                       RequestedBedID AS bedId, MedicalDocumentPath AS medical
                FROM dbo.AdmissionRequests
                """ + (lock ? " WITH (UPDLOCK, HOLDLOCK)" : "") + " WHERE RequestID = ? AND RequestType = 'ADMISSION'", id);
        if (row.isEmpty() || account.role() == Role.FAMILY && !row.get("familyId").equals(account.id())
                || account.role() == Role.MANAGER && UNVERIFIED.contains(row.get("status"))) {
            throw new java.util.NoSuchElementException();
        }
        return row;
    }

}

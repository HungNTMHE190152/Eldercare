package com.eldercare.repository;

import com.eldercare.dto.AdmissionEnrollment;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static com.eldercare.utils.Jdbc.insert;
import static com.eldercare.utils.Jdbc.one;
import static com.eldercare.utils.Jdbc.rows;
import static com.eldercare.utils.Jdbc.update;

/**
 * SQL for admission requests, elderly profiles, family relationships, rooms, beds, contracts and check-in.
 * Methods that change rows return the number of rows changed so the service can detect concurrent edits.
 */
public final class AdmissionRepository {
    private static final String SUMMARY = """
            SELECT a.RequestID AS id, a.Status AS status, e.FullName AS elderly,
                   a.ExpectedAdmissionDate AS starts, a.ExpectedEndDate AS ends, u.FullName AS family,
                   CONCAT(CASE t.RoomType WHEN 'SINGLE' THEN N'Phòng đơn' WHEN 'DOUBLE' THEN N'Phòng đôi' ELSE t.RoomType END, N' · ', CASE t.Quality WHEN 'STANDARD' THEN N'Tiêu chuẩn' WHEN 'PREMIUM' THEN N'Cao cấp' ELSE t.Quality END) AS roomType
            FROM dbo.AdmissionRequests a
            JOIN dbo.ElderlyProfiles e ON e.ElderlyID = a.ElderlyID
            JOIN dbo.Users u ON u.UserID = a.FamilyUserID
            JOIN dbo.RoomTypes t ON t.RoomTypeID = a.RoomTypeID
            WHERE a.RequestType = 'ADMISSION'
            """;
    private static final String NEWEST_FIRST = " ORDER BY a.RequestID DESC";

    // ---- Lists ----

    public List<Map<String, Object>> listByFamily(Connection connection, int family) throws SQLException {
        return rows(connection, SUMMARY + " AND a.FamilyUserID = ?" + NEWEST_FIRST, family);
    }

    public List<Map<String, Object>> listVerified(Connection connection) throws SQLException {
        return rows(connection, SUMMARY + " AND a.Status NOT IN ('PENDING','NEEDS_DOCUMENTS')" + NEWEST_FIRST);
    }

    public List<Map<String, Object>> listAll(Connection connection) throws SQLException {
        return rows(connection, SUMMARY + NEWEST_FIRST);
    }

    public List<Map<String, Object>> roomTypes(Connection connection) throws SQLException {
        return rows(connection, """
                SELECT RoomTypeID AS id, CONCAT(CASE RoomType WHEN 'SINGLE' THEN N'Phòng đơn' WHEN 'DOUBLE' THEN N'Phòng đôi' ELSE RoomType END, N' · ', CASE Quality WHEN 'STANDARD' THEN N'Tiêu chuẩn' WHEN 'PREMIUM' THEN N'Cao cấp' ELSE Quality END) AS label, MonthlyPrice AS price
                FROM dbo.RoomTypes ORDER BY Capacity, MonthlyPrice
                """);
    }

    public List<Map<String, Object>> activeServices(Connection connection) throws SQLException {
        return rows(connection, """
                SELECT ServiceID AS id, ServiceName AS label, MonthlyPrice AS price
                FROM dbo.Services WHERE IsActive = 1 ORDER BY ServiceName
                """);
    }

    public List<Map<String, Object>> notifications(Connection connection, int user) throws SQLException {
        return rows(connection, """
                SELECT TOP (8) Title AS title, Content AS content, CreatedAt AS created
                FROM dbo.Notifications WHERE UserID = ? AND NotificationType = 'ADMISSION'
                ORDER BY NotificationID DESC
                """, user);
    }

    // ---- Rooms and beds ----

    public List<Map<String, Object>> bedInventory(Connection connection) throws SQLException {
        return rows(connection, """
                SELECT l.BuildingName AS building, l.FloorNumber AS floor, r.RoomNumber AS room,
                       b.BedNumber AS bed, CONCAT(CASE t.RoomType WHEN 'SINGLE' THEN N'Phòng đơn' WHEN 'DOUBLE' THEN N'Phòng đôi' ELSE t.RoomType END, N' · ', CASE t.Quality WHEN 'STANDARD' THEN N'Tiêu chuẩn' WHEN 'PREMIUM' THEN N'Cao cấp' ELSE t.Quality END) AS roomType, b.Status AS status
                FROM dbo.Beds b JOIN dbo.Rooms r ON r.RoomID = b.RoomID
                JOIN dbo.FacilityLocations l ON l.FloorID = r.FloorID
                JOIN dbo.RoomTypes t ON t.RoomTypeID = r.RoomTypeID
                ORDER BY l.BuildingName, l.FloorNumber, r.RoomNumber, b.BedNumber
                """);
    }

    /** Capacity of the room type as maxBeds, or an empty map. */
    public Map<String, Object> roomTypeCapacity(Connection connection, int roomType) throws SQLException {
        return one(connection, "SELECT Capacity AS maxBeds FROM dbo.RoomTypes WHERE RoomTypeID = ?", roomType);
    }

    public boolean roomTypeExists(Connection connection, int roomType) throws SQLException {
        return !one(connection, "SELECT RoomTypeID FROM dbo.RoomTypes WHERE RoomTypeID = ?", roomType).isEmpty();
    }

    /** Locks the floor and returns id and status, or an empty map. */
    public Map<String, Object> lockFloor(Connection connection, String building, int floor) throws SQLException {
        return one(connection, """
                SELECT FloorID AS id, Status AS status FROM dbo.FacilityLocations WITH (UPDLOCK, HOLDLOCK)
                WHERE BuildingName = ? AND FloorNumber = ?
                """, building, floor);
    }

    public int insertFloor(Connection connection, String building, int floor) throws SQLException {
        return insert(connection, """
                INSERT INTO dbo.FacilityLocations (BuildingName, FloorNumber)
                OUTPUT inserted.FloorID VALUES (?, ?)
                """, building, floor);
    }

    /** Locks the room and returns id, type and status, or an empty map. */
    public Map<String, Object> lockRoom(Connection connection, int floorId, String room) throws SQLException {
        return one(connection, """
                SELECT RoomID AS id, RoomTypeID AS type, Status AS status FROM dbo.Rooms WITH (UPDLOCK, HOLDLOCK)
                WHERE FloorID = ? AND RoomNumber = ?
                """, floorId, room);
    }

    public int insertRoom(Connection connection, int floorId, String room, int roomType) throws SQLException {
        return insert(connection, """
                INSERT INTO dbo.Rooms (FloorID, RoomNumber, RoomTypeID)
                OUTPUT inserted.RoomID VALUES (?, ?, ?)
                """, floorId, room, roomType);
    }

    public int countBeds(Connection connection, int roomId) throws SQLException {
        return (Integer) one(connection, "SELECT COUNT(*) AS beds FROM dbo.Beds WHERE RoomID = ?", roomId).get("beds");
    }

    public boolean bedExists(Connection connection, int roomId, String bed) throws SQLException {
        return !one(connection, "SELECT BedID FROM dbo.Beds WHERE RoomID = ? AND BedNumber = ?", roomId, bed).isEmpty();
    }

    public void insertBed(Connection connection, int roomId, String bed) throws SQLException {
        update(connection, "INSERT INTO dbo.Beds (RoomID, BedNumber) VALUES (?, ?)", roomId, bed);
    }

    /** Free beds of the room type that no stay is holding. */
    public List<Map<String, Object>> availableBeds(Connection connection, Object roomTypeId) throws SQLException {
        return rows(connection, """
                SELECT b.BedID AS id, CONCAT(l.BuildingName, N' · Tầng ', l.FloorNumber,
                       N' · Phòng ', r.RoomNumber, N' · Giường ', b.BedNumber) AS label
                FROM dbo.Beds b JOIN dbo.Rooms r ON r.RoomID = b.RoomID
                JOIN dbo.FacilityLocations l ON l.FloorID = r.FloorID
                WHERE r.RoomTypeID = ? AND r.Status = 'AVAILABLE' AND l.Status = 'ACTIVE'
                  AND b.Status = 'AVAILABLE' AND NOT EXISTS (
                      SELECT 1 FROM dbo.ResidencyRecords rr WHERE rr.BedID = b.BedID
                      AND rr.Status IN ('RESERVED','ACTIVE','OCCUPIED'))
                ORDER BY l.BuildingName, l.FloorNumber, r.RoomNumber, b.BedNumber
                """, roomTypeId);
    }

    /** Marks the bed RESERVED if it is still free and of the right room type. Returns rows changed. */
    public int reserveBed(Connection connection, int bed, Object roomTypeId) throws SQLException {
        return update(connection, """
                UPDATE b SET Status = 'RESERVED'
                FROM dbo.Beds b JOIN dbo.Rooms r ON r.RoomID = b.RoomID
                JOIN dbo.FacilityLocations l ON l.FloorID = r.FloorID
                WHERE b.BedID = ? AND b.Status = 'AVAILABLE' AND r.Status = 'AVAILABLE'
                  AND l.Status = 'ACTIVE' AND r.RoomTypeID = ?
                  AND NOT EXISTS (SELECT 1 FROM dbo.ResidencyRecords rr WHERE rr.BedID = b.BedID
                                  AND rr.Status IN ('RESERVED','ACTIVE','OCCUPIED'))
                """, bed, roomTypeId);
    }

    public int occupyBed(Connection connection, Object bedId) throws SQLException {
        return update(connection, "UPDATE dbo.Beds SET Status = 'OCCUPIED' WHERE BedID = ? AND Status = 'RESERVED'", bedId);
    }

    // ---- One request ----

    /** Key columns of a request, optionally locked until commit. Empty map when it does not exist. */
    public Map<String, Object> findRequest(Connection connection, int id, boolean lock) throws SQLException {
        return one(connection, """
                SELECT RequestID AS id, FamilyUserID AS familyId, ElderlyID AS elderlyId, Status AS status,
                       ExpectedAdmissionDate AS starts, ExpectedEndDate AS ends, RoomTypeID AS roomTypeId,
                       RequestedBedID AS bedId, MedicalDocumentPath AS medical
                FROM dbo.AdmissionRequests
                """ + (lock ? " WITH (UPDLOCK, HOLDLOCK)" : "") + " WHERE RequestID = ? AND RequestType = 'ADMISSION'", id);
    }

    /** Elderly person, family member, room type and reserved bed of a request. */
    public Map<String, Object> details(Connection connection, int id) throws SQLException {
        return one(connection, """
                SELECT e.FullName AS elderly, e.DateOfBirth AS birth, e.Gender AS gender, e.Address AS address,
                       e.MedicalHistory AS history, e.Allergies AS allergies, a.CareRequirements AS care,
                       a.ReviewNote AS reviewNote, f.RelationshipType AS relationship,
                       f.RepresentativeAuthority AS authority, f.VerificationDocumentPath AS proof,
                       a.MedicalDocumentPath AS medical, u.FullName AS family, u.Email AS email, u.Phone AS phone,
                       CONCAT(CASE t.RoomType WHEN 'SINGLE' THEN N'Phòng đơn' WHEN 'DOUBLE' THEN N'Phòng đôi' ELSE t.RoomType END, N' · ', CASE t.Quality WHEN 'STANDARD' THEN N'Tiêu chuẩn' WHEN 'PREMIUM' THEN N'Cao cấp' ELSE t.Quality END) AS roomType, b.BedNumber AS bed, r.RoomNumber AS room,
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
    }

    public List<Map<String, Object>> requestServices(Connection connection, int id) throws SQLException {
        return rows(connection, """
                SELECT s.ServiceName AS label, rs.AgreedMonthlyPrice AS price
                FROM dbo.RequestServices rs JOIN dbo.Services s ON s.ServiceID = rs.ServiceID
                WHERE rs.RequestID = ? ORDER BY s.ServiceName
                """, id);
    }

    public Map<String, Object> latestContract(Connection connection, int id) throws SQLException {
        return one(connection, """
                SELECT TOP (1) ContractCode AS code, RoomFee AS roomFee, CareFee AS careFee,
                       Terms AS terms, ApprovalNote AS note, ConfirmedAt AS confirmedAt
                FROM dbo.Contracts WHERE RequestID = ? ORDER BY ContractID DESC
                """, id);
    }

    public Map<String, Object> initialExamination(Connection connection, Object elderlyId) throws SQLException {
        return one(connection, """
                SELECT TOP (1) ScheduledAt AS at FROM dbo.MedicalRecords
                WHERE ElderlyID = ? AND ExaminationType = 'INITIAL' AND Status <> 'CANCELLED' ORDER BY MedicalRecordID DESC
                """, elderlyId);
    }

    // ---- New request ----

    public int insertElderly(Connection connection, AdmissionEnrollment form) throws SQLException {
        return insert(connection, """
                INSERT INTO dbo.ElderlyProfiles (FullName, DateOfBirth, Gender, Address, MedicalHistory, Allergies)
                OUTPUT inserted.ElderlyID VALUES (?, ?, ?, ?, ?, ?)
                """, form.name(), form.birth(), form.gender(), form.address(), form.history(), form.allergies());
    }

    public void insertFamilyRelationship(Connection connection, int family, int elderly, AdmissionEnrollment form)
            throws SQLException {
        update(connection, """
                INSERT INTO dbo.FamilyRelationships (FamilyUserID, ElderlyID, RelationshipType, IsPrimaryContact,
                    VerificationDocumentPath, RepresentativeAuthority) VALUES (?, ?, ?, 1, ?, ?)
                """, family, elderly, form.relationship(), form.proof(), form.authority());
    }

    public int insertRequest(Connection connection, int elderly, int family, AdmissionEnrollment form) throws SQLException {
        return insert(connection, """
                INSERT INTO dbo.AdmissionRequests (ElderlyID, FamilyUserID, ExpectedAdmissionDate, ExpectedEndDate,
                    CareRequirements, RoomTypeID, RegisteredBy, MedicalDocumentPath)
                OUTPUT inserted.RequestID VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, elderly, family, form.starts(), form.ends(), form.care(), form.roomType(), family, form.medical());
    }

    /** Adds an active service at its current price. Returns rows inserted (0 if the service is inactive). */
    public int insertRequestService(Connection connection, int id, int service) throws SQLException {
        return update(connection, """
                INSERT INTO dbo.RequestServices (RequestID, ServiceID, AgreedMonthlyPrice)
                SELECT ?, ServiceID, MonthlyPrice FROM dbo.Services WHERE ServiceID = ? AND IsActive = 1
                """, id, service);
    }

    // ---- Verification and review ----

    public Object verificationDocument(Connection connection, int family, int elderly) throws SQLException {
        return one(connection, """
                SELECT VerificationDocumentPath AS proof FROM dbo.FamilyRelationships
                WHERE FamilyUserID = ? AND ElderlyID = ?
                """, family, elderly).get("proof");
    }

    public void replaceVerificationDocument(Connection connection, int family, int elderly, String proof)
            throws SQLException {
        update(connection, """
                UPDATE dbo.FamilyRelationships SET VerificationStatus = 'PENDING', VerificationDocumentPath = ?
                WHERE FamilyUserID = ? AND ElderlyID = ?
                """, proof, family, elderly);
    }

    public void setMedicalDocument(Connection connection, int id, String medical) throws SQLException {
        update(connection, "UPDATE dbo.AdmissionRequests SET MedicalDocumentPath = ? WHERE RequestID = ?", medical, id);
    }

    public void setReviewNote(Connection connection, int id, String note) throws SQLException {
        update(connection, "UPDATE dbo.AdmissionRequests SET ReviewNote = ? WHERE RequestID = ?", note, id);
    }

    public void setVerification(Connection connection, int family, int elderly, String status, int staff)
            throws SQLException {
        update(connection, """
                UPDATE dbo.FamilyRelationships SET VerificationStatus = ?, VerifiedBy = ?, VerifiedAt = SYSDATETIME()
                WHERE FamilyUserID = ? AND ElderlyID = ?
                """, status, staff, family, elderly);
    }

    public void recordReview(Connection connection, int id, int manager, String note) throws SQLException {
        update(connection, """
                UPDATE dbo.AdmissionRequests SET ReviewedBy = ?, ReviewedAt = GETDATE(), ReviewNote = ? WHERE RequestID = ?
                """, manager, note, id);
    }

    public int setStatus(Connection connection, int id, String status) throws SQLException {
        return update(connection, "UPDATE dbo.AdmissionRequests SET Status = ? WHERE RequestID = ?", status, id);
    }

    // ---- Stay ----

    public void insertReservedStay(Connection connection, Object elderly, int id, int bed, int staff,
                                   Object starts, Object ends) throws SQLException {
        update(connection, """
                INSERT INTO dbo.ResidencyRecords (ElderlyID, RequestID, BedID, AssignedBy, StartDate, PlannedEndDate)
                VALUES (?, ?, ?, ?, ?, ?)
                """, elderly, id, bed, staff, starts, ends);
    }

    public void setRequestedBed(Connection connection, int id, int bed) throws SQLException {
        update(connection, "UPDATE dbo.AdmissionRequests SET RequestedBedID = ? WHERE RequestID = ?", bed, id);
    }

    public int activateStay(Connection connection, int id, LocalDateTime checkedIn) throws SQLException {
        return update(connection, """
                UPDATE dbo.ResidencyRecords SET Status = 'ACTIVE', CheckedInAt = ?, StartDate = ?
                WHERE RequestID = ? AND Status = 'RESERVED'
                """, checkedIn, checkedIn, id);
    }

    public void activateElderly(Connection connection, Object elderlyId) throws SQLException {
        update(connection, "UPDATE dbo.ElderlyProfiles SET Status = 'ACTIVE' WHERE ElderlyID = ?", elderlyId);
    }

    public Object elderlyName(Connection connection, Object elderlyId) throws SQLException {
        return one(connection, "SELECT FullName AS name FROM dbo.ElderlyProfiles WHERE ElderlyID = ?", elderlyId).get("name");
    }

    /** Sends an examination notification to every active manager. */
    public void notifyManagers(Connection connection, String title, String content) throws SQLException {
        update(connection, """
                INSERT INTO dbo.Notifications (UserID, Title, Content, NotificationType)
                SELECT u.UserID, ?, ?, 'EXAMINATION' FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID = u.RoleID
                WHERE r.RoleName = 'Manager' AND u.Status = 'ACTIVE'
                """, title, content);
    }

    // ---- Contract ----

    /** Puts a returned contract back for approval with new terms. Returns rows changed. */
    public int resubmitContract(Connection connection, int id, String terms) throws SQLException {
        return update(connection, """
                UPDATE dbo.Contracts SET Terms = ?, Status = 'PENDING_APPROVAL', ApprovalNote = NULL,
                    ApprovedBy = NULL, ApprovedAt = NULL WHERE RequestID = ? AND Status = 'CHANGES_REQUIRED'
                """, terms, id);
    }

    /** Creates a contract from the request's room price and agreed services. Returns rows inserted. */
    public int insertContract(Connection connection, int id, int staff, String code, String terms) throws SQLException {
        return update(connection, """
                INSERT INTO dbo.Contracts (RequestID, CreatedBy, ContractCode, StartDate, EndDate, RoomFee, CareFee,
                    Terms, Status, ResidencyID)
                SELECT a.RequestID, ?, ?, a.ExpectedAdmissionDate, a.ExpectedEndDate, t.MonthlyPrice,
                    COALESCE((SELECT SUM(rs.AgreedMonthlyPrice) FROM dbo.RequestServices rs WHERE rs.RequestID = a.RequestID), 0),
                    ?, 'PENDING_APPROVAL', rr.ResidencyID
                FROM dbo.AdmissionRequests a JOIN dbo.RoomTypes t ON t.RoomTypeID = a.RoomTypeID
                JOIN dbo.ResidencyRecords rr ON rr.RequestID = a.RequestID AND rr.Status = 'RESERVED'
                WHERE a.RequestID = ?
                """, staff, code, terms, id);
    }

    public int reviewContract(Connection connection, int id, String status, Integer approver,
                              LocalDateTime approvedAt, String note) throws SQLException {
        return update(connection, """
                UPDATE dbo.Contracts SET Status = ?, ApprovedBy = ?, ApprovedAt = ?, ApprovalNote = ?
                WHERE RequestID = ? AND Status = 'PENDING_APPROVAL'
                """, status, approver, approvedAt, note, id);
    }

    public int confirmContract(Connection connection, int id) throws SQLException {
        return update(connection, """
                UPDATE dbo.Contracts SET Status = 'CONFIRMED', ConfirmedAt = GETDATE()
                WHERE RequestID = ? AND Status = 'APPROVED'
                """, id);
    }

    // ---- Notifications ----

    public void insertNotification(Connection connection, int user, String title, String content) throws SQLException {
        update(connection, """
                INSERT INTO dbo.Notifications (UserID, Title, Content, NotificationType) VALUES (?, ?, ?, 'ADMISSION')
                """, user, title, content);
    }
}

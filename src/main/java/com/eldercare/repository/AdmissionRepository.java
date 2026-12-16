package com.eldercare.repository;

import com.eldercare.dto.AdmissionEnrollment;
import com.eldercare.utils.DataProtection;
import com.eldercare.utils.MedicalFormParser;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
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
            SELECT a.RequestID AS id, a.Status AS status, e.FullName AS elderly, e.CitizenId AS elderlyCccd,
                   a.ExpectedAdmissionDate AS starts, a.ExpectedEndDate AS ends, u.FullName AS family,
                   COALESCE(f.FamilyCitizenId, u.CitizenId) AS familyCccd,
                   CONCAT(t.RoomType, ' / ', t.Quality) AS roomType, t.DisplayName AS roomTypeName,
                   rr.Status AS stayStatus, rr.ReservedUntil AS reservedUntil,
                   COALESCE(tr.pendingTransfers, 0) AS pendingTransfers
            FROM dbo.AdmissionRequests a
            JOIN dbo.ElderlyProfiles e ON e.ElderlyID = a.ElderlyID
            JOIN dbo.Users u ON u.UserID = a.FamilyUserID
            LEFT JOIN dbo.FamilyRelationships f ON f.ElderlyID = a.ElderlyID AND f.FamilyUserID = a.FamilyUserID
            JOIN dbo.RoomTypes t ON t.RoomTypeID = a.RoomTypeID
            OUTER APPLY (
                SELECT TOP (1) Status, ReservedUntil FROM dbo.ResidencyRecords
                WHERE RequestID = a.RequestID ORDER BY ResidencyID DESC
            ) rr
            OUTER APPLY (
                SELECT COUNT(*) AS pendingTransfers FROM dbo.AdmissionRequests tq
                WHERE tq.OriginalRequestID = a.RequestID AND tq.RequestType = 'TRANSFER' AND tq.Status = 'PENDING'
            ) tr
            WHERE a.RequestType = 'ADMISSION'
            """;
    private static final String NEWEST_FIRST = " ORDER BY a.RequestID DESC";

    // ---- Lists ----

    public List<Map<String, Object>> listByFamily(Connection connection, int family) throws SQLException {
        return rows(connection, SUMMARY + " AND a.FamilyUserID = ?" + NEWEST_FIRST, family);
    }

    public List<Map<String, Object>> listByElderlyUser(Connection connection, int userId) throws SQLException {
        return rows(connection, SUMMARY + " AND e.UserID = ?" + NEWEST_FIRST, userId);
    }

    public List<Map<String, Object>> listVerified(Connection connection) throws SQLException {
        return rows(connection, SUMMARY + " AND a.Status NOT IN ('PENDING','NEEDS_DOCUMENTS')" + NEWEST_FIRST);
    }

    public List<Map<String, Object>> listAll(Connection connection) throws SQLException {
        return rows(connection, SUMMARY + NEWEST_FIRST);
    }

    public List<Map<String, Object>> roomTypes(Connection connection) throws SQLException {
        return rows(connection, """
                SELECT t.RoomTypeID AS id, t.RoomType AS code, t.Quality AS quality,
                       CONCAT(t.RoomType, ' / ', t.Quality) AS label,
                       t.DisplayName AS displayName, t.SuggestedBeds AS suggestedBeds,
                       t.Description AS description, t.Capacity AS capacity, t.MonthlyPrice AS price,
                       (SELECT COUNT(*) FROM dbo.Rooms r JOIN dbo.FacilityLocations l ON l.FloorID = r.FloorID
                        WHERE r.RoomTypeID = t.RoomTypeID AND l.Status = 'ACTIVE' AND r.Status <> 'INACTIVE') AS roomCount,
                       (SELECT COUNT(*) FROM dbo.Beds b JOIN dbo.Rooms r ON r.RoomID = b.RoomID
                        JOIN dbo.FacilityLocations l ON l.FloorID = r.FloorID
                        WHERE r.RoomTypeID = t.RoomTypeID AND r.Status = 'AVAILABLE' AND l.Status = 'ACTIVE'
                          AND b.Status = 'AVAILABLE'
                          AND NOT EXISTS (SELECT 1 FROM dbo.ResidencyRecords rr WHERE rr.BedID = b.BedID
                                          AND rr.Status IN ('RESERVED','ACTIVE','OCCUPIED'))) AS availableBeds,
                       (SELECT COUNT(*) FROM dbo.Beds b JOIN dbo.Rooms r ON r.RoomID = b.RoomID
                        JOIN dbo.FacilityLocations l ON l.FloorID = r.FloorID
                        WHERE r.RoomTypeID = t.RoomTypeID AND l.Status = 'ACTIVE') AS totalBeds
                FROM dbo.RoomTypes t
                ORDER BY CASE UPPER(t.Quality) WHEN 'STANDARD' THEN 1 WHEN 'DELUXE' THEN 2 WHEN 'LUXURY' THEN 3 ELSE 4 END,
                         t.Capacity ASC, t.MonthlyPrice DESC
                """);
    }

    public Object earliestPlannedEndDate(Connection connection, Object roomTypeId) throws SQLException {
        return one(connection, """
                SELECT MIN(rr.PlannedEndDate) AS nextFree
                FROM dbo.ResidencyRecords rr
                JOIN dbo.Beds b ON b.BedID = rr.BedID
                JOIN dbo.Rooms r ON r.RoomID = b.RoomID
                WHERE r.RoomTypeID = ? AND rr.Status IN ('RESERVED','ACTIVE','OCCUPIED')
                """, roomTypeId).get("nextFree");
    }

    public List<Map<String, Object>> activeServices(Connection connection) throws SQLException {
        return rows(connection, """
                SELECT ServiceID AS id, ServiceName AS label, Description AS description, MonthlyPrice AS price
                FROM dbo.Services WHERE IsActive = 1 ORDER BY ServiceID
                """);
    }

    public List<Map<String, Object>> notifications(Connection connection, int user) throws SQLException {
        return rows(connection, """
                SELECT TOP (15) NotificationID AS id, Title AS title, Content AS content,
                       IsRead AS isRead, CreatedAt AS created
                FROM dbo.Notifications WHERE UserID = ? AND NotificationType = 'ADMISSION'
                ORDER BY NotificationID DESC
                """, user);
    }

    public int unreadNotificationCount(Connection connection, int user) throws SQLException {
        var row = one(connection, """
                SELECT COUNT(*) AS cnt FROM dbo.Notifications
                WHERE UserID = ? AND NotificationType = 'ADMISSION' AND IsRead = 0
                """, user);
        return row.get("cnt") instanceof Number n ? n.intValue() : 0;
    }

    public void markAllNotificationsRead(Connection connection, int user) throws SQLException {
        update(connection, """
                UPDATE dbo.Notifications SET IsRead = 1
                WHERE UserID = ? AND NotificationType = 'ADMISSION' AND IsRead = 0
                """, user);
    }

    // ---- Rooms and beds ----

    public List<Map<String, Object>> bedInventory(Connection connection) throws SQLException {
        return rows(connection, """
                SELECT l.BuildingName AS building, l.FloorNumber AS floor, r.RoomNumber AS room,
                       b.BedNumber AS bed, CONCAT(t.RoomType, ' / ', t.Quality) AS roomType,
                       t.Quality AS quality, t.DisplayName AS roomTypeName, b.Status AS status,
                       occ.requestId AS requestId, occ.occupantName AS occupantName,
                       occ.occupantGender AS occupantGender, occ.plannedEnd AS plannedEnd
                FROM dbo.Beds b JOIN dbo.Rooms r ON r.RoomID = b.RoomID
                JOIN dbo.FacilityLocations l ON l.FloorID = r.FloorID
                JOIN dbo.RoomTypes t ON t.RoomTypeID = r.RoomTypeID
                OUTER APPLY (
                    SELECT TOP (1) rr.RequestID AS requestId, ep.FullName AS occupantName,
                           ep.Gender AS occupantGender, rr.PlannedEndDate AS plannedEnd
                    FROM dbo.ResidencyRecords rr
                    JOIN dbo.ElderlyProfiles ep ON ep.ElderlyID = rr.ElderlyID
                    WHERE rr.BedID = b.BedID AND rr.Status IN ('RESERVED', 'ACTIVE', 'OCCUPIED')
                    ORDER BY rr.ResidencyID DESC
                ) occ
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

    public int updateRoomTypePrice(Connection connection, int roomTypeId, BigDecimal price, String description)
            throws SQLException {
        String desc = description == null ? "" : description.trim();
        return update(connection, """
                UPDATE dbo.RoomTypes
                SET MonthlyPrice = ?,
                    Description = CASE WHEN ? = N'' THEN Description ELSE ? END
                WHERE RoomTypeID = ?
                """, price, desc, desc, roomTypeId);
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

    /** Active/pending requests of this family that can share a room with a new admission (e.g., married couple). */
    public List<Map<String, Object>> familyCompanionCandidates(Connection connection, int familyUserId) throws SQLException {
        return rows(connection, """
                SELECT a.RequestID AS id, e.FullName AS elderly, a.Status AS status,
                       t.RoomTypeID AS roomTypeId,
                       COALESCE(t.DisplayName, CONCAT(t.RoomType, ' / ', t.Quality)) AS roomTypeName,
                       l.BuildingName AS building, l.FloorNumber AS floor, r.RoomNumber AS room, b.BedNumber AS bed
                FROM dbo.AdmissionRequests a
                JOIN dbo.ElderlyProfiles e ON e.ElderlyID = a.ElderlyID
                JOIN dbo.RoomTypes t ON t.RoomTypeID = a.RoomTypeID
                LEFT JOIN dbo.Beds b ON b.BedID = a.RequestedBedID
                LEFT JOIN dbo.Rooms r ON r.RoomID = b.RoomID
                LEFT JOIN dbo.FacilityLocations l ON l.FloorID = r.FloorID
                OUTER APPLY (
                    SELECT TOP (1) Status FROM dbo.ResidencyRecords
                    WHERE RequestID = a.RequestID ORDER BY ResidencyID DESC
                ) rr
                WHERE a.RequestType = 'ADMISSION' AND a.FamilyUserID = ?
                  AND a.Status NOT IN ('REJECTED', 'CANCELLED')
                  AND COALESCE(rr.Status, '') <> 'COMPLETED'
                ORDER BY a.RequestID DESC
                """, familyUserId);
    }

    public boolean isValidCompanionRequest(Connection connection, int familyUserId, int companionId) throws SQLException {
        return !one(connection, """
                SELECT a.RequestID AS id
                FROM dbo.AdmissionRequests a
                OUTER APPLY (
                    SELECT TOP (1) Status FROM dbo.ResidencyRecords
                    WHERE RequestID = a.RequestID ORDER BY ResidencyID DESC
                ) rr
                WHERE a.RequestID = ? AND a.FamilyUserID = ? AND a.RequestType = 'ADMISSION'
                  AND a.Status NOT IN ('REJECTED', 'CANCELLED')
                  AND COALESCE(rr.Status, '') <> 'COMPLETED'
                """, companionId, familyUserId).isEmpty();
    }

    /** Free beds of the room type, excluding mixed-gender stranger rooms and prioritizing companion/family/empty rooms. */
    public List<Map<String, Object>> availableBeds(Connection connection, Object roomTypeId,
                                                   int familyUserId, int currentRequestId,
                                                   Integer companionRequestId, String elderlyGender)
            throws SQLException {
        int compId = companionRequestId == null ? -1 : companionRequestId;
        String gender = elderlyGender == null ? "" : elderlyGender.trim();
        return rows(connection, """
                SELECT b.BedID AS id, r.RoomID AS roomId,
                       l.BuildingName AS building, l.FloorNumber AS floor,
                       r.RoomNumber AS roomNumber, b.BedNumber AS bedNumber,
                       t.Capacity AS roomCapacity,
                       CONCAT(l.BuildingName, N' · Tầng ', l.FloorNumber,
                              N' · Phòng ', r.RoomNumber, N' · Giường ', b.BedNumber) AS label,
                       COALESCE(occ.sameFamily, 0) AS sameFamilyCount,
                       COALESCE(occ.companionMatch, 0) AS isCompanionRoom,
                       COALESCE(occ.otherFamily, 0) AS otherFamilyCount,
                       occ.occupants AS occupants
                FROM dbo.Beds b
                JOIN dbo.Rooms r ON r.RoomID = b.RoomID
                JOIN dbo.RoomTypes t ON t.RoomTypeID = r.RoomTypeID
                JOIN dbo.FacilityLocations l ON l.FloorID = r.FloorID
                OUTER APPLY (
                    SELECT
                        SUM(CASE WHEN ar.FamilyUserID = ? THEN 1 ELSE 0 END) AS sameFamily,
                        SUM(CASE WHEN ar.RequestID = ? OR ar.CompanionRequestID = ? THEN 1 ELSE 0 END) AS companionMatch,
                        SUM(CASE WHEN ar.FamilyUserID <> ? THEN 1 ELSE 0 END) AS otherFamily,
                        SUM(CASE WHEN ar.FamilyUserID <> ? AND ep.Gender IN (N'Nam', N'Nữ')
                                      AND ? IN (N'Nam', N'Nữ') AND ep.Gender <> ? THEN 1 ELSE 0 END) AS genderConflict,
                        STRING_AGG(CONCAT(ep.FullName, N' (', ep.Gender, N')'), N', ') AS occupants
                    FROM dbo.ResidencyRecords rr2
                    JOIN dbo.Beds b2 ON b2.BedID = rr2.BedID
                    JOIN dbo.AdmissionRequests ar ON ar.RequestID = rr2.RequestID
                    JOIN dbo.ElderlyProfiles ep ON ep.ElderlyID = rr2.ElderlyID
                    WHERE b2.RoomID = r.RoomID AND rr2.Status IN ('RESERVED','ACTIVE','OCCUPIED')
                ) occ
                WHERE r.RoomTypeID = ? AND r.Status = 'AVAILABLE' AND l.Status = 'ACTIVE'
                  AND b.Status = 'AVAILABLE'
                  AND COALESCE(occ.genderConflict, 0) = 0
                  AND NOT EXISTS (
                      SELECT 1 FROM dbo.ResidencyRecords rr WHERE rr.BedID = b.BedID
                      AND rr.Status IN ('RESERVED','ACTIVE','OCCUPIED'))
                ORDER BY COALESCE(occ.companionMatch, 0) DESC,
                         COALESCE(occ.sameFamily, 0) DESC,
                         COALESCE(occ.otherFamily, 0) ASC,
                         l.BuildingName, l.FloorNumber, r.RoomNumber, b.BedNumber
                """, familyUserId, compId, currentRequestId, familyUserId, familyUserId, gender, gender, roomTypeId);
    }

    /** True if the room of this bed currently holds a non-family resident of a different binary gender. */
    public boolean hasForeignGenderConflict(Connection connection, int bedId, int familyUserId, String elderlyGender)
            throws SQLException {
        String gender = elderlyGender == null ? "" : elderlyGender.trim();
        if (!"Nam".equals(gender) && !"Nữ".equals(gender)) {
            return false;
        }
        return !one(connection, """
                SELECT TOP (1) rr.ResidencyID AS id
                FROM dbo.Beds target
                JOIN dbo.Beds b2 ON b2.RoomID = target.RoomID
                JOIN dbo.ResidencyRecords rr ON rr.BedID = b2.BedID
                JOIN dbo.AdmissionRequests ar ON ar.RequestID = rr.RequestID
                JOIN dbo.ElderlyProfiles ep ON ep.ElderlyID = rr.ElderlyID
                WHERE target.BedID = ?
                  AND rr.Status IN ('RESERVED','ACTIVE','OCCUPIED')
                  AND ar.FamilyUserID <> ?
                  AND ep.Gender IN (N'Nam', N'Nữ')
                  AND ep.Gender <> ?
                """, bedId, familyUserId, gender).isEmpty();
    }

    /** True if an elderly person with this CCCD already has an open admission or active stay. */
    public boolean hasActiveElderlyCitizenId(Connection connection, String cccd) throws SQLException {
        if (cccd == null || cccd.isBlank()) {
            return false;
        }
        return !one(connection, """
                SELECT TOP (1) a.RequestID AS id
                FROM dbo.AdmissionRequests a
                JOIN dbo.ElderlyProfiles e ON e.ElderlyID = a.ElderlyID
                OUTER APPLY (
                    SELECT TOP (1) Status FROM dbo.ResidencyRecords
                    WHERE RequestID = a.RequestID ORDER BY ResidencyID DESC
                ) rr
                WHERE a.RequestType = 'ADMISSION'
                  AND e.CitizenId = ?
                  AND a.Status NOT IN ('REJECTED', 'CANCELLED')
                  AND COALESCE(rr.Status, '') <> 'COMPLETED'
                """, cccd.trim()).isEmpty();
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

    public String bedLocationLabel(Connection connection, int bedId) throws SQLException {
        return (String) one(connection, """
                SELECT CONCAT(l.BuildingName, N' · Tầng ', l.FloorNumber, N' · Phòng ', r.RoomNumber, N' · Giường ', b.BedNumber) AS label
                FROM dbo.Beds b JOIN dbo.Rooms r ON r.RoomID = b.RoomID
                JOIN dbo.FacilityLocations l ON l.FloorID = r.FloorID
                WHERE b.BedID = ?
                """, bedId).get("label");
    }

    // ---- One request ----

    /** Key columns of a request, optionally locked until commit. Empty map when it does not exist. */
    public Map<String, Object> findRequest(Connection connection, int id, boolean lock) throws SQLException {
        return one(connection, """
                SELECT a.RequestID AS id, a.FamilyUserID AS familyId, a.ElderlyID AS elderlyId, a.Status AS status,
                       a.ExpectedAdmissionDate AS starts, a.ExpectedEndDate AS ends, a.RoomTypeID AS roomTypeId,
                       a.RequestedBedID AS bedId, a.CompanionRequestID AS companionId, a.MedicalDocumentPath AS medical,
                       (SELECT e.UserID FROM dbo.ElderlyProfiles e WHERE e.ElderlyID = a.ElderlyID) AS elderlyUserId
                FROM dbo.AdmissionRequests a
                """ + (lock ? " WITH (UPDLOCK, HOLDLOCK)" : "") + " WHERE a.RequestID = ? AND a.RequestType = 'ADMISSION'", id);
    }

    /** Elderly person, family member, room type, reserved bed and optional co-rooming companion of a request. */
    public Map<String, Object> details(Connection connection, int id) throws SQLException {
        var row = one(connection, """
                SELECT e.FullName AS elderly, e.CitizenId AS elderlyCccd, e.DateOfBirth AS birth, e.Gender AS gender, e.Address AS address,
                       e.MedicalHistory AS history, e.Allergies AS allergies, a.CareRequirements AS care,
                       a.ReviewNote AS reviewNote, a.RequestDate AS requestedAt, a.ReviewedAt AS reviewedAt,
                       rev.FullName AS reviewedByName, f.RelationshipType AS relationship,
                       COALESCE(f.FamilyCitizenId, u.CitizenId) AS familyCccd,
                       f.RepresentativeAuthority AS authority, f.VerificationDocumentPath AS proof,
                       f.VerificationStatus AS verificationStatus, f.VerifiedAt AS verifiedAt,
                       ver.FullName AS verifiedByName, a.MedicalDocumentPath AS medical,
                       u.FullName AS family, u.Email AS email, u.Phone AS phone,
                       CONCAT(t.RoomType,' / ',t.Quality) AS roomType, t.DisplayName AS roomTypeName,
                       t.SuggestedBeds AS suggestedBeds, t.Description AS roomDescription, t.MonthlyPrice AS roomMonthlyPrice,
                       (SELECT COALESCE(SUM(rs.AgreedMonthlyPrice), 0) FROM dbo.RequestServices rs WHERE rs.RequestID = a.RequestID) AS careMonthlyPrice,
                       b.BedNumber AS bed, r.RoomNumber AS room,
                       l.BuildingName AS building, l.FloorNumber AS floor,
                       comp.companionRefId AS companionRefId, comp.companionElderly AS companionElderly,
                       comp.companionLocation AS companionLocation
                FROM dbo.AdmissionRequests a
                JOIN dbo.ElderlyProfiles e ON e.ElderlyID = a.ElderlyID
                JOIN dbo.FamilyRelationships f ON f.ElderlyID = a.ElderlyID AND f.FamilyUserID = a.FamilyUserID
                JOIN dbo.Users u ON u.UserID = a.FamilyUserID
                JOIN dbo.RoomTypes t ON t.RoomTypeID = a.RoomTypeID
                LEFT JOIN dbo.Users ver ON ver.UserID = f.VerifiedBy
                LEFT JOIN dbo.Users rev ON rev.UserID = a.ReviewedBy
                LEFT JOIN dbo.Beds b ON b.BedID = a.RequestedBedID
                LEFT JOIN dbo.Rooms r ON r.RoomID = b.RoomID
                LEFT JOIN dbo.FacilityLocations l ON l.FloorID = r.FloorID
                OUTER APPLY (
                    SELECT TOP (1) ca.RequestID AS companionRefId, ce.FullName AS companionElderly,
                           CASE WHEN cb.BedID IS NOT NULL
                                THEN CONCAT(cl.BuildingName, N' · Tầng ', cl.FloorNumber, N' · Phòng ', cr.RoomNumber, N' · Giường ', cb.BedNumber)
                                ELSE NULL END AS companionLocation
                    FROM dbo.AdmissionRequests ca
                    JOIN dbo.ElderlyProfiles ce ON ce.ElderlyID = ca.ElderlyID
                    LEFT JOIN dbo.Beds cb ON cb.BedID = ca.RequestedBedID
                    LEFT JOIN dbo.Rooms cr ON cr.RoomID = cb.RoomID
                    LEFT JOIN dbo.FacilityLocations cl ON cl.FloorID = cr.FloorID
                    WHERE (ca.RequestID = a.CompanionRequestID OR ca.CompanionRequestID = a.RequestID)
                      AND ca.Status NOT IN ('REJECTED', 'CANCELLED')
                    ORDER BY ca.RequestID DESC
                ) comp
                WHERE a.RequestID = ?
                """, id);
        DataProtection.decryptField(row, "phone");
        return row;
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
                SELECT TOP (1) ContractCode AS code, Status AS contractStatus, StartDate AS startDate,
                       EndDate AS endDate, RoomFee AS roomFee, CareFee AS careFee,
                       Terms AS terms, ApprovalNote AS note, ApprovedAt AS approvedAt, ConfirmedAt AS confirmedAt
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
                INSERT INTO dbo.ElderlyProfiles (UserID, FullName, CitizenId, DateOfBirth, Gender, Address, MedicalHistory, Allergies)
                OUTPUT inserted.ElderlyID
                VALUES (
                    (SELECT TOP (1) u.UserID FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID = u.RoleID
                     WHERE r.RoleName = 'Elderly' AND u.Status = 'ACTIVE' AND u.CitizenId = ?
                     ORDER BY u.UserID DESC),
                    ?, ?, ?, ?, ?, ?, ?
                )
                """, form.elderlyCccd(), form.name(), form.elderlyCccd(), form.birth(), form.gender(),
                form.address(), form.history(), form.allergies());
    }

    public void insertFamilyRelationship(Connection connection, int family, int elderly, AdmissionEnrollment form)
            throws SQLException {
        update(connection, """
                INSERT INTO dbo.FamilyRelationships (FamilyUserID, ElderlyID, RelationshipType, FamilyCitizenId, IsPrimaryContact,
                    VerificationDocumentPath, RepresentativeAuthority) VALUES (?, ?, ?, ?, 1, ?, ?)
                """, family, elderly, form.relationship(), form.familyCccd(), form.proof(), form.authority());
    }

    public String userCitizenId(Connection connection, int userId) throws SQLException {
        Object val = one(connection, "SELECT CitizenId AS cccd FROM dbo.Users WHERE UserID = ?", userId).get("cccd");
        return val instanceof String s ? s : "";
    }

    public void updateUserCitizenId(Connection connection, int userId, String cccd) throws SQLException {
        update(connection, "UPDATE dbo.Users SET CitizenId = ? WHERE UserID = ?", cccd, userId);
    }

    public int insertRequest(Connection connection, int elderly, int family, AdmissionEnrollment form) throws SQLException {
        return insert(connection, """
                INSERT INTO dbo.AdmissionRequests (ElderlyID, FamilyUserID, ExpectedAdmissionDate, ExpectedEndDate,
                    CareRequirements, RoomTypeID, CompanionRequestID, RegisteredBy, MedicalDocumentPath)
                OUTPUT inserted.RequestID VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, elderly, family, form.starts(), form.ends(), form.care(), form.roomType(),
                form.companionRequestId(), family, form.medical());
    }

    /** Adds an active service at its current price. Returns rows inserted (0 if the service is inactive). */
    public int insertRequestService(Connection connection, int id, int service) throws SQLException {
        return update(connection, """
                INSERT INTO dbo.RequestServices (RequestID, ServiceID, AgreedMonthlyPrice)
                SELECT ?, ServiceID, MonthlyPrice FROM dbo.Services WHERE ServiceID = ? AND IsActive = 1
                """, id, service);
    }

    public void insertBaselineHealthRecord(Connection connection, int elderlyId, int importedBy,
                                           MedicalFormParser.Vitals vitals) throws SQLException {
        if (vitals == null || !vitals.hasHealthRecordMetrics()) {
            return;
        }
        update(connection, """
                INSERT INTO dbo.HealthRecords (ElderlyID, ImportedBy, HeartRate, SystolicBP, DiastolicBP,
                    BloodGlucose, MeasuredAt, ImportedAt, SourceFileName)
                VALUES (?, ?, ?, ?, ?, ?, GETDATE(), GETDATE(), N'Giấy khám sức khỏe lúc nhập viện')
                """, elderlyId, importedBy, vitals.heartRate(), vitals.systolicBp(),
                vitals.diastolicBp(), vitals.bloodGlucose());
    }

    public Map<String, Object> findMedicalDocument(Connection connection, int id) throws SQLException {
        return one(connection, """
                SELECT a.RequestID AS id, a.FamilyUserID AS familyId, a.Status AS status,
                       a.MedicalDocumentPath AS medical,
                       (SELECT e.UserID FROM dbo.ElderlyProfiles e WHERE e.ElderlyID = a.ElderlyID) AS elderlyUserId
                FROM dbo.AdmissionRequests a
                WHERE a.RequestID = ? AND a.RequestType = 'ADMISSION'
                """, id);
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
                UPDATE dbo.FamilyRelationships
                SET VerificationStatus = 'PENDING', VerifiedBy = NULL, VerifiedAt = NULL, VerificationDocumentPath = ?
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
                                   Object starts, Object ends, LocalDateTime reservedUntil) throws SQLException {
        update(connection, """
                INSERT INTO dbo.ResidencyRecords (ElderlyID, RequestID, BedID, AssignedBy, StartDate, PlannedEndDate, ReservedUntil)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, elderly, id, bed, staff, starts, ends, reservedUntil);
    }

    public void setRequestedBed(Connection connection, int id, Integer bed) throws SQLException {
        update(connection, "UPDATE dbo.AdmissionRequests SET RequestedBedID = ? WHERE RequestID = ?", bed, id);
    }

    public int activateStay(Connection connection, int id, LocalDateTime checkedIn) throws SQLException {
        return update(connection, """
                UPDATE dbo.ResidencyRecords SET Status = 'ACTIVE', CheckedInAt = ?, StartDate = ?, ReservedUntil = NULL
                WHERE RequestID = ? AND Status = 'RESERVED'
                """, checkedIn, checkedIn, id);
    }

    public Map<String, Object> latestStay(Connection connection, int id) throws SQLException {
        return one(connection, """
                SELECT TOP (1) ResidencyID AS id, BedID AS bedId, Status AS status,
                       ReservedUntil AS reservedUntil, CheckedInAt AS checkedInAt,
                       CheckedOutAt AS checkedOutAt, EndReason AS endReason
                FROM dbo.ResidencyRecords WHERE RequestID = ? ORDER BY ResidencyID DESC
                """, id);
    }

    public Map<String, Object> lockActiveStay(Connection connection, int id) throws SQLException {
        return one(connection, """
                SELECT TOP (1) ResidencyID AS id, BedID AS bedId, CheckedInAt AS checkedInAt, PlannedEndDate AS plannedEnd
                FROM dbo.ResidencyRecords WITH (UPDLOCK, HOLDLOCK)
                WHERE RequestID = ? AND Status = 'ACTIVE' ORDER BY ResidencyID DESC
                """, id);
    }

    // ---- Room transfers ----

    public List<Map<String, Object>> transfersForRequest(Connection connection, int originalRequestId) throws SQLException {
        return rows(connection, """
                SELECT tr.RequestID AS id, tr.Status AS status, tr.RequestDate AS requestedAt,
                       tr.ReviewedAt AS reviewedAt, tr.CareRequirements AS reason, tr.ReviewNote AS reviewNote,
                       tr.RoomTypeID AS targetRoomTypeId,
                       COALESCE(t.DisplayName, CONCAT(t.RoomType, ' / ', t.Quality)) AS targetRoomTypeName,
                       t.MonthlyPrice AS targetMonthlyPrice,
                       reg.FullName AS requestedByName, rev.FullName AS reviewedByName,
                       CASE WHEN b.BedID IS NOT NULL
                            THEN CONCAT(l.BuildingName, N' · Tầng ', l.FloorNumber, N' · Phòng ', r.RoomNumber, N' · Giường ', b.BedNumber)
                            ELSE NULL END AS targetBedLabel
                FROM dbo.AdmissionRequests tr
                JOIN dbo.RoomTypes t ON t.RoomTypeID = tr.RoomTypeID
                JOIN dbo.Users reg ON reg.UserID = tr.RegisteredBy
                LEFT JOIN dbo.Users rev ON rev.UserID = tr.ReviewedBy
                LEFT JOIN dbo.Beds b ON b.BedID = tr.RequestedBedID
                LEFT JOIN dbo.Rooms r ON r.RoomID = b.RoomID
                LEFT JOIN dbo.FacilityLocations l ON l.FloorID = r.FloorID
                WHERE tr.OriginalRequestID = ? AND tr.RequestType = 'TRANSFER'
                ORDER BY tr.RequestID DESC
                """, originalRequestId);
    }

    public Map<String, Object> findOpenTransfer(Connection connection, int originalRequestId, boolean lock)
            throws SQLException {
        return one(connection, """
                SELECT TOP (1) tr.RequestID AS id, tr.RoomTypeID AS roomTypeId, tr.CareRequirements AS reason,
                       tr.Status AS status, tr.RegisteredBy AS requestedById
                FROM dbo.AdmissionRequests tr
                """ + (lock ? " WITH (UPDLOCK, HOLDLOCK)" : "") + """
                WHERE tr.OriginalRequestID = ? AND tr.RequestType = 'TRANSFER' AND tr.Status = 'PENDING'
                ORDER BY tr.RequestID DESC
                """, originalRequestId);
    }

    public int insertTransferRequest(Connection connection, int originalId, Object elderlyId, Object familyId,
                                     int requesterId, int targetRoomTypeId, LocalDate starts, Object ends, String reason)
            throws SQLException {
        return insert(connection, """
                INSERT INTO dbo.AdmissionRequests (ElderlyID, FamilyUserID, ExpectedAdmissionDate, ExpectedEndDate,
                    CareRequirements, RoomTypeID, RegisteredBy, RequestType, OriginalRequestID)
                OUTPUT inserted.RequestID
                VALUES (?, ?, ?, ?, ?, ?, ?, 'TRANSFER', ?)
                """, elderlyId, familyId, starts, ends, reason, targetRoomTypeId, requesterId, originalId);
    }

    public int occupyBedForTransfer(Connection connection, int bedId, Object roomTypeId) throws SQLException {
        return update(connection, """
                UPDATE b SET Status = 'OCCUPIED'
                FROM dbo.Beds b JOIN dbo.Rooms r ON r.RoomID = b.RoomID
                JOIN dbo.FacilityLocations l ON l.FloorID = r.FloorID
                WHERE b.BedID = ? AND b.Status = 'AVAILABLE' AND r.Status = 'AVAILABLE'
                  AND l.Status = 'ACTIVE' AND r.RoomTypeID = ?
                  AND NOT EXISTS (SELECT 1 FROM dbo.ResidencyRecords rr WHERE rr.BedID = b.BedID
                                  AND rr.Status IN ('RESERVED','ACTIVE','OCCUPIED'))
                """, bedId, roomTypeId);
    }

    public int closeStayForTransfer(Connection connection, Object residencyId, LocalDateTime now, String reason)
            throws SQLException {
        return update(connection, """
                UPDATE dbo.ResidencyRecords
                SET Status = 'COMPLETED',
                    EndDate = CASE WHEN ? >= StartDate THEN ? ELSE StartDate END,
                    EndReason = ?
                WHERE ResidencyID = ? AND Status = 'ACTIVE'
                """, now, now, reason, residencyId);
    }

    public void insertActiveStayAfterTransfer(Connection connection, Object elderlyId, int originalId, int bedId,
                                            int staffId, LocalDateTime now, Object plannedEnd, Object checkedInAt)
            throws SQLException {
        update(connection, """
                INSERT INTO dbo.ResidencyRecords (ElderlyID, RequestID, BedID, AssignedBy, StartDate, PlannedEndDate,
                    Status, CheckedInAt)
                VALUES (?, ?, ?, ?, ?, ?, 'ACTIVE', ?)
                """, elderlyId, originalId, bedId, staffId, now, plannedEnd, checkedInAt != null ? checkedInAt : now);
    }

    public void updateRequestRoomAndBed(Connection connection, int originalId, Object roomTypeId, int bedId)
            throws SQLException {
        update(connection, "UPDATE dbo.AdmissionRequests SET RoomTypeID = ?, RequestedBedID = ? WHERE RequestID = ?",
                roomTypeId, bedId, originalId);
    }

    public void updateActiveContractRoomFee(Connection connection, int originalId, Object roomTypeId) throws SQLException {
        update(connection, """
                UPDATE c SET c.RoomFee = t.MonthlyPrice
                FROM dbo.Contracts c JOIN dbo.RoomTypes t ON t.RoomTypeID = ?
                WHERE c.RequestID = ? AND c.Status = 'CONFIRMED'
                """, roomTypeId, originalId);
    }

    public int completeTransferRequest(Connection connection, Object transferId, String status, int staffId,
                                       Integer bedId, String note) throws SQLException {
        return update(connection, """
                UPDATE dbo.AdmissionRequests
                SET Status = ?, ReviewedBy = ?, ReviewedAt = GETDATE(), RequestedBedID = ?, ReviewNote = ?
                WHERE RequestID = ? AND RequestType = 'TRANSFER' AND Status = 'PENDING'
                """, status, staffId, bedId, note, transferId);
    }

    public int completeStay(Connection connection, Object residencyId, LocalDateTime now, String reason) throws SQLException {
        return update(connection, """
                UPDATE dbo.ResidencyRecords
                SET Status = 'COMPLETED', CheckedOutAt = ?,
                    EndDate = CASE WHEN ? >= StartDate THEN ? ELSE StartDate END,
                    EndReason = ?
                WHERE ResidencyID = ? AND Status = 'ACTIVE'
                """, now, now, now, reason, residencyId);
    }

    public void cancelReservedStay(Connection connection, int id, String reason) throws SQLException {
        update(connection, """
                UPDATE dbo.ResidencyRecords SET Status = 'CANCELLED', EndReason = ?
                WHERE RequestID = ? AND Status = 'RESERVED'
                """, reason, id);
    }

    public void releaseBed(Connection connection, Object bedId, String expectedStatus) throws SQLException {
        if (bedId == null) {
            return;
        }
        update(connection, "UPDATE dbo.Beds SET Status = 'AVAILABLE' WHERE BedID = ? AND Status = ?", bedId, expectedStatus);
    }

    public void activateElderly(Connection connection, Object elderlyId) throws SQLException {
        setElderlyStatus(connection, elderlyId, "ACTIVE");
    }

    public void setElderlyStatus(Connection connection, Object elderlyId, String status) throws SQLException {
        update(connection, "UPDATE dbo.ElderlyProfiles SET Status = ? WHERE ElderlyID = ?", status, elderlyId);
    }

    public void cancelContracts(Connection connection, int id) throws SQLException {
        update(connection, "UPDATE dbo.Contracts SET Status = 'CANCELLED' WHERE RequestID = ? AND Status <> 'CANCELLED'", id);
    }

    public void completeContracts(Connection connection, int id) throws SQLException {
        update(connection, "UPDATE dbo.Contracts SET Status = 'COMPLETED' WHERE RequestID = ? AND Status = 'CONFIRMED'", id);
    }

    public void cancelUnpaidInvoices(Connection connection, int id) throws SQLException {
        update(connection, """
                UPDATE i SET Status = 'CANCELLED'
                FROM dbo.Invoices i JOIN dbo.Contracts c ON c.ContractID = i.ContractID
                WHERE c.RequestID = ? AND i.Status IN ('UNPAID', 'OVERDUE')
                """, id);
    }

    public Object elderlyName(Connection connection, Object elderlyId) throws SQLException {
        return one(connection, "SELECT FullName AS name FROM dbo.ElderlyProfiles WHERE ElderlyID = ?", elderlyId).get("name");
    }

    public String elderlyGender(Connection connection, Object elderlyId) throws SQLException {
        Object g = one(connection, "SELECT Gender AS gender FROM dbo.ElderlyProfiles WHERE ElderlyID = ?", elderlyId).get("gender");
        return g instanceof String s ? s : "";
    }

    /** Sends an examination notification to every active manager. */
    /** Managers book the initial exam, so they are told a new resident needs one. */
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

    public void notifyStaffRole(Connection connection, String roleName, String position, String title, String content)
            throws SQLException {
        if (position == null) {
            update(connection, """
                    INSERT INTO dbo.Notifications (UserID, Title, Content, NotificationType)
                    SELECT u.UserID, ?, ?, 'ADMISSION'
                    FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID = u.RoleID
                    WHERE u.Status = 'ACTIVE' AND r.RoleName = ?
                    """, title, content, roleName);
        } else if ("Receptionist".equals(position)) {
            update(connection, """
                    INSERT INTO dbo.Notifications (UserID, Title, Content, NotificationType)
                    SELECT u.UserID, ?, ?, 'ADMISSION'
                    FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID = u.RoleID
                    WHERE u.Status = 'ACTIVE' AND r.RoleName = ?
                      AND (u.Position IS NULL OR u.Position = 'Receptionist')
                    """, title, content, roleName);
        } else {
            update(connection, """
                    INSERT INTO dbo.Notifications (UserID, Title, Content, NotificationType)
                    SELECT u.UserID, ?, ?, 'ADMISSION'
                    FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID = u.RoleID
                    WHERE u.Status = 'ACTIVE' AND r.RoleName = ? AND u.Position = ?
                    """, title, content, roleName, position);
        }
    }
}

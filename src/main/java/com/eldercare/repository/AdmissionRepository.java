package com.eldercare.repository;

import com.eldercare.dto.AdmissionEnrollment;
import com.eldercare.utils.DataProtection;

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
                SELECT TOP (1) rs.Status, CASE WHEN EXISTS (
                    SELECT 1 FROM dbo.Contracts ct JOIN dbo.Invoices i ON ct.ContractID=i.ContractID
                    WHERE ct.ResidencyID=rs.ResidencyID AND i.InvoiceKind='INITIAL' AND i.Status='PAID'
                ) THEN NULL ELSE rs.ReservedUntil END AS ReservedUntil FROM dbo.ResidencyRecords rs
                WHERE rs.RequestID = a.RequestID ORDER BY rs.ResidencyID DESC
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
                                          AND rr.Status IN ('RESERVED','ACTIVE','OCCUPIED'))
                          AND NOT EXISTS (SELECT 1 FROM dbo.Notifications issue
                                          CROSS APPLY (SELECT CASE WHEN ISJSON(issue.Content)=1 THEN issue.Content ELSE N'{}' END AS safeContent) safe
                                          WHERE issue.NotificationType='EQUIPMENT_ISSUE'
                                            AND JSON_VALUE(safe.safeContent,'$.resourceType')='BED'
                                            AND TRY_CONVERT(int,JSON_VALUE(safe.safeContent,'$.resourceId'))=b.BedID
                                            AND JSON_VALUE(safe.safeContent,'$.issueStatus') IN ('PENDING','IN_PROGRESS','WAITING_INSPECTION'))) AS availableBeds,
                       (SELECT COUNT(*) FROM dbo.Beds b JOIN dbo.Rooms r ON r.RoomID = b.RoomID
                        JOIN dbo.FacilityLocations l ON l.FloorID = r.FloorID
                        WHERE r.RoomTypeID = t.RoomTypeID AND l.Status = 'ACTIVE'
                          AND r.Status <> 'INACTIVE' AND b.Status <> 'INACTIVE') AS totalBeds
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
                SELECT r.RoomID AS roomId, b.BedID AS bedId,
                       l.BuildingName AS building, l.FloorNumber AS floor, r.RoomNumber AS room,
                       b.BedNumber AS bed,
                       COALESCE(NULLIF(b.BedCode, N''),
                                UPPER(CONCAT(CASE WHEN l.BuildingName LIKE N'%A%' THEN N'A' WHEN l.BuildingName LIKE N'%B%' THEN N'B' ELSE CONCAT(N'T', l.FloorNumber) END,
                                             N'-', r.RoomNumber, N'-', b.BedNumber))) AS bedCode,
                       CONCAT(t.RoomType, ' / ', t.Quality) AS roomType,
                       t.RoomTypeID AS roomTypeId, t.Quality AS quality, t.DisplayName AS roomTypeName,
                       t.Capacity AS roomCapacity, t.MonthlyPrice AS monthlyPrice, b.Status AS status,
                       CASE WHEN EXISTS (SELECT 1 FROM dbo.Notifications issue
                                         CROSS APPLY (SELECT CASE WHEN ISJSON(issue.Content)=1 THEN issue.Content ELSE N'{}' END AS safeContent) safe
                                         WHERE issue.NotificationType='EQUIPMENT_ISSUE'
                                           AND JSON_VALUE(safe.safeContent,'$.resourceType')='BED'
                                           AND TRY_CONVERT(int,JSON_VALUE(safe.safeContent,'$.resourceId'))=b.BedID
                                           AND JSON_VALUE(safe.safeContent,'$.issueStatus') IN ('PENDING','IN_PROGRESS','WAITING_INSPECTION')) THEN CAST(1 AS bit) ELSE CAST(0 AS bit) END AS maintenanceReported,
                       occ.requestId AS requestId, occ.occupantName AS occupantName,
                       occ.occupantGender AS occupantGender, occ.plannedEnd AS plannedEnd,
                       trHold.transferId AS heldTransferId, trHold.transferAdmissionId AS heldTransferAdmissionId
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
                OUTER APPLY (
                    SELECT TOP (1) tr.RequestID AS transferId, tr.OriginalRequestID AS transferAdmissionId
                    FROM dbo.AdmissionRequests tr
                    WHERE tr.RequestType = 'TRANSFER'
                      AND tr.RequestedBedID = b.BedID
                      AND tr.Status IN ('UNDER_REVIEW', 'AWAITING_FAMILY', 'AWAITING_PAYMENT')
                    ORDER BY tr.RequestID DESC
                ) trHold
                WHERE b.Status <> 'INACTIVE' AND r.Status <> 'INACTIVE' AND l.Status = 'ACTIVE'
                ORDER BY l.BuildingName, l.FloorNumber, r.RoomNumber, b.BedNumber, b.BedID
                """);
    }

    public List<Map<String, Object>> roomInventory(Connection connection) throws SQLException {
        return rows(connection, """
                SELECT r.RoomID AS roomId, l.FloorID AS floorId,
                       l.BuildingName AS building, l.FloorNumber AS floor, r.RoomNumber AS room,
                       t.RoomTypeID AS roomTypeId, t.Quality AS quality,
                       CONCAT(t.RoomType, ' / ', t.Quality) AS roomType,
                       t.DisplayName AS roomTypeName, t.Capacity AS roomCapacity, t.MonthlyPrice AS monthlyPrice
                FROM dbo.Rooms r
                JOIN dbo.FacilityLocations l ON l.FloorID = r.FloorID
                JOIN dbo.RoomTypes t ON t.RoomTypeID = r.RoomTypeID
                WHERE r.Status <> 'INACTIVE' AND l.Status = 'ACTIVE'
                ORDER BY l.BuildingName, l.FloorNumber, r.RoomNumber
                """);
    }

    /** Capacity of the room type as maxBeds, or an empty map. */
    public Map<String, Object> roomTypeCapacity(Connection connection, int roomType) throws SQLException {
        return one(connection, "SELECT Capacity AS maxBeds FROM dbo.RoomTypes WHERE RoomTypeID = ?", roomType);
    }

    public boolean roomTypeExists(Connection connection, int roomType) throws SQLException {
        return !one(connection, "SELECT RoomTypeID FROM dbo.RoomTypes WHERE RoomTypeID = ?", roomType).isEmpty();
    }

    public BigDecimal roomTypePrice(Connection connection, int roomType) throws SQLException {
        return (BigDecimal) one(connection, "SELECT MonthlyPrice AS price FROM dbo.RoomTypes WHERE RoomTypeID = ?",
                roomType).get("price");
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
        return (Integer) one(connection, "SELECT COUNT(*) AS beds FROM dbo.Beds WHERE RoomID = ? AND Status <> 'INACTIVE'", roomId).get("beds");
    }

    public boolean bedExists(Connection connection, int roomId, String bed) throws SQLException {
        return !one(connection, "SELECT BedID FROM dbo.Beds WHERE RoomID = ? AND BedNumber = ? AND Status <> 'INACTIVE'", roomId, bed).isEmpty();
    }

    public boolean bedExistsExcluding(Connection connection, int roomId, String bed, int excludeBedId) throws SQLException {
        return !one(connection, "SELECT BedID FROM dbo.Beds WHERE RoomID = ? AND BedNumber = ? AND BedID <> ? AND Status <> 'INACTIVE'",
                roomId, bed, excludeBedId).isEmpty();
    }

    public boolean bedCodeExists(Connection connection, String bedCode, Integer excludeBedId) throws SQLException {
        return !one(connection, """
                SELECT TOP (1) BedID FROM dbo.Beds
                WHERE BedCode = ? AND Status <> 'INACTIVE' AND (? IS NULL OR BedID <> ?)
                """, bedCode, excludeBedId, excludeBedId).isEmpty();
    }

    public void insertBed(Connection connection, int roomId, String bed, String bedCode) throws SQLException {
        update(connection, "INSERT INTO dbo.Beds (RoomID, BedNumber, BedCode) VALUES (?, ?, ?)", roomId, bed, bedCode);
    }

    public Map<String, Object> lockBed(Connection connection, int bedId) throws SQLException {
        return one(connection, """
                SELECT b.BedID AS bedId, b.RoomID AS roomId, b.BedNumber AS bedNumber, b.BedCode AS bedCode,
                       b.Status AS status, r.RoomNumber AS roomNumber, r.RoomTypeID AS roomTypeId,
                       l.BuildingName AS building, l.FloorNumber AS floor
                FROM dbo.Beds b WITH (UPDLOCK, HOLDLOCK)
                JOIN dbo.Rooms r ON r.RoomID = b.RoomID
                JOIN dbo.FacilityLocations l ON l.FloorID = r.FloorID
                WHERE b.BedID = ? AND b.Status <> 'INACTIVE' AND r.Status <> 'INACTIVE'
                """, bedId);
    }

    public int updateBed(Connection connection, int bedId, String bedNumber, String bedCode) throws SQLException {
        return update(connection, "UPDATE dbo.Beds SET BedNumber = ?, BedCode = ? WHERE BedID = ? AND Status <> 'INACTIVE'",
                bedNumber, bedCode, bedId);
    }

    public boolean isBedActivelyUsed(Connection connection, int bedId) throws SQLException {
        return !one(connection, """
                SELECT TOP (1) 1 AS busy FROM dbo.ResidencyRecords WHERE BedID = ? AND Status IN ('RESERVED', 'ACTIVE', 'OCCUPIED')
                UNION ALL
                SELECT TOP (1) 1 AS busy FROM dbo.AdmissionRequests
                WHERE RequestedBedID = ? AND Status IN ('ROOM_SELECTED', 'WAITING_CONTRACT_APPROVAL', 'CONTRACT_CHANGES',
                                                        'WAITING_CONFIRMATION', 'CONFIRMED', 'UNDER_REVIEW', 'AWAITING_FAMILY', 'AWAITING_PAYMENT')
                """, bedId, bedId).isEmpty();
    }

    public boolean isBedReferenced(Connection connection, int bedId) throws SQLException {
        return !one(connection, """
                SELECT TOP (1) 1 AS ref FROM dbo.ResidencyRecords WHERE BedID = ?
                UNION ALL
                SELECT TOP (1) 1 AS ref FROM dbo.AdmissionRequests WHERE RequestedBedID = ?
                """, bedId, bedId).isEmpty();
    }

    public int archiveBed(Connection connection, int bedId) throws SQLException {
        return update(connection, """
                UPDATE dbo.Beds
                SET Status = 'INACTIVE', BedCode = NULL, BedNumber = LEFT(CONCAT(BedNumber, N'#', BedID), 20)
                WHERE BedID = ? AND Status = 'AVAILABLE'
                """, bedId);
    }

    public int deleteBed(Connection connection, int bedId) throws SQLException {
        return update(connection, "DELETE FROM dbo.Beds WHERE BedID = ? AND Status = 'AVAILABLE'", bedId);
    }

    public int setBedStatus(Connection connection, int bedId, String expectedStatus, String nextStatus) throws SQLException {
        return update(connection, "UPDATE dbo.Beds SET Status = ? WHERE BedID = ? AND Status = ?",
                nextStatus, bedId, expectedStatus);
    }

    public boolean isRoomReferenced(Connection connection, int roomId) throws SQLException {
        return !one(connection, """
                SELECT TOP (1) 1 AS ref FROM dbo.ResidencyRecords rr
                JOIN dbo.Beds b ON b.BedID = rr.BedID WHERE b.RoomID = ?
                UNION ALL
                SELECT TOP (1) 1 AS ref FROM dbo.AdmissionRequests ar
                JOIN dbo.Beds b ON b.BedID = ar.RequestedBedID WHERE b.RoomID = ?
                """, roomId, roomId).isEmpty();
    }

    public void archiveRoom(Connection connection, int roomId) throws SQLException {
        update(connection, """
                UPDATE dbo.Beds
                SET Status = 'INACTIVE', BedCode = NULL, BedNumber = LEFT(CONCAT(BedNumber, N'#', BedID), 20)
                WHERE RoomID = ? AND Status <> 'INACTIVE'
                """, roomId);
        update(connection, """
                UPDATE dbo.Rooms
                SET Status = 'INACTIVE', RoomNumber = LEFT(CONCAT(RoomNumber, N'#', RoomID), 20)
                WHERE RoomID = ? AND Status <> 'INACTIVE'
                """, roomId);
    }

    public int deleteRoom(Connection connection, int roomId) throws SQLException {
        update(connection, "DELETE FROM dbo.Beds WHERE RoomID = ?", roomId);
        return update(connection, "DELETE FROM dbo.Rooms WHERE RoomID = ?", roomId);
    }

    public Map<String, Object> lockRoomById(Connection connection, int roomId) throws SQLException {
        return one(connection, """
                SELECT r.RoomID AS roomId, r.FloorID AS floorId, r.RoomNumber AS roomNumber,
                       r.RoomTypeID AS roomTypeId, r.Status AS status,
                       l.BuildingName AS building, l.FloorNumber AS floor
                FROM dbo.Rooms r WITH (UPDLOCK, HOLDLOCK)
                JOIN dbo.FacilityLocations l ON l.FloorID = r.FloorID
                WHERE r.RoomID = ? AND r.Status <> 'INACTIVE' AND l.Status = 'ACTIVE'
                """, roomId);
    }

    public boolean roomNumberExistsExcluding(Connection connection, int floorId, String roomNumber, int excludeRoomId)
            throws SQLException {
        return !one(connection, """
                SELECT TOP (1) RoomID FROM dbo.Rooms
                WHERE FloorID = ? AND RoomNumber = ? AND RoomID <> ? AND Status <> 'INACTIVE'
                """, floorId, roomNumber, excludeRoomId).isEmpty();
    }

    public int countRoomBusyBeds(Connection connection, int roomId) throws SQLException {
        Object cnt = one(connection, """
                SELECT COUNT(*) AS cnt FROM dbo.Beds b
                WHERE b.RoomID = ? AND b.Status <> 'INACTIVE'
                  AND (b.Status IN ('RESERVED', 'OCCUPIED')
                       OR EXISTS (SELECT 1 FROM dbo.ResidencyRecords rr WHERE rr.BedID = b.BedID AND rr.Status IN ('RESERVED','ACTIVE','OCCUPIED'))
                       OR EXISTS (SELECT 1 FROM dbo.AdmissionRequests ar WHERE ar.RequestedBedID = b.BedID
                                  AND ar.Status IN ('ROOM_SELECTED','WAITING_CONTRACT_APPROVAL','CONTRACT_CHANGES',
                                                    'WAITING_CONFIRMATION','CONFIRMED','UNDER_REVIEW','AWAITING_FAMILY','AWAITING_PAYMENT')))
                """, roomId).get("cnt");
        return cnt instanceof Number n ? n.intValue() : 0;
    }

    public int updateRoomInfo(Connection connection, int roomId, String roomNumber, int roomTypeId) throws SQLException {
        return update(connection, "UPDATE dbo.Rooms SET RoomNumber = ?, RoomTypeID = ? WHERE RoomID = ?",
                roomNumber, roomTypeId, roomId);
    }

    public List<Map<String, Object>> listRoomActiveBeds(Connection connection, int roomId) throws SQLException {
        return rows(connection, """
                SELECT BedID AS bedId, BedNumber AS bedNumber, BedCode AS bedCode, Status AS status
                FROM dbo.Beds
                WHERE RoomID = ? AND Status <> 'INACTIVE'
                ORDER BY BedID ASC
                """, roomId);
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
                  AND COALESCE(rr.Status, '') NOT IN ('COMPLETED','ENDED')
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
                  AND COALESCE(rr.Status, '') NOT IN ('COMPLETED','ENDED')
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
                       r.RoomNumber AS roomNumber, b.BedNumber AS bedNumber, b.BedCode AS bedCode,
                       t.Capacity AS roomCapacity,
                       CONCAT(l.BuildingName, N' · Tầng ', l.FloorNumber,
                              N' · Phòng ', r.RoomNumber, N' · Giường ', b.BedNumber,
                              CASE WHEN NULLIF(b.BedCode, N'') IS NOT NULL THEN CONCAT(N' [', b.BedCode, N']') ELSE N'' END) AS label,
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
                  AND NOT EXISTS (SELECT 1 FROM dbo.Notifications issue
                                  CROSS APPLY (SELECT CASE WHEN ISJSON(issue.Content)=1 THEN issue.Content ELSE N'{}' END AS safeContent) safe
                                  WHERE issue.NotificationType='EQUIPMENT_ISSUE'
                                    AND JSON_VALUE(safe.safeContent,'$.resourceType')='BED'
                                    AND TRY_CONVERT(int,JSON_VALUE(safe.safeContent,'$.resourceId'))=b.BedID
                                    AND JSON_VALUE(safe.safeContent,'$.issueStatus') IN ('PENDING','IN_PROGRESS','WAITING_INSPECTION'))
                  AND COALESCE(occ.genderConflict, 0) = 0
                  AND NOT EXISTS (
                      SELECT 1 FROM dbo.ResidencyRecords rr WHERE rr.BedID = b.BedID
                      AND rr.Status IN ('RESERVED','ACTIVE','OCCUPIED'))
                  AND NOT EXISTS (
                      SELECT 1 FROM dbo.AdmissionRequests ot
                      WHERE ot.RequestType = 'TRANSFER'
                        AND ot.RequestedBedID = b.BedID
                        AND ot.Status IN ('UNDER_REVIEW', 'AWAITING_FAMILY', 'AWAITING_PAYMENT'))
                ORDER BY COALESCE(occ.companionMatch, 0) DESC,
                         COALESCE(occ.sameFamily, 0) DESC,
                         COALESCE(occ.otherFamily, 0) ASC,
                         l.BuildingName, l.FloorNumber, r.RoomNumber, b.BedNumber
                """, familyUserId, compId, currentRequestId, familyUserId, familyUserId, gender, gender, roomTypeId);
    }

    public void lockRoomForBed(Connection c,int bed) throws SQLException {
        one(c, """
                SELECT r.RoomID FROM dbo.Rooms r WITH (UPDLOCK,HOLDLOCK)
                JOIN dbo.Beds b ON r.RoomID=b.RoomID WHERE b.BedID=?
                """,bed);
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
                UNION ALL
                SELECT TOP (1) tr.RequestID AS id FROM dbo.AdmissionRequests tr
                JOIN dbo.Beds b ON b.BedID=tr.RequestedBedID
                JOIN dbo.Beds target ON target.RoomID=b.RoomID
                JOIN dbo.ElderlyProfiles e ON e.ElderlyID=tr.ElderlyID
                WHERE target.BedID=? AND tr.RequestType='TRANSFER' AND tr.Status IN ('AWAITING_FAMILY','AWAITING_PAYMENT')
                  AND tr.FamilyUserID<>? AND e.Gender IN (N'Nam',N'Nữ') AND e.Gender<>?
                """, bedId, familyUserId, gender, bedId, familyUserId, gender).isEmpty();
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
                  AND COALESCE(rr.Status, '') NOT IN ('COMPLETED','ENDED')
                """, cccd.trim()).isEmpty();
    }

    public boolean hasActiveElderlyUserId(Connection connection, int userId) throws SQLException {
        return !one(connection, """
                SELECT TOP (1) a.RequestID AS id
                FROM dbo.AdmissionRequests a
                JOIN dbo.ElderlyProfiles e ON e.ElderlyID = a.ElderlyID
                OUTER APPLY (
                    SELECT TOP (1) Status FROM dbo.ResidencyRecords
                    WHERE RequestID = a.RequestID ORDER BY ResidencyID DESC
                ) rr
                WHERE a.RequestType = 'ADMISSION'
                  AND e.UserID = ?
                  AND a.Status NOT IN ('REJECTED', 'CANCELLED')
                  AND COALESCE(rr.Status, '') NOT IN ('COMPLETED','ENDED')
                """, userId).isEmpty();
    }

    /** Marks the bed RESERVED if it is still free and of the right room type. Returns rows changed. */
    public int reserveBed(Connection connection, int bed, Object roomTypeId) throws SQLException {
        return update(connection, """
                UPDATE b SET Status = 'RESERVED'
                FROM dbo.Beds b JOIN dbo.Rooms r ON r.RoomID = b.RoomID
                JOIN dbo.FacilityLocations l ON l.FloorID = r.FloorID
                WHERE b.BedID = ? AND b.Status = 'AVAILABLE' AND r.Status = 'AVAILABLE'
                  AND NOT EXISTS (SELECT 1 FROM dbo.AdmissionRequests tr WITH (UPDLOCK,HOLDLOCK)
                     WHERE tr.RequestType='TRANSFER' AND tr.RequestedBedID=b.BedID AND tr.Status IN ('UNDER_REVIEW','AWAITING_FAMILY','AWAITING_PAYMENT'))
                  AND l.Status = 'ACTIVE' AND r.RoomTypeID = ?
                  AND NOT EXISTS (SELECT 1 FROM dbo.ResidencyRecords rr WHERE rr.BedID = b.BedID
                                  AND rr.Status IN ('RESERVED','ACTIVE','OCCUPIED'))
                  AND NOT EXISTS (SELECT 1 FROM dbo.Notifications issue
                                  CROSS APPLY (SELECT CASE WHEN ISJSON(issue.Content)=1 THEN issue.Content ELSE N'{}' END AS safeContent) safe
                                  WHERE issue.NotificationType='EQUIPMENT_ISSUE'
                                    AND JSON_VALUE(safe.safeContent,'$.resourceType')='BED'
                                    AND TRY_CONVERT(int,JSON_VALUE(safe.safeContent,'$.resourceId'))=b.BedID
                                    AND JSON_VALUE(safe.safeContent,'$.issueStatus') IN ('PENDING','IN_PROGRESS','WAITING_INSPECTION'))
                """, bed, roomTypeId);
    }

    public int occupyBed(Connection connection, Object bedId) throws SQLException {
        return update(connection, """
                UPDATE b SET Status='OCCUPIED'
                FROM dbo.Beds b
                WHERE b.BedID=? AND b.Status='RESERVED'
                  AND NOT EXISTS (SELECT 1 FROM dbo.Notifications issue
                                  CROSS APPLY (SELECT CASE WHEN ISJSON(issue.Content)=1 THEN issue.Content ELSE N'{}' END AS safeContent) safe
                                  WHERE issue.NotificationType='EQUIPMENT_ISSUE'
                                    AND JSON_VALUE(safe.safeContent,'$.resourceType')='BED'
                                    AND TRY_CONVERT(int,JSON_VALUE(safe.safeContent,'$.resourceId'))=b.BedID
                                    AND JSON_VALUE(safe.safeContent,'$.issueStatus') IN ('PENDING','IN_PROGRESS','WAITING_INSPECTION'))
                """, bedId);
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
        return insertElderly(connection, form, null);
    }

    public int insertElderly(Connection connection, AdmissionEnrollment form, Integer elderlyUserId) throws SQLException {
        return insert(connection, """
                INSERT INTO dbo.ElderlyProfiles (UserID, FullName, CitizenId, DateOfBirth, Gender, Address, MedicalHistory, Allergies)
                OUTPUT inserted.ElderlyID
                VALUES (
                    COALESCE(?, (SELECT TOP (1) u.UserID FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID = u.RoleID
                     WHERE r.RoleName = 'Elderly' AND u.Status = 'ACTIVE' AND u.CitizenId = ?
                     ORDER BY u.UserID DESC)),
                    ?, ?, ?, ?, ?, ?, ?
                )
                """, elderlyUserId, form.elderlyCccd(), form.name(), form.elderlyCccd(), form.birth(), form.gender(),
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

    public List<Map<String, Object>> allTransferRequests(Connection connection, Integer familyUserId, Integer elderlyUserId)
            throws SQLException {
        return rows(connection, """
                SELECT tr.RequestID AS id, tr.OriginalRequestID AS admissionId, tr.Status AS status,
                       tr.RequestDate AS requestedAt, tr.ReviewedAt AS reviewedAt,
                       tr.CareRequirements AS reason, tr.ReviewNote AS reviewNote,
                       tr.RoomTypeID AS targetRoomTypeId, tr.RequestedBedID AS targetBedId, nb.RoomID AS targetRoomId,
                       orig.FamilyUserID AS familyId, orig.CompanionRequestID AS companionId,
                       orig.ExpectedAdmissionDate AS starts, orig.ExpectedEndDate AS ends,
                       ep.FullName AS elderlyName, ep.Gender AS elderlyGender,
                       ep.DateOfBirth AS elderlyBirth, ep.MedicalHistory AS elderlyHistory,
                       ep.Allergies AS elderlyAllergies, orig.CareRequirements AS elderlyCare,
                       orig.MedicalDocumentPath AS elderlyMedical,
                       fam.FullName AS familyName,
                       reg.FullName AS requestedByName, rev.FullName AS reviewedByName,
                       COALESCE(t.DisplayName, CONCAT(t.RoomType, ' / ', t.Quality)) AS targetRoomTypeName,
                       COALESCE(tr.ApprovedRoomFee,t.MonthlyPrice) AS targetMonthlyPrice,
                       CASE WHEN tr.Status = 'APPROVED' AND prev.prevRoomTypeName IS NOT NULL
                            THEN prev.prevRoomTypeName
                            ELSE COALESCE(ct.DisplayName, CONCAT(ct.RoomType, ' / ', ct.Quality)) END AS currentRoomTypeName,
                       CASE WHEN offer.PreviousFee IS NOT NULL THEN offer.PreviousFee
                            WHEN tr.Status = 'APPROVED' AND prev.prevRoomPrice IS NOT NULL
                            THEN prev.prevRoomPrice
                            ELSE COALESCE(c.RoomFee, ct.MonthlyPrice) END AS currentRoomPrice,
                       rr.CheckedInAt AS checkedInAt,
                       CASE WHEN nb.BedID IS NOT NULL
                            THEN CONCAT(nl.BuildingName, N' · Tầng ', nl.FloorNumber, N' · P.', nr.RoomNumber, N' · ', nb.BedNumber)
                            ELSE NULL END AS targetBedLabel,
                       CASE WHEN tr.Status = 'APPROVED' AND prev.prevBedLabel IS NOT NULL
                            THEN prev.prevBedLabel
                            WHEN cb.BedID IS NOT NULL
                            THEN CONCAT(cl.BuildingName, N' · Tầng ', cl.FloorNumber, N' · P.', cr.RoomNumber, N' · ', cb.BedNumber)
                            ELSE NULL END AS currentBedLabel,
                       offer.RoomDifference AS offerFee, offer.Vat AS offerVat, offer.AcceptedAt AS acceptedAt,
                       DATEDIFF(day,offer.PeriodStart,offer.PeriodEnd) AS offerDays,
                       COALESCE(inv.HoldUntil,offer.HoldUntil) AS holdUntil, inv.InvoiceID AS invoiceId, inv.InvoiceCode AS invoiceCode, inv.TotalAmount AS invoiceTotal,
                       inv.Status AS invoiceStatus, COALESCE(inv.verified, 0) AS invoiceVerified
                FROM dbo.AdmissionRequests tr
                LEFT JOIN dbo.TransferOffers offer ON offer.TransferID=tr.RequestID
                JOIN dbo.AdmissionRequests orig ON orig.RequestID = tr.OriginalRequestID AND orig.RequestType = 'ADMISSION'
                JOIN dbo.ElderlyProfiles ep ON ep.ElderlyID = orig.ElderlyID
                JOIN dbo.Users fam ON fam.UserID = orig.FamilyUserID
                JOIN dbo.Users reg ON reg.UserID = tr.RegisteredBy
                LEFT JOIN dbo.Users rev ON rev.UserID = tr.ReviewedBy
                JOIN dbo.RoomTypes t ON t.RoomTypeID = tr.RoomTypeID
                JOIN dbo.RoomTypes ct ON ct.RoomTypeID = orig.RoomTypeID
                OUTER APPLY (
                    SELECT TOP (1) RoomFee FROM dbo.Contracts
                    WHERE RequestID = orig.RequestID AND Status = 'CONFIRMED'
                    ORDER BY ContractID DESC
                ) c
                OUTER APPLY (
                    SELECT TOP (1) CheckedInAt FROM dbo.ResidencyRecords
                    WHERE RequestID = orig.RequestID AND Status = 'ACTIVE'
                    ORDER BY ResidencyID DESC
                ) rr
                OUTER APPLY (
                    SELECT TOP (1)
                           COALESCE(prt.DisplayName, CONCAT(prt.RoomType, ' / ', prt.Quality)) AS prevRoomTypeName,
                           prt.MonthlyPrice AS prevRoomPrice,
                           CONCAT(pl.BuildingName, N' · Tầng ', pl.FloorNumber, N' · P.', pr.RoomNumber, N' · ', pb.BedNumber) AS prevBedLabel
                    FROM dbo.ResidencyRecords prevRr
                    JOIN dbo.Beds pb ON pb.BedID = prevRr.BedID
                    JOIN dbo.Rooms pr ON pr.RoomID = pb.RoomID
                    JOIN dbo.RoomTypes prt ON prt.RoomTypeID = pr.RoomTypeID
                    JOIN dbo.FacilityLocations pl ON pl.FloorID = pr.FloorID
                    WHERE tr.Status = 'APPROVED'
                      AND prevRr.RequestID = orig.RequestID
                      AND prevRr.Status = 'COMPLETED'
                      AND prevRr.EndReason LIKE N'Chuyển phòng sang %'
                    ORDER BY ABS(DATEDIFF(SECOND, COALESCE(prevRr.EndDate, orig.RequestDate), COALESCE(tr.ReviewedAt, orig.RequestDate))) ASC,
                             prevRr.ResidencyID DESC
                ) prev
                LEFT JOIN dbo.Beds nb ON nb.BedID = tr.RequestedBedID
                LEFT JOIN dbo.Rooms nr ON nr.RoomID = nb.RoomID
                LEFT JOIN dbo.FacilityLocations nl ON nl.FloorID = nr.FloorID
                LEFT JOIN dbo.Beds cb ON cb.BedID = orig.RequestedBedID
                LEFT JOIN dbo.Rooms cr ON cr.RoomID = cb.RoomID
                LEFT JOIN dbo.FacilityLocations cl ON cl.FloorID = cr.FloorID
                OUTER APPLY (
                    SELECT TOP (1) i.HoldUntil, i.InvoiceID, i.InvoiceCode, i.TotalAmount, i.Status,
                           (SELECT COALESCE(SUM(p.Amount), 0) FROM dbo.Payments p
                            WHERE p.InvoiceID = i.InvoiceID AND p.Status = 'SUCCESS' AND p.VerifiedAt IS NOT NULL) AS verified
                    FROM dbo.Invoices i
                    WHERE i.TransferRequestID=tr.RequestID AND i.Status <> 'CANCELLED'
                    ORDER BY i.InvoiceID DESC
                ) inv
                WHERE tr.RequestType = 'TRANSFER'
                  AND (? IS NULL OR orig.FamilyUserID = ?)
                  AND (? IS NULL OR ep.UserID = ?)
                ORDER BY CASE tr.Status
                             WHEN 'PENDING' THEN 0
                             WHEN 'UNDER_REVIEW' THEN 1
                             WHEN 'AWAITING_FAMILY' THEN 2 WHEN 'AWAITING_PAYMENT' THEN 3
                             ELSE 3
                         END,
                         tr.RequestID DESC
                """, familyUserId, familyUserId, elderlyUserId, elderlyUserId);
    }

    public List<Map<String, Object>> eligibleTransferStays(
            Connection connection,
            Integer familyUserId,
            Integer elderlyUserId,
            LocalDate today
    ) throws SQLException {
        return rows(connection, """
                SELECT orig.RequestID AS admissionId, orig.FamilyUserID AS familyId,
                       orig.CompanionRequestID AS companionId,
                       ep.FullName AS elderlyName, ep.Gender AS elderlyGender,
                       ep.DateOfBirth AS elderlyBirth, ep.MedicalHistory AS elderlyHistory,
                       ep.Allergies AS elderlyAllergies, orig.CareRequirements AS elderlyCare,
                       orig.MedicalDocumentPath AS elderlyMedical,
                       fam.FullName AS familyName,
                       orig.ExpectedAdmissionDate AS starts, orig.ExpectedEndDate AS ends,
                       COALESCE(ct.DisplayName, CONCAT(ct.RoomType, ' / ', ct.Quality)) AS currentRoomTypeName,
                       COALESCE(c.RoomFee, ct.MonthlyPrice) AS currentRoomPrice,
                       rr.CheckedInAt AS checkedInAt, rr.BedID AS currentBedId,
                       CASE WHEN cb.BedID IS NOT NULL
                            THEN CONCAT(cl.BuildingName, N' · Tầng ', cl.FloorNumber, N' · P.', cr.RoomNumber, N' · ', cb.BedNumber)
                            ELSE N'—' END AS currentBedLabel
                FROM dbo.AdmissionRequests orig
                JOIN dbo.ElderlyProfiles ep ON ep.ElderlyID = orig.ElderlyID
                JOIN dbo.Users fam ON fam.UserID = orig.FamilyUserID
                JOIN dbo.RoomTypes ct ON ct.RoomTypeID = orig.RoomTypeID
                JOIN dbo.ResidencyRecords rr ON rr.RequestID = orig.RequestID AND rr.Status = 'ACTIVE'
                OUTER APPLY (
                    SELECT TOP (1) RoomFee FROM dbo.Contracts
                    WHERE RequestID = orig.RequestID AND Status = 'CONFIRMED'
                    ORDER BY ContractID DESC
                ) c
                LEFT JOIN dbo.Beds cb ON cb.BedID = orig.RequestedBedID
                LEFT JOIN dbo.Rooms cr ON cr.RoomID = cb.RoomID
                LEFT JOIN dbo.FacilityLocations cl ON cl.FloorID = cr.FloorID
                WHERE orig.RequestType = 'ADMISSION' AND orig.Status = 'ADMITTED'
                  AND orig.ExpectedEndDate > ?
                  AND (? IS NULL OR orig.FamilyUserID = ?)
                  AND (? IS NULL OR ep.UserID = ?)
                  AND NOT EXISTS (
                      SELECT 1 FROM dbo.AdmissionRequests op
                      WHERE op.OriginalRequestID = orig.RequestID
                        AND ((op.RequestType='TRANSFER' AND op.Status IN ('PENDING','UNDER_REVIEW','AWAITING_FAMILY','AWAITING_PAYMENT'))
                          OR (op.RequestType IN ('EXTENSION','DISCHARGE') AND op.Status IN ('PENDING','APPROVED')))
                  )
                ORDER BY orig.RequestID DESC
                """, today, familyUserId, familyUserId, elderlyUserId, elderlyUserId);
    }

    /** Active/reserved occupants with medical profiles grouped later by roomId for transfer suitability checks. */
    public List<Map<String, Object>> roomOccupantsMedicalProfiles(Connection connection) throws SQLException {
        return roomOccupantsMedicalProfiles(connection,List.of());
    }

    public List<Map<String,Object>> roomOccupantsMedicalProfiles(Connection connection,List<Integer> ids) throws SQLException {
        String filter = ids.isEmpty() ? "" : " AND b.RoomID IN (" + String.join(",",java.util.Collections.nCopies(ids.size(),"?")) + ")";
        return rows(connection, """
                SELECT b.RoomID AS roomId, b.BedNumber AS bedNumber, rr.Status AS stayStatus,
                       ar.RequestID AS admissionId, ep.FullName AS elderlyName, ep.Gender AS gender,
                       ep.DateOfBirth AS birth, ep.MedicalHistory AS history,
                       ep.Allergies AS allergies, ar.CareRequirements AS care,
                       ar.MedicalDocumentPath AS medical
                FROM dbo.ResidencyRecords rr
                JOIN dbo.Beds b ON b.BedID = rr.BedID
                JOIN dbo.ElderlyProfiles ep ON ep.ElderlyID = rr.ElderlyID
                JOIN dbo.AdmissionRequests ar ON ar.RequestID = rr.RequestID
                WHERE rr.Status IN ('RESERVED', 'ACTIVE', 'OCCUPIED')
                """ + filter + " ORDER BY b.RoomID, b.BedNumber",ids.toArray());
    }

    public int countOpenTransferRequests(Connection connection, Integer familyUserId, Integer elderlyUserId)
            throws SQLException {
        Object cnt = one(connection, """
                SELECT COUNT(*) AS cnt
                FROM dbo.AdmissionRequests tr
                JOIN dbo.AdmissionRequests orig ON orig.RequestID = tr.OriginalRequestID AND orig.RequestType = 'ADMISSION'
                JOIN dbo.ElderlyProfiles ep ON ep.ElderlyID = orig.ElderlyID
                WHERE tr.RequestType = 'TRANSFER'
                  AND tr.Status IN ('PENDING', 'UNDER_REVIEW', 'AWAITING_FAMILY', 'AWAITING_PAYMENT')
                  AND (? IS NULL OR orig.FamilyUserID = ?)
                  AND (? IS NULL OR ep.UserID = ?)
                """, familyUserId, familyUserId, elderlyUserId, elderlyUserId).get("cnt");
        return cnt instanceof Number n ? n.intValue() : 0;
    }

    public List<Map<String, Object>> transfersForRequest(Connection connection, int originalRequestId) throws SQLException {
        return rows(connection, """
                SELECT tr.RequestID AS id, tr.Status AS status, tr.RequestDate AS requestedAt,
                       tr.ReviewedAt AS reviewedAt, tr.CareRequirements AS reason, tr.ReviewNote AS reviewNote,
                       tr.RoomTypeID AS targetRoomTypeId, tr.RequestedBedID AS targetBedId,
                       COALESCE(t.DisplayName, CONCAT(t.RoomType, ' / ', t.Quality)) AS targetRoomTypeName,
                       COALESCE(tr.ApprovedRoomFee,t.MonthlyPrice) AS targetMonthlyPrice,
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
                       offer.HoldUntil AS offerDeadline, tr.TransferApprover AS approver,
                       tr.Status AS status, tr.RegisteredBy AS requestedById, tr.RequestedBedID AS bedId,
                       tr.OriginalRequestID AS originalId, tr.ExpectedAdmissionDate AS transferStart,
                       tr.ExpectedEndDate AS transferEnd, tr.ReviewNote AS reviewNote,
                       COALESCE(tr.ApprovedRoomFee,t.MonthlyPrice) AS targetMonthlyPrice,
                       COALESCE(t.DisplayName, CONCAT(t.RoomType, ' / ', t.Quality)) AS targetRoomTypeName
                FROM dbo.AdmissionRequests tr
                """ + (lock ? " WITH (UPDLOCK, HOLDLOCK)" : "") + """
                JOIN dbo.RoomTypes t ON t.RoomTypeID = tr.RoomTypeID
                LEFT JOIN dbo.TransferOffers offer ON offer.TransferID=tr.RequestID
                WHERE tr.OriginalRequestID = ? AND tr.RequestType = 'TRANSFER'
                  AND tr.Status IN ('PENDING', 'UNDER_REVIEW', 'AWAITING_FAMILY', 'AWAITING_PAYMENT')
                ORDER BY tr.RequestID DESC
                """, originalRequestId);
    }

    public int saveOffer(Connection c, Object transfer, Object contract, Object residency, int bed,
                         BigDecimal previousFee, BigDecimal difference, BigDecimal vat,
                         LocalDate start, LocalDate end, LocalDateTime deadline) throws SQLException {
        return update(c, """
                INSERT INTO dbo.TransferOffers(TransferID,ContractID,ResidencyID,TargetBedID,PreviousFee,
                    RoomDifference,Vat,PeriodStart,PeriodEnd,HoldUntil) VALUES(?,?,?,?,?,?,?,?,?,?)
                """, transfer,contract,residency,bed,previousFee,difference,vat,start,end,deadline);
    }

    /** Claim the exact offer displayed to the family or elderly resident, under the same lock as the stay and invoice. */
    public Map<String,Object> acceptOffer(Connection c, int root, int transfer, int actorUserId, LocalDateTime now)
            throws SQLException {
        return one(c, """
                UPDATE o SET AcceptedBy=?, AcceptedAt=?
                OUTPUT inserted.RoomDifference+inserted.Vat AS total, inserted.TargetBedID AS bedId
                FROM dbo.TransferOffers o
                JOIN dbo.AdmissionRequests tr ON tr.RequestID=o.TransferID AND tr.RequestType='TRANSFER'
                JOIN dbo.Contracts ct ON ct.ContractID=o.ContractID AND ct.ResidencyID=o.ResidencyID
                JOIN dbo.ResidencyRecords rs ON rs.ResidencyID=o.ResidencyID AND rs.Status='ACTIVE'
                JOIN dbo.Beds b ON b.BedID=o.TargetBedID AND b.Status='RESERVED'
                JOIN dbo.Rooms rm ON rm.RoomID=b.RoomID AND rm.RoomTypeID=tr.RoomTypeID
                WHERE o.TransferID=? AND o.AcceptedBy IS NULL AND o.HoldUntil>?
                  AND ct.RequestID=? AND ct.Status='CONFIRMED' AND ct.RoomFee=o.PreviousFee
                  AND tr.OriginalRequestID=ct.RequestID AND tr.Status='AWAITING_FAMILY'
                  AND (tr.FamilyUserID=? OR EXISTS (SELECT 1 FROM dbo.ElderlyProfiles ep WHERE ep.ElderlyID=tr.ElderlyID AND ep.UserID=?))
                  AND tr.RequestedBedID=o.TargetBedID AND tr.ApprovedRoomFee IS NOT NULL
                """, actorUserId, now, transfer, now, root, actorUserId, actorUserId);
    }

    public Map<String, Object> findTransferById(Connection connection, int transferId, boolean lock) throws SQLException {
        return one(connection, """
                SELECT tr.RequestID AS id, tr.OriginalRequestID AS originalId, tr.ElderlyID AS elderlyId,
                       tr.FamilyUserID AS familyId, tr.RoomTypeID AS roomTypeId, tr.RequestedBedID AS bedId,
                       tr.Status AS status, tr.TransferApprover AS approver, tr.CareRequirements AS reason, tr.ReviewNote AS reviewNote,
                       COALESCE(tr.ApprovedRoomFee,t.MonthlyPrice) AS targetMonthlyPrice,
                       COALESCE(t.DisplayName, CONCAT(t.RoomType, ' / ', t.Quality)) AS targetRoomTypeName,
                       (SELECT e.UserID FROM dbo.ElderlyProfiles e WHERE e.ElderlyID = tr.ElderlyID) AS elderlyUserId
                FROM dbo.AdmissionRequests tr
                """ + (lock ? " WITH (UPDLOCK, HOLDLOCK)" : "") + """
                JOIN dbo.RoomTypes t ON t.RoomTypeID = tr.RoomTypeID
                WHERE tr.RequestID = ? AND tr.RequestType = 'TRANSFER'
                """, transferId);
    }

    public Map<String, Object> currentRoomBillingInfo(Connection connection, int originalRequestId) throws SQLException {
        return one(connection, """
                SELECT TOP (1) COALESCE(c.RoomFee, t.MonthlyPrice) AS currentRoomPrice,
                       c.ContractID AS contractId, c.StartDate AS contractStart, c.EndDate AS contractEnd,
                       a.ExpectedEndDate AS plannedEnd, t.MonthlyPrice AS catalogRoomPrice
                FROM dbo.AdmissionRequests a
                JOIN dbo.RoomTypes t ON t.RoomTypeID = a.RoomTypeID
                LEFT JOIN dbo.Contracts c ON c.RequestID = a.RequestID AND c.Status = 'CONFIRMED'
                WHERE a.RequestID = ? AND a.RequestType = 'ADMISSION'
                ORDER BY c.ContractID DESC
                """, originalRequestId);
    }

    public int insertTransferRequest(Connection connection, int originalId, Object elderlyId, Object familyId,
                                     int requesterId, int targetRoomTypeId, Integer proposedBedId,
                                     String initialStatus, LocalDate starts, Object ends, String reason)
            throws SQLException {
        return insert(connection, """
                INSERT INTO dbo.AdmissionRequests (ElderlyID, FamilyUserID, ExpectedAdmissionDate, ExpectedEndDate,
                    CareRequirements, RoomTypeID, RequestedBedID, Status, RegisteredBy, RequestType, OriginalRequestID)
                OUTPUT inserted.RequestID
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'TRANSFER', ?)
                """, elderlyId, familyId, starts, ends, reason, targetRoomTypeId, proposedBedId, initialStatus, requesterId, originalId);
    }

    public boolean isBedAvailableForTransfer(Connection connection, int bedId, Object roomTypeId) throws SQLException {
        return !one(connection, """
                SELECT TOP (1) b.BedID AS id
                FROM dbo.Beds b JOIN dbo.Rooms r ON r.RoomID = b.RoomID
                JOIN dbo.FacilityLocations l ON l.FloorID = r.FloorID
                WHERE b.BedID = ? AND b.Status = 'AVAILABLE' AND r.Status = 'AVAILABLE'
                  AND l.Status = 'ACTIVE' AND r.RoomTypeID = ?
                  AND NOT EXISTS (SELECT 1 FROM dbo.ResidencyRecords rr WHERE rr.BedID = b.BedID
                                  AND rr.Status IN ('RESERVED','ACTIVE','OCCUPIED'))
                """, bedId, roomTypeId).isEmpty();
    }

    public boolean isBedHeldByOtherOpenTransfer(Connection connection, int bedId, Object excludeTransferId)
            throws SQLException {
        return !one(connection, """
                SELECT TOP (1) RequestID AS id
                FROM dbo.AdmissionRequests WITH (UPDLOCK, HOLDLOCK)
                WHERE RequestType = 'TRANSFER'
                  AND RequestedBedID = ?
                  AND Status IN ('UNDER_REVIEW', 'AWAITING_FAMILY', 'AWAITING_PAYMENT')
                  AND (? IS NULL OR RequestID <> ?)
                """, bedId, excludeTransferId, excludeTransferId).isEmpty();
    }

    public int reserveBedForTransfer(Connection connection, int bedId, Object roomTypeId) throws SQLException {
        return update(connection, """
                UPDATE b SET Status = 'RESERVED'
                FROM dbo.Beds b JOIN dbo.Rooms r ON r.RoomID = b.RoomID
                JOIN dbo.FacilityLocations l ON l.FloorID = r.FloorID
                WHERE b.BedID = ? AND b.Status = 'AVAILABLE' AND r.Status = 'AVAILABLE'
                  AND l.Status = 'ACTIVE' AND r.RoomTypeID = ?
                  AND NOT EXISTS (SELECT 1 FROM dbo.ResidencyRecords rr WHERE rr.BedID = b.BedID
                                  AND rr.Status IN ('RESERVED','ACTIVE','OCCUPIED'))
                """, bedId, roomTypeId);
    }

    public int occupyBedForTransfer(Connection connection, int bedId, Object roomTypeId) throws SQLException {
        return update(connection, """
                UPDATE b SET Status = 'OCCUPIED'
                FROM dbo.Beds b JOIN dbo.Rooms r ON r.RoomID = b.RoomID
                JOIN dbo.FacilityLocations l ON l.FloorID = r.FloorID
                WHERE b.BedID = ? AND b.Status IN ('AVAILABLE', 'RESERVED') AND r.Status = 'AVAILABLE'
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

    public int insertActiveStayAfterTransfer(Connection connection, Object elderlyId, int originalId, int bedId,
                                            int staffId, LocalDateTime now, Object plannedEnd, Object checkedInAt)
            throws SQLException {
        return insert(connection, """
                INSERT INTO dbo.ResidencyRecords (ElderlyID, RequestID, BedID, AssignedBy, StartDate, PlannedEndDate,
                    Status, CheckedInAt) OUTPUT inserted.ResidencyID
                VALUES (?, ?, ?, ?, ?, ?, 'ACTIVE', ?)
                """, elderlyId, originalId, bedId, staffId, now, plannedEnd, checkedInAt != null ? checkedInAt : now);
    }

    public void updateRequestRoomAndBed(Connection connection, int originalId, Object roomTypeId, int bedId)
            throws SQLException {
        update(connection, "UPDATE dbo.AdmissionRequests SET RoomTypeID = ?, RequestedBedID = ? WHERE RequestID = ?",
                roomTypeId, bedId, originalId);
    }

    public int updateTransferStatus(Connection connection, Object transferId, String expectedStatus, String nextStatus,
                                      int actorId, Integer bedId, String note) throws SQLException {
        return update(connection, """
                UPDATE dbo.AdmissionRequests
                SET Status = ?, ReviewedBy = COALESCE(TransferApprover,?),
                    ReviewedAt = CASE WHEN Status IN ('AWAITING_FAMILY','AWAITING_PAYMENT') THEN ReviewedAt ELSE GETDATE() END,
                    RequestedBedID = COALESCE(?, RequestedBedID), ReviewNote = ?
                WHERE RequestID = ? AND RequestType = 'TRANSFER' AND Status = ?
                """, nextStatus, actorId, bedId, note, transferId, expectedStatus);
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

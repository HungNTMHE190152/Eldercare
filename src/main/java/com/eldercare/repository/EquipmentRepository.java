package com.eldercare.repository;

import com.eldercare.dto.EquipmentDetails;
import com.eldercare.model.Account;
import com.eldercare.model.Role;
import com.eldercare.utils.Database;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;

import static com.eldercare.utils.Jdbc.insert;
import static com.eldercare.utils.Jdbc.one;
import static com.eldercare.utils.Jdbc.rows;
import static com.eldercare.utils.Jdbc.transaction;
import static com.eldercare.utils.Jdbc.update;

public final class EquipmentRepository {
    private static final String INVENTORY = """
            SELECT e.EquipmentID AS id,e.EquipmentName AS name,e.Category AS category,
                   CASE WHEN e.Status='MAINTENANCE' THEN 'OUT_OF_SERVICE' ELSE e.Status END AS status,
                   e.FloorID AS floorId,e.RoomID AS roomId,
                   CASE WHEN l.FloorID IS NOT NULL THEN CONCAT(l.BuildingName,N' · Tầng ',l.FloorNumber,
                        CASE WHEN r.RoomID IS NULL THEN N'' ELSE CONCAT(N' · Phòng ',r.RoomNumber) END)
                        END AS location
            FROM dbo.Equipment e LEFT JOIN dbo.Rooms r ON r.RoomID=e.RoomID
            LEFT JOIN dbo.FacilityLocations l ON l.FloorID=COALESCE(r.FloorID,e.FloorID)
            """;
    private static final Set<String> EDITABLE_STATUS = Set.of("AVAILABLE", "IN_USE", "OUT_OF_SERVICE", "RETIRED");

    public List<Map<String, Object>> inventory() throws SQLException {
        try (var c = Database.connect()) {
            return rows(c, INVENTORY + " ORDER BY CASE WHEN e.Status='OUT_OF_SERVICE' OR e.Status='MAINTENANCE' THEN 0 ELSE 1 END, e.EquipmentName,e.EquipmentID");
        }
    }

    /** Assets Staff can report: movable equipment and registered beds. */
    public List<Map<String, Object>> reportableAssets() throws SQLException {
        try (var c = Database.connect()) {
            return rows(c, """
                    SELECT 'EQUIPMENT' AS assetType,e.EquipmentID AS id,e.EquipmentName AS name,
                           e.Category AS category,
                           CASE WHEN l.FloorID IS NULL THEN N'Chưa phân bổ'
                                ELSE CONCAT(l.BuildingName,N' · Tầng ',l.FloorNumber,
                                     CASE WHEN r.RoomID IS NULL THEN N'' ELSE CONCAT(N' · Phòng ',r.RoomNumber) END) END AS location,
                           CASE WHEN e.Status IN ('OUT_OF_SERVICE','MAINTENANCE') THEN N'Tạm ngưng sử dụng'
                                WHEN e.Status='IN_USE' THEN N'Đang sử dụng' ELSE N'Sẵn sàng' END AS statusLabel
                    FROM dbo.Equipment e LEFT JOIN dbo.Rooms r ON r.RoomID=e.RoomID
                    LEFT JOIN dbo.FacilityLocations l ON l.FloorID=COALESCE(r.FloorID,e.FloorID)
                    WHERE e.Status<>'RETIRED'
                      AND NOT EXISTS (SELECT 1 FROM dbo.Notifications n
                                      CROSS APPLY (SELECT CASE WHEN ISJSON(n.Content)=1 THEN n.Content ELSE N'{}' END AS safeContent) safe
                                      WHERE n.NotificationType='EQUIPMENT_ISSUE'
                                        AND COALESCE(JSON_VALUE(safe.safeContent,'$.resourceType'),'EQUIPMENT')='EQUIPMENT'
                                        AND TRY_CONVERT(int,COALESCE(JSON_VALUE(safe.safeContent,'$.resourceId'),JSON_VALUE(safe.safeContent,'$.equipmentId')))=e.EquipmentID
                                        AND JSON_VALUE(safe.safeContent,'$.issueStatus')='PENDING')
                    UNION ALL
                    SELECT 'BED',b.BedID,CONCAT(N'Giường ',b.BedNumber),N'Giường',
                           CONCAT(f.BuildingName,N' · Tầng ',f.FloorNumber,N' · Phòng ',r.RoomNumber),
                           CASE WHEN b.Status='OCCUPIED' THEN N'Đang có cư dân'
                                WHEN b.Status='RESERVED' THEN N'Đang giữ chỗ' ELSE N'Còn trống' END
                    FROM dbo.Beds b JOIN dbo.Rooms r ON r.RoomID=b.RoomID
                    JOIN dbo.FacilityLocations f ON f.FloorID=r.FloorID
                    WHERE NOT EXISTS (SELECT 1 FROM dbo.Notifications n
                                      CROSS APPLY (SELECT CASE WHEN ISJSON(n.Content)=1 THEN n.Content ELSE N'{}' END AS safeContent) safe
                                      WHERE n.NotificationType='EQUIPMENT_ISSUE'
                                        AND JSON_VALUE(safe.safeContent,'$.resourceType')='BED'
                                        AND TRY_CONVERT(int,JSON_VALUE(safe.safeContent,'$.resourceId'))=b.BedID
                                        AND JSON_VALUE(safe.safeContent,'$.issueStatus')='PENDING')
                    ORDER BY assetType,name,id
                    """);
        }
    }

    /** Staff reports unsafe or faulty equipment. It is taken out of service until a manager reviews it. */
    public void reportIssue(Account actor, int equipmentId, String details) throws SQLException {
        permit(actor.role() == Role.STAFF || actor.role() == Role.MANAGER);
        if (details == null || details.isBlank() || details.length() > 2000) {
            throw new IllegalArgumentException("Mô tả tình trạng cần từ 1 đến 2.000 ký tự.");
        }
        transaction(c -> {
            Map<String, Object> item = lockEquipment(c, equipmentId);
            if ("RETIRED".equals(item.get("status"))) {
                throw new IllegalStateException("Thiết bị đã ngừng sử dụng, không thể gửi báo cáo mới.");
            }
            if (hasPendingIssue(c, "EQUIPMENT", equipmentId)) {
                throw new IllegalStateException("Thiết bị đã có báo cáo đang chờ Manager xử lý.");
            }
            int recipients = update(c, """
                    INSERT INTO dbo.Notifications (UserID,Title,Content,NotificationType)
                    SELECT u.UserID, N'Báo cáo thiết bị cần kiểm tra',
                           (SELECT CAST(? AS int) AS equipmentId, ? AS equipmentName,
                                   CAST(? AS int) AS reporterId, ? AS reporterName,
                                   ? AS details, 'PENDING' AS issueStatus,
                                   'EQUIPMENT' AS resourceType, CAST(? AS int) AS resourceId,
                                   ? AS resourceName
                            FOR JSON PATH, WITHOUT_ARRAY_WRAPPER),
                           'EQUIPMENT_ISSUE'
                    FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID=u.RoleID
                    WHERE r.RoleName='Manager' AND u.Status='ACTIVE'
                    """, equipmentId, item.get("name"), actor.id(), actor.fullName(), details.strip(),
                    equipmentId, item.get("name"));
            if (recipients == 0) {
                throw new IllegalStateException("Chưa có tài khoản Manager đang hoạt động để nhận báo cáo.");
            }
            update(c, "UPDATE dbo.Equipment SET Status='OUT_OF_SERVICE' WHERE EquipmentID=?", equipmentId);
            return null;
        });
    }

    /** A faulty bed remains occupied/reserved as recorded, but open reports block new allocation until repaired. */
    public void reportBedIssue(Account actor, int bedId, String details) throws SQLException {
        permit(actor.role() == Role.STAFF || actor.role() == Role.MANAGER);
        if (details == null || details.isBlank() || details.length() > 2000) {
            throw new IllegalArgumentException("Mô tả tình trạng cần từ 1 đến 2.000 ký tự.");
        }
        transaction(c -> {
            Map<String, Object> bed = lockBed(c, bedId);
            if (hasPendingIssue(c, "BED", bedId)) {
                throw new IllegalStateException("Giường đã có báo cáo đang chờ Manager xử lý.");
            }
            int recipients = update(c, """
                    INSERT INTO dbo.Notifications (UserID,Title,Content,NotificationType)
                    SELECT u.UserID, N'Báo cáo giường cần sửa chữa',
                           (SELECT CAST(? AS int) AS bedId, 'BED' AS resourceType,
                                   CAST(? AS int) AS resourceId, ? AS resourceName,
                                   ? AS resourceLocation, CAST(? AS int) AS reporterId,
                                   ? AS reporterName, ? AS details, 'PENDING' AS issueStatus
                            FOR JSON PATH, WITHOUT_ARRAY_WRAPPER),
                           'EQUIPMENT_ISSUE'
                    FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID=u.RoleID
                    WHERE r.RoleName='Manager' AND u.Status='ACTIVE'
                    """, bedId, bedId, bed.get("name"), bed.get("location"), actor.id(), actor.fullName(), details.strip());
            if (recipients == 0) {
                throw new IllegalStateException("Chưa có tài khoản Manager đang hoạt động để nhận báo cáo.");
            }
            return null;
        });
    }

    /** Open maintenance issues for the current manager. Issue state is kept in existing Notifications rows. */
    public List<Map<String, Object>> openIssues(int managerId) throws SQLException {
        try (var c = Database.connect()) {
            return rows(c, """
                    WITH IssueRows AS (
                        SELECT n.*,CASE WHEN ISJSON(n.Content)=1 THEN n.Content ELSE N'{}' END AS jsonContent
                        FROM dbo.Notifications n
                        WHERE n.UserID=? AND n.NotificationType='EQUIPMENT_ISSUE'
                    )
                    SELECT n.NotificationID AS id,n.CreatedAt AS created,
                           COALESCE(JSON_VALUE(n.jsonContent,'$.resourceType'),'EQUIPMENT') AS assetType,
                           TRY_CONVERT(int,COALESCE(JSON_VALUE(n.jsonContent,'$.resourceId'),JSON_VALUE(n.jsonContent,'$.equipmentId'),JSON_VALUE(n.jsonContent,'$.bedId'))) AS assetId,
                           COALESCE(JSON_VALUE(n.jsonContent,'$.resourceName'),JSON_VALUE(n.jsonContent,'$.equipmentName'),CONCAT(N'Giường ',b.BedNumber)) AS assetName,
                           COALESCE(JSON_VALUE(n.jsonContent,'$.resourceLocation'),CONCAT(f.BuildingName,N' · Tầng ',f.FloorNumber,N' · Phòng ',r.RoomNumber),
                                    CASE WHEN ef.FloorID IS NULL THEN N'Chưa phân bổ' ELSE CONCAT(ef.BuildingName,N' · Tầng ',ef.FloorNumber,
                                         CASE WHEN er.RoomID IS NULL THEN N'' ELSE CONCAT(N' · Phòng ',er.RoomNumber) END) END) AS location,
                           JSON_VALUE(n.jsonContent,'$.reporterName') AS reporterName,
                           JSON_VALUE(n.jsonContent,'$.details') AS details,
                           CASE WHEN COALESCE(JSON_VALUE(n.jsonContent,'$.resourceType'),'EQUIPMENT')='BED' THEN N'Giường' ELSE e.Category END AS category,
                           CASE WHEN COALESCE(JSON_VALUE(n.jsonContent,'$.resourceType'),'EQUIPMENT')='BED' THEN 'WAITING_REPAIR'
                                WHEN e.Status='MAINTENANCE' THEN 'OUT_OF_SERVICE' ELSE e.Status END AS displayStatus
                    FROM IssueRows n
                    LEFT JOIN dbo.Equipment e ON COALESCE(JSON_VALUE(n.jsonContent,'$.resourceType'),'EQUIPMENT')='EQUIPMENT'
                         AND e.EquipmentID=TRY_CONVERT(int,COALESCE(JSON_VALUE(n.jsonContent,'$.resourceId'),JSON_VALUE(n.jsonContent,'$.equipmentId')))
                    LEFT JOIN dbo.Rooms er ON er.RoomID=e.RoomID
                    LEFT JOIN dbo.FacilityLocations ef ON ef.FloorID=COALESCE(er.FloorID,e.FloorID)
                    LEFT JOIN dbo.Equipment e ON COALESCE(JSON_VALUE(n.jsonContent,'$.resourceType'),'EQUIPMENT')='EQUIPMENT'
                         AND e.EquipmentID=TRY_CONVERT(int,COALESCE(JSON_VALUE(n.jsonContent,'$.resourceId'),JSON_VALUE(n.jsonContent,'$.equipmentId')))
                    LEFT JOIN dbo.Rooms er ON er.RoomID=e.RoomID
                    LEFT JOIN dbo.FacilityLocations ef ON ef.FloorID=COALESCE(er.FloorID,e.FloorID)
                    LEFT JOIN dbo.Beds b ON JSON_VALUE(n.jsonContent,'$.resourceType')='BED'
                         AND b.BedID=TRY_CONVERT(int,COALESCE(JSON_VALUE(n.jsonContent,'$.resourceId'),JSON_VALUE(n.jsonContent,'$.bedId')))
                    LEFT JOIN dbo.Rooms r ON r.RoomID=b.RoomID
                    LEFT JOIN dbo.FacilityLocations f ON f.FloorID=r.FloorID
                    WHERE JSON_VALUE(n.jsonContent,'$.issueStatus')='PENDING'
                    ORDER BY n.CreatedAt,n.NotificationID
                    """, managerId);
        }
    }

    public List<Map<String, Object>> recentResolvedIssues(int managerId) throws SQLException {
        try (var c = Database.connect()) {
            return rows(c, """
                    WITH IssueRows AS (
                        SELECT n.*,CASE WHEN ISJSON(n.Content)=1 THEN n.Content ELSE N'{}' END AS jsonContent
                        FROM dbo.Notifications n
                        WHERE n.UserID=? AND n.NotificationType='EQUIPMENT_ISSUE'
                    )
                    SELECT TOP (20) n.NotificationID AS id,n.CreatedAt AS created,
                           COALESCE(JSON_VALUE(n.jsonContent,'$.resourceType'),'EQUIPMENT') AS assetType,
                           COALESCE(JSON_VALUE(n.jsonContent,'$.resourceName'),JSON_VALUE(n.jsonContent,'$.equipmentName'),CONCAT(N'Giường ',b.BedNumber)) AS assetName,
                           COALESCE(JSON_VALUE(n.jsonContent,'$.resourceLocation'),
                                    CASE WHEN JSON_VALUE(n.jsonContent,'$.resourceType')='BED'
                                         THEN CONCAT(f.BuildingName,N' · Tầng ',f.FloorNumber,N' · Phòng ',r.RoomNumber)
                                         WHEN ef.FloorID IS NULL THEN N'Chưa phân bổ'
                                         ELSE CONCAT(ef.BuildingName,N' · Tầng ',ef.FloorNumber,
                                              CASE WHEN er.RoomID IS NULL THEN N'' ELSE CONCAT(N' · Phòng ',er.RoomNumber) END)
                                    END) AS location,
                           JSON_VALUE(n.jsonContent,'$.reporterName') AS reporterName,
                           JSON_VALUE(n.jsonContent,'$.details') AS details,
                           JSON_VALUE(n.jsonContent,'$.resolution') AS resolution,
                           JSON_VALUE(n.jsonContent,'$.resolvedBy') AS resolvedBy,
                           JSON_VALUE(n.jsonContent,'$.resolvedStatus') AS resolvedStatus
                    FROM IssueRows n
                    LEFT JOIN dbo.Beds b ON JSON_VALUE(n.jsonContent,'$.resourceType')='BED'
                         AND b.BedID=TRY_CONVERT(int,COALESCE(JSON_VALUE(n.jsonContent,'$.resourceId'),JSON_VALUE(n.jsonContent,'$.bedId')))
                    LEFT JOIN dbo.Rooms r ON r.RoomID=b.RoomID
                    LEFT JOIN dbo.FacilityLocations f ON f.FloorID=r.FloorID
                    WHERE JSON_VALUE(n.jsonContent,'$.issueStatus')='RESOLVED'
                    ORDER BY n.CreatedAt DESC,n.NotificationID DESC
                    """, managerId);
        }
    }

    /** The manager records the inspection result and closes the issue for all manager inbox copies. */
    public void resolveIssue(Account actor, int notificationId, String finalStatus, String resolution) throws SQLException {
        permit(actor.role() == Role.MANAGER);
        if (!EDITABLE_STATUS.contains(finalStatus) && !"BED_REPAIRED".equals(finalStatus)) {
            throw new IllegalArgumentException("Chọn kết quả kiểm tra hợp lệ.");
        }
        String note = resolution == null ? "" : resolution.strip();
        if (note.length() > 1000) {
            throw new IllegalArgumentException("Ghi chú xử lý không được vượt quá 1.000 ký tự.");
        }
        transaction(c -> {
            Map<String, Object> issue = one(c, """
                    SELECT COALESCE(JSON_VALUE(safe.safeContent,'$.resourceType'),'EQUIPMENT') AS assetType,
                           TRY_CONVERT(int,COALESCE(JSON_VALUE(safe.safeContent,'$.resourceId'),JSON_VALUE(safe.safeContent,'$.equipmentId'),JSON_VALUE(safe.safeContent,'$.bedId'))) AS assetId
                    FROM dbo.Notifications n WITH (UPDLOCK,HOLDLOCK)
                    CROSS APPLY (SELECT CASE WHEN ISJSON(n.Content)=1 THEN n.Content ELSE N'{}' END AS safeContent) safe
                    WHERE n.NotificationID=? AND n.UserID=? AND n.NotificationType='EQUIPMENT_ISSUE'
                      AND JSON_VALUE(safe.safeContent,'$.issueStatus')='PENDING'
                    """, notificationId, actor.id());
            if (issue.isEmpty() || !(issue.get("assetId") instanceof Number)) {
                throw new IllegalStateException("Báo cáo đã được xử lý hoặc không thuộc hàng đợi của bạn.");
            }
            String assetType = Objects.toString(issue.get("assetType"), "EQUIPMENT");
            int assetId = ((Number) issue.get("assetId")).intValue();
            if ("BED".equals(assetType)) {
                if (!"BED_REPAIRED".equals(finalStatus)) {
                    throw new IllegalArgumentException("Chỉ xác nhận giường sau khi đã sửa chữa xong.");
                }
                lockBed(c, assetId);
            } else {
                if (!EDITABLE_STATUS.contains(finalStatus)) {
                    throw new IllegalArgumentException("Chọn trạng thái thiết bị sau khi kiểm tra.");
                }
                lockEquipment(c, assetId);
                update(c, "UPDATE dbo.Equipment SET Status=? WHERE EquipmentID=?", finalStatus, assetId);
            }
            update(c, """
                    UPDATE n
                    SET Content=JSON_MODIFY(JSON_MODIFY(JSON_MODIFY(JSON_MODIFY(n.Content,'$.issueStatus','RESOLVED'),
                                   '$.resolution',?), '$.resolvedBy',?), '$.resolvedStatus',?),
                        IsRead=1
                    FROM dbo.Notifications n
                    CROSS APPLY (SELECT CASE WHEN ISJSON(n.Content)=1 THEN n.Content ELSE N'{}' END AS safeContent) safe
                    WHERE n.NotificationType='EQUIPMENT_ISSUE'
                      AND COALESCE(JSON_VALUE(safe.safeContent,'$.resourceType'),'EQUIPMENT')=?
                      AND TRY_CONVERT(int,COALESCE(JSON_VALUE(safe.safeContent,'$.resourceId'),JSON_VALUE(safe.safeContent,'$.equipmentId'),JSON_VALUE(safe.safeContent,'$.bedId')))=?
                      AND JSON_VALUE(safe.safeContent,'$.issueStatus')='PENDING'
                    """, note, actor.fullName(), finalStatus, assetType, assetId);
            return null;
        });
    }

    public Map<String, Object> detail(int id) throws SQLException {
        try (var c = Database.connect()) {
            return required(one(c, INVENTORY + " WHERE e.EquipmentID=?", id));
        }
    }

    public Map<String, Object> options() throws SQLException {
        try (var c = Database.connect()) {
            return Map.of("floors", rows(c, """
                    SELECT FloorID AS id,CONCAT(BuildingName,N' · Tầng ',FloorNumber) AS label
                    FROM dbo.FacilityLocations WHERE Status='ACTIVE' ORDER BY BuildingName,FloorNumber
                    """), "rooms", rows(c, """
                    SELECT r.RoomID AS id,CONCAT(f.BuildingName,N' · Tầng ',f.FloorNumber,N' · Phòng ',r.RoomNumber) AS label
                    FROM dbo.Rooms r JOIN dbo.FacilityLocations f ON f.FloorID=r.FloorID
                    WHERE f.Status='ACTIVE' AND r.Status IN ('AVAILABLE','OCCUPIED','FULL')
                    ORDER BY f.BuildingName,f.FloorNumber,r.RoomNumber
                    """));
        }
    }

    public int save(Account actor, Integer id, EquipmentDetails item) throws SQLException {
        permit(actor.role() == Role.MANAGER);
        return transaction(c -> {
            if (id != null) {
                lockEquipment(c, id);
            }
            validateLocation(c, item);
            if (!EDITABLE_STATUS.contains(item.status())) {
                throw new IllegalArgumentException("Trạng thái thiết bị không hợp lệ.");
            }
            if (id == null) {
                return insert(c, """
                        INSERT INTO dbo.Equipment (EquipmentName,Category,FloorID,RoomID,Status)
                        OUTPUT inserted.EquipmentID VALUES (?,?,?,?,?)
                        """, item.name(), item.category(), item.floor(), item.room(), item.status());
            }
            update(c, "UPDATE dbo.Equipment SET EquipmentName=?,Category=?,FloorID=?,RoomID=?,Status=? WHERE EquipmentID=?",
                    item.name(), item.category(), item.floor(), item.room(), item.status(), id);
            return id;
        });
    }

    private static void validateLocation(Connection c, EquipmentDetails item) throws SQLException {
        if (item.room() != null && item.floor() != null) {
            throw new IllegalArgumentException("Chọn một khu vực hoặc một phòng.");
        }
        if (item.room() != null && one(c, """
                SELECT r.RoomID FROM dbo.Rooms r JOIN dbo.FacilityLocations f ON f.FloorID=r.FloorID
                WHERE r.RoomID=? AND r.Status IN ('AVAILABLE','OCCUPIED','FULL') AND f.Status='ACTIVE'
                """, item.room()).isEmpty()) {
            throw new IllegalArgumentException("Phòng đã chọn không còn khả dụng.");
        }
        if (item.floor() != null && one(c, """
                SELECT FloorID FROM dbo.FacilityLocations WHERE FloorID=? AND Status='ACTIVE'
                """, item.floor()).isEmpty()) {
            throw new IllegalArgumentException("Khu vực đã chọn không còn khả dụng.");
        }
    }

    private static Map<String, Object> lockEquipment(Connection c, int id) throws SQLException {
        return required(one(c, "SELECT EquipmentName AS name,Status AS status FROM dbo.Equipment WITH (UPDLOCK,HOLDLOCK) WHERE EquipmentID=?", id));
    }

    private static Map<String, Object> lockBed(Connection c, int id) throws SQLException {
        return required(one(c, """
                SELECT CONCAT(N'Giường ',b.BedNumber) AS name,
                       CONCAT(f.BuildingName,N' · Tầng ',f.FloorNumber,N' · Phòng ',r.RoomNumber) AS location,
                       b.Status AS status
                FROM dbo.Beds b WITH (UPDLOCK,HOLDLOCK)
                JOIN dbo.Rooms r ON r.RoomID=b.RoomID
                JOIN dbo.FacilityLocations f ON f.FloorID=r.FloorID
                WHERE b.BedID=?
                """, id));
    }

    private static boolean hasPendingIssue(Connection c, String assetType, int assetId) throws SQLException {
        return !one(c, """
                SELECT TOP (1) n.NotificationID AS id
                FROM dbo.Notifications n WITH (UPDLOCK,HOLDLOCK)
                CROSS APPLY (SELECT CASE WHEN ISJSON(n.Content)=1 THEN n.Content ELSE N'{}' END AS safeContent) safe
                WHERE n.NotificationType='EQUIPMENT_ISSUE'
                  AND COALESCE(JSON_VALUE(safe.safeContent,'$.resourceType'),'EQUIPMENT')=?
                  AND TRY_CONVERT(int,COALESCE(JSON_VALUE(safe.safeContent,'$.resourceId'),
                                                 JSON_VALUE(safe.safeContent,'$.equipmentId'),
                                                 JSON_VALUE(safe.safeContent,'$.bedId')))=?
                  AND JSON_VALUE(safe.safeContent,'$.issueStatus')='PENDING'
                """, assetType, assetId).isEmpty();
    }

    private static void permit(boolean allowed) {
        if (!allowed) {
            throw new SecurityException();
        }
    }

    private static Map<String, Object> required(Map<String, Object> data) {
        if (data.isEmpty()) {
            throw new NoSuchElementException();
        }
        return data;
    }
}

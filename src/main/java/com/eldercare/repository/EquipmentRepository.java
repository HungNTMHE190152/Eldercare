package com.eldercare.repository;

import com.eldercare.dto.EquipmentDetails;
import com.eldercare.model.Account;
import com.eldercare.model.Role;
import com.eldercare.utils.Database;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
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
                   e.Manufacturer AS manufacturer,e.Model AS model,e.SerialNumber AS serialNumber,
                   e.PurchaseDate AS purchaseDate,e.WarrantyExpiry AS warrantyExpiry,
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
                                WHEN e.Status='IN_USE' THEN N'Đang sử dụng' ELSE N'Sẵn sàng' END AS statusLabel,
                           CAST(NULL AS nvarchar(200)) AS residentName,CAST(NULL AS varchar(20)) AS bedStatus
                    FROM dbo.Equipment e LEFT JOIN dbo.Rooms r ON r.RoomID=e.RoomID
                    LEFT JOIN dbo.FacilityLocations l ON l.FloorID=COALESCE(r.FloorID,e.FloorID)
                    WHERE e.Status<>'RETIRED'
                      AND NOT EXISTS (SELECT 1 FROM dbo.Notifications n
                                      CROSS APPLY (SELECT CASE WHEN ISJSON(n.Content)=1 THEN n.Content ELSE N'{}' END AS safeContent) safe
                                      WHERE n.NotificationType='EQUIPMENT_ISSUE'
                                        AND COALESCE(JSON_VALUE(safe.safeContent,'$.resourceType'),'EQUIPMENT')='EQUIPMENT'
                                        AND TRY_CONVERT(int,COALESCE(JSON_VALUE(safe.safeContent,'$.resourceId'),JSON_VALUE(safe.safeContent,'$.equipmentId')))=e.EquipmentID
                                        AND JSON_VALUE(safe.safeContent,'$.issueStatus') IN ('PENDING','IN_PROGRESS','WAITING_INSPECTION'))
                    UNION ALL
                    SELECT 'BED',b.BedID,CONCAT(N'Giường ',b.BedNumber),N'Giường',
                           CONCAT(f.BuildingName,N' · Tầng ',f.FloorNumber,N' · Phòng ',r.RoomNumber),
                           CASE WHEN b.Status='OCCUPIED' THEN N'Đang có cư dân'
                                WHEN b.Status='RESERVED' THEN N'Đang giữ chỗ' ELSE N'Còn trống' END,
                           occ.residentName,b.Status
                    FROM dbo.Beds b JOIN dbo.Rooms r ON r.RoomID=b.RoomID
                    JOIN dbo.FacilityLocations f ON f.FloorID=r.FloorID
                    OUTER APPLY (
                        SELECT TOP (1) ep.FullName AS residentName
                        FROM dbo.ResidencyRecords rr JOIN dbo.ElderlyProfiles ep ON ep.ElderlyID=rr.ElderlyID
                        WHERE rr.BedID=b.BedID AND rr.Status IN ('RESERVED','ACTIVE','OCCUPIED')
                        ORDER BY rr.ResidencyID DESC
                    ) occ
                    WHERE NOT EXISTS (SELECT 1 FROM dbo.Notifications n
                                      CROSS APPLY (SELECT CASE WHEN ISJSON(n.Content)=1 THEN n.Content ELSE N'{}' END AS safeContent) safe
                                      WHERE n.NotificationType='EQUIPMENT_ISSUE'
                                        AND JSON_VALUE(safe.safeContent,'$.resourceType')='BED'
                                        AND TRY_CONVERT(int,JSON_VALUE(safe.safeContent,'$.resourceId'))=b.BedID
                                        AND JSON_VALUE(safe.safeContent,'$.issueStatus') IN ('PENDING','IN_PROGRESS','WAITING_INSPECTION'))
                    ORDER BY assetType,name,id
                    """);
        }
    }

    /** Staff reports unsafe or faulty equipment. It is taken out of service until a manager reviews it. */
    public void reportIssue(Account actor, int equipmentId, String severity, String details, String immediateAction)
            throws SQLException {
        permit(actor.role() == Role.STAFF || actor.role() == Role.MANAGER);
        validateIssueReport(severity, details, immediateAction);
        transaction(c -> {
            Map<String, Object> item = lockEquipment(c, equipmentId);
            if ("RETIRED".equals(item.get("status"))) {
                throw new IllegalStateException("Thiết bị đã ngừng sử dụng, không thể gửi báo cáo mới.");
            }
            if (hasOpenIssue(c, "EQUIPMENT", equipmentId)) {
                throw new IllegalStateException("Thiết bị đã có báo cáo đang được xử lý.");
            }
            int recipients = update(c, """
                    INSERT INTO dbo.Notifications (UserID,Title,Content,NotificationType)
                    SELECT u.UserID, N'Báo cáo thiết bị cần kiểm tra',
                           (SELECT CAST(? AS int) AS equipmentId, ? AS equipmentName,
                                   CAST(? AS int) AS reporterId, ? AS reporterName,
                                   ? AS severity, ? AS details, ? AS immediateAction, 'PENDING' AS issueStatus,
                                   'EQUIPMENT' AS resourceType, CAST(? AS int) AS resourceId,
                                   ? AS resourceName
                            FOR JSON PATH, WITHOUT_ARRAY_WRAPPER),
                           'EQUIPMENT_ISSUE'
                    FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID=u.RoleID
                    WHERE r.RoleName='Manager' AND u.Status='ACTIVE'
                    """, equipmentId, item.get("name"), actor.id(), actor.fullName(), severity,
                    details.strip(), immediateAction.strip(),
                    equipmentId, item.get("name"));
            if (recipients == 0) {
                throw new IllegalStateException("Chưa có tài khoản Manager đang hoạt động để nhận báo cáo.");
            }
            update(c, "UPDATE dbo.Equipment SET Status='OUT_OF_SERVICE' WHERE EquipmentID=?", equipmentId);
            return null;
        });
    }

    /** A bed report snapshots its resident and booking state; allocations stay blocked while its issue is open. */
    public void reportBedIssue(Account actor, int bedId, String severity, String details, String immediateAction)
            throws SQLException {
        permit(actor.role() == Role.STAFF || actor.role() == Role.MANAGER);
        validateIssueReport(severity, details, immediateAction);
        transaction(c -> {
            Map<String, Object> bed = lockBed(c, bedId);
            if (hasOpenIssue(c, "BED", bedId)) {
                throw new IllegalStateException("Giường đã có báo cáo đang được xử lý.");
            }
            int recipients = update(c, """
                    INSERT INTO dbo.Notifications (UserID,Title,Content,NotificationType)
                    SELECT u.UserID, N'Báo cáo giường cần sửa chữa',
                           (SELECT CAST(? AS int) AS bedId, 'BED' AS resourceType,
                                   CAST(? AS int) AS resourceId, ? AS resourceName,
                                   ? AS resourceLocation, CAST(? AS int) AS reporterId,
                                   ? AS reporterName, ? AS residentName, ? AS bedStatus,
                                   ? AS severity, ? AS details, ? AS immediateAction, 'PENDING' AS issueStatus
                            FOR JSON PATH, WITHOUT_ARRAY_WRAPPER),
                           'EQUIPMENT_ISSUE'
                    FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID=u.RoleID
                    WHERE r.RoleName='Manager' AND u.Status='ACTIVE'
                    """, bedId, bedId, bed.get("name"), bed.get("location"), actor.id(), actor.fullName(),
                    bed.get("residentName"), bed.get("status"), severity, details.strip(), immediateAction.strip());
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
                           JSON_VALUE(n.jsonContent,'$.residentName') AS residentAtReport,
                           bedOccupant.residentName AS currentResidentName,
                           JSON_VALUE(n.jsonContent,'$.bedStatus') AS reportedBedStatus,
                           b.Status AS bedStatus,
                           JSON_VALUE(n.jsonContent,'$.severity') AS severity,
                           JSON_VALUE(n.jsonContent,'$.details') AS details,
                           JSON_VALUE(n.jsonContent,'$.immediateAction') AS immediateAction,
                           JSON_VALUE(n.jsonContent,'$.issueStatus') AS issueStatus,
                           JSON_VALUE(n.jsonContent,'$.repairParty') AS repairParty,
                           JSON_VALUE(n.jsonContent,'$.expectedCompletion') AS expectedCompletion,
                           JSON_VALUE(n.jsonContent,'$.actionPlan') AS actionPlan,
                           JSON_VALUE(n.jsonContent,'$.relocationPlan') AS relocationPlan,
                           JSON_VALUE(n.jsonContent,'$.repairNotes') AS repairNotes,
                           JSON_VALUE(n.jsonContent,'$.inspectionNotes') AS inspectionNotes,
                           JSON_VALUE(n.jsonContent,'$.inspectionBy') AS inspectionBy,
                           JSON_VALUE(n.jsonContent,'$.inspectionAt') AS inspectionAt,
                           JSON_VALUE(n.jsonContent,'$.acceptedBy') AS acceptedBy,
                           JSON_VALUE(n.jsonContent,'$.acceptedAt') AS acceptedAt,
                           JSON_VALUE(n.jsonContent,'$.repairedBy') AS repairedBy,
                           JSON_VALUE(n.jsonContent,'$.repairedAt') AS repairedAt,
                           CASE WHEN COALESCE(JSON_VALUE(n.jsonContent,'$.resourceType'),'EQUIPMENT')='BED' THEN N'Giường' ELSE e.Category END AS category,
                           CASE WHEN COALESCE(JSON_VALUE(n.jsonContent,'$.resourceType'),'EQUIPMENT')='BED' THEN 'WAITING_REPAIR'
                                WHEN e.Status='MAINTENANCE' THEN 'OUT_OF_SERVICE' ELSE e.Status END AS displayStatus
                    FROM IssueRows n
                    LEFT JOIN dbo.Equipment e ON COALESCE(JSON_VALUE(n.jsonContent,'$.resourceType'),'EQUIPMENT')='EQUIPMENT'
                         AND e.EquipmentID=TRY_CONVERT(int,COALESCE(JSON_VALUE(n.jsonContent,'$.resourceId'),JSON_VALUE(n.jsonContent,'$.equipmentId')))
                    LEFT JOIN dbo.Rooms er ON er.RoomID=e.RoomID
                    LEFT JOIN dbo.FacilityLocations ef ON ef.FloorID=COALESCE(er.FloorID,e.FloorID)
                    LEFT JOIN dbo.Beds b ON JSON_VALUE(n.jsonContent,'$.resourceType')='BED'
                         AND b.BedID=TRY_CONVERT(int,COALESCE(JSON_VALUE(n.jsonContent,'$.resourceId'),JSON_VALUE(n.jsonContent,'$.bedId')))
                    LEFT JOIN dbo.Rooms r ON r.RoomID=b.RoomID
                    LEFT JOIN dbo.FacilityLocations f ON f.FloorID=r.FloorID
                    OUTER APPLY (
                        SELECT TOP (1) ep.FullName AS residentName
                        FROM dbo.ResidencyRecords rr JOIN dbo.ElderlyProfiles ep ON ep.ElderlyID=rr.ElderlyID
                        WHERE rr.BedID=b.BedID AND rr.Status IN ('RESERVED','ACTIVE','OCCUPIED')
                        ORDER BY rr.ResidencyID DESC
                    ) bedOccupant
                    WHERE JSON_VALUE(n.jsonContent,'$.issueStatus') IN ('PENDING','IN_PROGRESS','WAITING_INSPECTION')
                    ORDER BY CASE JSON_VALUE(n.jsonContent,'$.severity')
                                  WHEN 'CRITICAL' THEN 0 WHEN 'HIGH' THEN 1 WHEN 'MEDIUM' THEN 2 ELSE 3 END,
                             n.CreatedAt,n.NotificationID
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
                           JSON_VALUE(n.jsonContent,'$.residentName') AS residentName,
                           JSON_VALUE(n.jsonContent,'$.severity') AS severity,
                           JSON_VALUE(n.jsonContent,'$.details') AS details,
                           JSON_VALUE(n.jsonContent,'$.immediateAction') AS immediateAction,
                           JSON_VALUE(n.jsonContent,'$.repairParty') AS repairParty,
                           JSON_VALUE(n.jsonContent,'$.expectedCompletion') AS expectedCompletion,
                           JSON_VALUE(n.jsonContent,'$.actionPlan') AS actionPlan,
                           JSON_VALUE(n.jsonContent,'$.relocationPlan') AS relocationPlan,
                           JSON_VALUE(n.jsonContent,'$.repairNotes') AS repairNotes,
                           JSON_VALUE(n.jsonContent,'$.inspectionNotes') AS inspectionNotes,
                           JSON_VALUE(n.jsonContent,'$.inspectionBy') AS inspectionBy,
                           JSON_VALUE(n.jsonContent,'$.inspectionAt') AS inspectionAt,
                           JSON_VALUE(n.jsonContent,'$.acceptedAt') AS acceptedAt,
                           JSON_VALUE(n.jsonContent,'$.repairedAt') AS repairedAt,
                           JSON_VALUE(n.jsonContent,'$.resolution') AS resolution,
                           JSON_VALUE(n.jsonContent,'$.resolvedBy') AS resolvedBy,
                           JSON_VALUE(n.jsonContent,'$.acceptedBy') AS acceptedBy,
                           JSON_VALUE(n.jsonContent,'$.resolvedAt') AS resolvedAt,
                           JSON_VALUE(n.jsonContent,'$.resolvedStatus') AS resolvedStatus
                    FROM IssueRows n
                     LEFT JOIN dbo.Equipment e ON COALESCE(JSON_VALUE(n.jsonContent,'$.resourceType'),'EQUIPMENT')='EQUIPMENT'
                          AND e.EquipmentID=TRY_CONVERT(int,COALESCE(JSON_VALUE(n.jsonContent,'$.resourceId'),JSON_VALUE(n.jsonContent,'$.equipmentId')))
                     LEFT JOIN dbo.Rooms er ON er.RoomID=e.RoomID
                     LEFT JOIN dbo.FacilityLocations ef ON ef.FloorID=COALESCE(er.FloorID,e.FloorID)
                    LEFT JOIN dbo.Beds b ON JSON_VALUE(n.jsonContent,'$.resourceType')='BED'
                         AND b.BedID=TRY_CONVERT(int,COALESCE(JSON_VALUE(n.jsonContent,'$.resourceId'),JSON_VALUE(n.jsonContent,'$.bedId')))
                    LEFT JOIN dbo.Rooms r ON r.RoomID=b.RoomID
                    LEFT JOIN dbo.FacilityLocations f ON f.FloorID=r.FloorID
                    WHERE JSON_VALUE(n.jsonContent,'$.issueStatus')='RESOLVED'
                    ORDER BY n.CreatedAt DESC,n.NotificationID DESC
                    """, managerId);
        }
    }

    /** Manager triages a report, records responsibility and blocks repair until a reported bed is made safe. */
    public void acceptIssue(Account actor, int notificationId, String repairParty, String expectedCompletion,
                            String actionPlan, String relocationPlan, boolean residentSafetyConfirmed)
            throws SQLException {
        permit(actor.role() == Role.MANAGER);
        String party = requiredText(repairParty, 160, "Ghi người hoặc đơn vị phụ trách sửa chữa.");
        String plan = requiredText(actionPlan, 1500, "Ghi phương án xử lý và mức độ an toàn.");
        String destination = optionalText(relocationPlan, 500, "Thông tin bố trí an toàn không được vượt 500 ký tự.");
        String dueDate = expectedCompletion == null || expectedCompletion.isBlank() ? null : expectedCompletion.strip();
        if (dueDate != null) {
            try {
                if (dueDate.length() != 10 || LocalDate.parse(dueDate).isBefore(LocalDate.now())) {
                    throw new IllegalArgumentException("Ngày dự kiến hoàn tất phải là hôm nay hoặc một ngày trong tương lai.");
                }
            } catch (java.time.format.DateTimeParseException exception) {
                throw new IllegalArgumentException("Ngày dự kiến hoàn tất không hợp lệ.");
            }
        }
        transaction(c -> {
            Map<String, Object> issue = lockIssue(c, notificationId, actor.id());
            requireIssueStatus(issue, "PENDING");
            String assetType = Objects.toString(issue.get("assetType"), "EQUIPMENT");
            if ("BED".equals(assetType)) {
                Map<String, Object> bed = lockBed(c, ((Number) issue.get("assetId")).intValue());
                String bedStatus = Objects.toString(bed.get("status"), "");
                String reportedBedStatus = Objects.toString(issue.get("bedStatus"), "");
                boolean relocationRequired = issue.get("residentName") != null || "OCCUPIED".equals(reportedBedStatus)
                        || "RESERVED".equals(reportedBedStatus) || bed.get("residentName") != null
                        || "OCCUPIED".equals(bedStatus) || "RESERVED".equals(bedStatus);
                if (relocationRequired && (!residentSafetyConfirmed || destination == null || destination.isBlank())) {
                    throw new IllegalArgumentException("Giường đang có người già hoặc đã giữ chỗ. Hãy ghi vị trí thay thế và xác nhận đã bố trí an toàn trước khi sửa.");
                }
                if (relocationRequired && (bed.get("residentName") != null || "OCCUPIED".equals(bedStatus)
                        || "RESERVED".equals(bedStatus))) {
                    throw new IllegalStateException("Chưa thể bắt đầu sửa: giường vẫn có người hoặc giữ chỗ. Hãy chuyển người già hoặc xử lý giữ chỗ trong luồng lưu trú trước, rồi quay lại tiếp nhận báo cáo.");
                }
            }
            int changed = update(c, """
                    UPDATE n
                    SET Content=JSON_MODIFY(JSON_MODIFY(JSON_MODIFY(JSON_MODIFY(JSON_MODIFY(JSON_MODIFY(JSON_MODIFY(JSON_MODIFY(
                                   n.Content,'$.issueStatus','IN_PROGRESS'),'$.repairParty',?), '$.expectedCompletion',?),
                                   '$.actionPlan',?), '$.relocationPlan',?), '$.residentSafetyConfirmed',?),
                                   '$.acceptedBy',?), '$.acceptedAt',CONVERT(nvarchar(30),SYSDATETIME(),126)),IsRead=1
                    FROM dbo.Notifications n
                    CROSS APPLY (SELECT CASE WHEN ISJSON(n.Content)=1 THEN n.Content ELSE N'{}' END AS safeContent) safe
                    WHERE n.NotificationType='EQUIPMENT_ISSUE'
                      AND COALESCE(JSON_VALUE(safe.safeContent,'$.resourceType'),'EQUIPMENT')=?
                      AND TRY_CONVERT(int,COALESCE(JSON_VALUE(safe.safeContent,'$.resourceId'),JSON_VALUE(safe.safeContent,'$.equipmentId'),JSON_VALUE(safe.safeContent,'$.bedId')))=?
                      AND JSON_VALUE(safe.safeContent,'$.issueStatus')='PENDING'
                    """, party, dueDate, plan, destination, residentSafetyConfirmed, actor.fullName(),
                    assetType, issue.get("assetId"));
            requireRows(changed);
            return null;
        });
    }

    /** Records the repair work and moves the issue to a separate safety inspection step. */
    public void completeRepair(Account actor, int notificationId, String repairNotes) throws SQLException {
        permit(actor.role() == Role.MANAGER);
        String notes = requiredText(repairNotes, 1500, "Ghi lại công việc sửa chữa hoặc kết quả kiểm tra.");
        transaction(c -> {
            Map<String, Object> issue = lockIssue(c, notificationId, actor.id());
            requireIssueStatus(issue, "IN_PROGRESS");
            int changed = update(c, """
                    UPDATE n
                    SET Content=JSON_MODIFY(JSON_MODIFY(JSON_MODIFY(JSON_MODIFY(n.Content,'$.issueStatus','WAITING_INSPECTION'),
                                   '$.repairNotes',?), '$.repairedBy',?),
                                   '$.repairedAt',CONVERT(nvarchar(30),SYSDATETIME(),126)),IsRead=1
                    FROM dbo.Notifications n
                    CROSS APPLY (SELECT CASE WHEN ISJSON(n.Content)=1 THEN n.Content ELSE N'{}' END AS safeContent) safe
                    WHERE n.NotificationType='EQUIPMENT_ISSUE'
                      AND COALESCE(JSON_VALUE(safe.safeContent,'$.resourceType'),'EQUIPMENT')=?
                      AND TRY_CONVERT(int,COALESCE(JSON_VALUE(safe.safeContent,'$.resourceId'),JSON_VALUE(safe.safeContent,'$.equipmentId'),JSON_VALUE(safe.safeContent,'$.bedId')))=?
                      AND JSON_VALUE(safe.safeContent,'$.issueStatus')='IN_PROGRESS'
                    """, notes, actor.fullName(), issue.get("assetType"), issue.get("assetId"));
            requireRows(changed);
            return null;
        });
    }

    /** A failed safety check returns the incident to repair without releasing the asset. */
    public void retryRepair(Account actor, int notificationId, String inspectionNotes) throws SQLException {
        permit(actor.role() == Role.MANAGER);
        String notes = requiredText(inspectionNotes, 1500, "Ghi hạng mục chưa đạt để tiếp tục sửa chữa.");
        transaction(c -> {
            Map<String, Object> issue = lockIssue(c, notificationId, actor.id());
            requireIssueStatus(issue, "WAITING_INSPECTION");
            int changed = update(c, """
                    UPDATE n
                    SET Content=JSON_MODIFY(JSON_MODIFY(JSON_MODIFY(JSON_MODIFY(n.Content,'$.issueStatus','IN_PROGRESS'),
                                   '$.inspectionNotes',?), '$.inspectionBy',?),
                                   '$.inspectionAt',CONVERT(nvarchar(30),SYSDATETIME(),126)),IsRead=1
                    FROM dbo.Notifications n
                    CROSS APPLY (SELECT CASE WHEN ISJSON(n.Content)=1 THEN n.Content ELSE N'{}' END AS safeContent) safe
                    WHERE n.NotificationType='EQUIPMENT_ISSUE'
                      AND COALESCE(JSON_VALUE(safe.safeContent,'$.resourceType'),'EQUIPMENT')=?
                      AND TRY_CONVERT(int,COALESCE(JSON_VALUE(safe.safeContent,'$.resourceId'),JSON_VALUE(safe.safeContent,'$.equipmentId'),JSON_VALUE(safe.safeContent,'$.bedId')))=?
                      AND JSON_VALUE(safe.safeContent,'$.issueStatus')='WAITING_INSPECTION'
                    """, notes, actor.fullName(), issue.get("assetType"), issue.get("assetId"));
            requireRows(changed);
            return null;
        });
    }

    /** Only after a separate verification does the asset return to its chosen usable state. */
    public void verifyIssue(Account actor, int notificationId, String finalStatus, String resolution)
            throws SQLException {
        permit(actor.role() == Role.MANAGER);
        String note = requiredText(resolution, 1000, "Ghi kết quả kiểm tra an toàn trước khi đóng báo cáo.");
        transaction(c -> {
            Map<String, Object> issue = lockIssue(c, notificationId, actor.id());
            requireIssueStatus(issue, "WAITING_INSPECTION");
            String assetType = Objects.toString(issue.get("assetType"), "EQUIPMENT");
            if ("BED".equals(assetType)) {
                if (!"BED_REPAIRED".equals(finalStatus)) {
                    throw new IllegalArgumentException("Chỉ xác nhận giường sau khi đã sửa và kiểm tra an toàn.");
                }
                lockBed(c, ((Number) issue.get("assetId")).intValue());
            } else {
                if (!EDITABLE_STATUS.contains(finalStatus)) {
                    throw new IllegalArgumentException("Chọn trạng thái thiết bị sau khi kiểm tra.");
                }
                lockEquipment(c, ((Number) issue.get("assetId")).intValue());
                if (update(c, "UPDATE dbo.Equipment SET Status=? WHERE EquipmentID=?", finalStatus,
                        issue.get("assetId")) != 1) {
                    throw new IllegalStateException("Không thể cập nhật trạng thái thiết bị.");
                }
            }
            int changed = update(c, """
                    UPDATE n
                    SET Content=JSON_MODIFY(JSON_MODIFY(JSON_MODIFY(JSON_MODIFY(JSON_MODIFY(n.Content,'$.issueStatus','RESOLVED'),
                                   '$.resolution',?), '$.resolvedBy',?), '$.resolvedStatus',?),
                                   '$.resolvedAt',CONVERT(nvarchar(30),SYSDATETIME(),126)),IsRead=1
                    FROM dbo.Notifications n
                    CROSS APPLY (SELECT CASE WHEN ISJSON(n.Content)=1 THEN n.Content ELSE N'{}' END AS safeContent) safe
                    WHERE n.NotificationType='EQUIPMENT_ISSUE'
                      AND COALESCE(JSON_VALUE(safe.safeContent,'$.resourceType'),'EQUIPMENT')=?
                      AND TRY_CONVERT(int,COALESCE(JSON_VALUE(safe.safeContent,'$.resourceId'),JSON_VALUE(safe.safeContent,'$.equipmentId'),JSON_VALUE(safe.safeContent,'$.bedId')))=?
                      AND JSON_VALUE(safe.safeContent,'$.issueStatus')='WAITING_INSPECTION'
                    """, note, actor.fullName(), finalStatus, assetType, issue.get("assetId"));
            requireRows(changed);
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
            validateDetails(item);
            validateLocation(c, item);
            if (!EDITABLE_STATUS.contains(item.status())) {
                throw new IllegalArgumentException("Trạng thái thiết bị không hợp lệ.");
            }
            ensureSerialAvailable(c, item.serialNumber(), id);
            return persist(c, id, item);
        });
    }

    /** Permanently remove an equipment record after checking its current state and open reports. */
    public void delete(Account actor, int equipmentId) throws SQLException {
        permit(actor.role() == Role.MANAGER);
        transaction(c -> {
            Map<String, Object> item = lockEquipment(c, equipmentId);
            if ("IN_USE".equals(item.get("status"))) {
                throw new IllegalStateException("Thiết bị đang được sử dụng. Hãy đổi trạng thái sang Ngừng sử dụng trước khi xóa.");
            }
            if (hasOpenIssue(c, "EQUIPMENT", equipmentId)) {
                throw new IllegalStateException("Thiết bị còn báo cáo hỏng đang chờ xử lý; hãy xử lý báo cáo trước khi xóa.");
            }
            update(c, "DELETE FROM dbo.Equipment WHERE EquipmentID=?", equipmentId);
            return null;
        });
    }

    /** Save all validated spreadsheet rows together so an import cannot be partially applied. */
    public int importBatch(Account actor, List<EquipmentDetails> items) throws SQLException {
        permit(actor.role() == Role.MANAGER);
        if (items == null || items.isEmpty()) {
            throw new IllegalArgumentException("File không có thiết bị nào để nhập.");
        }
        return transaction(c -> {
            for (EquipmentDetails item : items) {
                validateDetails(item);
                validateLocation(c, item);
                if (!EDITABLE_STATUS.contains(item.status())) {
                    throw new IllegalArgumentException("Trạng thái thiết bị không hợp lệ.");
                }
                ensureSerialAvailable(c, item.serialNumber(), null);
                persist(c, null, item);
            }
            return items.size();
        });
    }

    private static int persist(Connection c, Integer id, EquipmentDetails item) throws SQLException {
        if (id == null) {
            return insert(c, """
                    INSERT INTO dbo.Equipment
                        (EquipmentName,Category,Manufacturer,Model,SerialNumber,PurchaseDate,WarrantyExpiry,FloorID,RoomID,Status)
                    OUTPUT inserted.EquipmentID VALUES (?,?,?,?,?,?,?,?,?,?)
                    """, item.name(), item.category(), item.manufacturer(), item.model(), item.serialNumber(),
                    item.purchaseDate(), item.warrantyExpiry(), item.floor(), item.room(), item.status());
        }
        update(c, """
                UPDATE dbo.Equipment
                SET EquipmentName=?,Category=?,Manufacturer=?,Model=?,SerialNumber=?,PurchaseDate=?,WarrantyExpiry=?,
                    FloorID=?,RoomID=?,Status=?
                WHERE EquipmentID=?
                """, item.name(), item.category(), item.manufacturer(), item.model(), item.serialNumber(),
                item.purchaseDate(), item.warrantyExpiry(), item.floor(), item.room(), item.status(), id);
        return id;
    }

    private static void validateDetails(EquipmentDetails item) {
        if (item.name() == null || item.name().isBlank() || item.name().length() > 149
                || item.category() == null || item.category().isBlank() || item.category().length() > 80) {
            throw new IllegalArgumentException("Tên thiết bị phải dưới 150 ký tự và nhóm thiết bị tối đa 80 ký tự.");
        }
        if (length(item.manufacturer()) > 120 || length(item.model()) > 120 || length(item.serialNumber()) > 100) {
            throw new IllegalArgumentException("Hãng/model tối đa 120 ký tự, số serial tối đa 100 ký tự.");
        }
        if (item.purchaseDate() != null && item.warrantyExpiry() != null
                && item.warrantyExpiry().isBefore(item.purchaseDate())) {
            throw new IllegalArgumentException("Hạn bảo hành không được trước ngày mua.");
        }
    }

    private static int length(String value) {
        return value == null ? 0 : value.length();
    }

    private static void ensureSerialAvailable(Connection c, String serialNumber, Integer excludingId) throws SQLException {
        if (serialNumber == null || serialNumber.isBlank()) {
            return;
        }
        var duplicate = excludingId == null
                ? one(c, "SELECT EquipmentID AS id FROM dbo.Equipment WITH (UPDLOCK,HOLDLOCK) WHERE SerialNumber=?", serialNumber)
                : one(c, "SELECT EquipmentID AS id FROM dbo.Equipment WITH (UPDLOCK,HOLDLOCK) WHERE SerialNumber=? AND EquipmentID<>?", serialNumber, excludingId);
        if (!duplicate.isEmpty()) {
            throw new IllegalArgumentException("Số serial đã tồn tại: " + serialNumber);
        }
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
                       b.Status AS status,occupant.residentName AS residentName
                FROM dbo.Beds b WITH (UPDLOCK,HOLDLOCK)
                JOIN dbo.Rooms r ON r.RoomID=b.RoomID
                JOIN dbo.FacilityLocations f ON f.FloorID=r.FloorID
                OUTER APPLY (
                    SELECT TOP (1) ep.FullName AS residentName
                    FROM dbo.ResidencyRecords rr JOIN dbo.ElderlyProfiles ep ON ep.ElderlyID=rr.ElderlyID
                    WHERE rr.BedID=b.BedID AND rr.Status IN ('RESERVED','ACTIVE','OCCUPIED')
                    ORDER BY rr.ResidencyID DESC
                ) occupant
                WHERE b.BedID=?
                """, id));
    }

    private static Map<String, Object> lockIssue(Connection c, int notificationId, int managerId) throws SQLException {
        return required(one(c, """
                SELECT COALESCE(JSON_VALUE(safe.safeContent,'$.resourceType'),'EQUIPMENT') AS assetType,
                       TRY_CONVERT(int,COALESCE(JSON_VALUE(safe.safeContent,'$.resourceId'),
                                                  JSON_VALUE(safe.safeContent,'$.equipmentId'),
                                                  JSON_VALUE(safe.safeContent,'$.bedId'))) AS assetId,
                       JSON_VALUE(safe.safeContent,'$.issueStatus') AS status,
                       JSON_VALUE(safe.safeContent,'$.residentName') AS residentName,
                       JSON_VALUE(safe.safeContent,'$.bedStatus') AS bedStatus
                FROM dbo.Notifications n WITH (UPDLOCK,HOLDLOCK)
                CROSS APPLY (SELECT CASE WHEN ISJSON(n.Content)=1 THEN n.Content ELSE N'{}' END AS safeContent) safe
                WHERE n.NotificationID=? AND n.UserID=? AND n.NotificationType='EQUIPMENT_ISSUE'
                """, notificationId, managerId));
    }

    private static void requireIssueStatus(Map<String, Object> issue, String expected) {
        if (!expected.equals(issue.get("status")) || !(issue.get("assetId") instanceof Number)) {
            throw new IllegalStateException("Báo cáo đã được cập nhật hoặc không còn ở bước xử lý này.");
        }
    }

    private static void validateIssueReport(String severity, String details, String immediateAction) {
        if (severity == null || !Set.of("LOW", "MEDIUM", "HIGH", "CRITICAL").contains(severity)) {
            throw new IllegalArgumentException("Chọn mức độ ảnh hưởng hợp lệ.");
        }
        requiredText(details, 2000, "Mô tả rõ dấu hiệu hỏng và thời điểm phát hiện.");
        requiredText(immediateAction, 1000, "Ghi biện pháp an toàn tạm thời, ví dụ ngừng sử dụng hoặc cảnh báo.");
    }

    private static String requiredText(String value, int maxLength, String error) {
        String clean = value == null ? "" : value.strip();
        if (clean.isBlank() || clean.length() > maxLength) {
            throw new IllegalArgumentException(error);
        }
        return clean;
    }

    private static String optionalText(String value, int maxLength, String error) {
        String clean = value == null ? "" : value.strip();
        if (clean.length() > maxLength) {
            throw new IllegalArgumentException(error);
        }
        return clean.isEmpty() ? null : clean;
    }

    private static void requireRows(int changed) {
        if (changed == 0) {
            throw new IllegalStateException("Báo cáo vừa được cập nhật ở tài khoản quản lý khác. Tải lại danh sách.");
        }
    }

    private static boolean hasOpenIssue(Connection c, String assetType, int assetId) throws SQLException {
        return !one(c, """
                SELECT TOP (1) n.NotificationID AS id
                FROM dbo.Notifications n WITH (UPDLOCK,HOLDLOCK)
                CROSS APPLY (SELECT CASE WHEN ISJSON(n.Content)=1 THEN n.Content ELSE N'{}' END AS safeContent) safe
                WHERE n.NotificationType='EQUIPMENT_ISSUE'
                  AND COALESCE(JSON_VALUE(safe.safeContent,'$.resourceType'),'EQUIPMENT')=?
                  AND TRY_CONVERT(int,COALESCE(JSON_VALUE(safe.safeContent,'$.resourceId'),
                                                 JSON_VALUE(safe.safeContent,'$.equipmentId'),
                                                 JSON_VALUE(safe.safeContent,'$.bedId')))=?
                  AND JSON_VALUE(safe.safeContent,'$.issueStatus') IN ('PENDING','IN_PROGRESS','WAITING_INSPECTION')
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

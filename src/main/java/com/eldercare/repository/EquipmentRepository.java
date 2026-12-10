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
import java.util.Set;

import static com.eldercare.utils.Jdbc.insert;
import static com.eldercare.utils.Jdbc.one;
import static com.eldercare.utils.Jdbc.rows;
import static com.eldercare.utils.Jdbc.transaction;
import static com.eldercare.utils.Jdbc.update;

public final class EquipmentRepository {
    private static final String INVENTORY = """
            SELECT e.EquipmentID AS id,e.EquipmentName AS name,e.Category AS category,e.Status AS status,
                   e.FloorID AS floorId,e.RoomID AS roomId,m.MaintenanceID AS ticket,m.Status AS ticketStatus,
                   m.AssignedTo AS assignee,u.FullName AS assigneeName,
                   CASE WHEN l.FloorID IS NOT NULL THEN CONCAT(l.BuildingName,N' · Tầng ',l.FloorNumber,
                        CASE WHEN r.RoomID IS NULL THEN N'' ELSE CONCAT(N' · Phòng ',r.RoomNumber) END)
                        END AS location
            FROM dbo.Equipment e LEFT JOIN dbo.Rooms r ON r.RoomID=e.RoomID
            LEFT JOIN dbo.FacilityLocations l ON l.FloorID=COALESCE(r.FloorID,e.FloorID)
            LEFT JOIN dbo.EquipmentMaintenance m ON m.EquipmentID=e.EquipmentID AND m.ClosedAt IS NULL
            LEFT JOIN dbo.Users u ON u.UserID=m.AssignedTo
            """;
    private static final Set<String> WORKING = Set.of("AVAILABLE", "IN_USE");
    private static final Set<String> EDITABLE_STATUS = Set.of("AVAILABLE", "IN_USE", "OUT_OF_SERVICE", "RETIRED");

    public List<Map<String, Object>> inventory() throws SQLException {
        try (var c = Database.connect()) {
            return rows(c, INVENTORY + " ORDER BY CASE WHEN m.MaintenanceID IS NULL THEN 1 ELSE 0 END,e.EquipmentName,e.EquipmentID");
        }
    }

    public Map<String, Object> detail(int id) throws SQLException {
        try (var c = Database.connect()) {
            var equipment = required(one(c, INVENTORY + " WHERE e.EquipmentID=?", id));
            equipment.put("history", rows(c, """
                    SELECT m.MaintenanceID AS ticket,h.EventType AS event,h.Note AS note,
                           CONVERT(varchar(16),DATEADD(HOUR,7,h.EventAt),120) AS happened,
                           a.FullName AS actor,u.FullName AS assignedName
                    FROM dbo.EquipmentMaintenance m JOIN dbo.EquipmentMaintenanceHistory h ON h.MaintenanceID=m.MaintenanceID
                    JOIN dbo.Users a ON a.UserID=h.ActorID LEFT JOIN dbo.Users u ON u.UserID=h.AssignedTo
                    WHERE m.EquipmentID=? ORDER BY h.EventID DESC
                    """, id));
            return equipment;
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
                    """), "staff", rows(c, """
                    SELECT u.UserID AS id,u.FullName AS name,u.Email AS email FROM dbo.Users u
                    JOIN dbo.Roles r ON r.RoleID=u.RoleID WHERE r.RoleName='Staff' AND u.Status='ACTIVE'
                    ORDER BY u.FullName,u.UserID
                    """));
        }
    }

    public int save(Account actor, Integer id, EquipmentDetails item) throws SQLException {
        permit(actor.role() == Role.MANAGER);
        return transaction(c -> {
            if (id != null) {
                lockEquipment(c, id);
                if (!openWork(c, id).isEmpty()) {
                    throw new IllegalStateException("Hoàn tất phiếu bảo trì trước khi thay đổi thiết bị.");
                }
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

    public void process(Account actor, int equipment, String action, String note, Integer assigned) throws SQLException {
        transaction(c -> {
            var item = lockEquipment(c, equipment);
            var work = openWork(c, equipment);
            if ("report".equals(action)) {
                permit(actor.role() == Role.STAFF);
                if (!work.isEmpty() || !WORKING.contains(item.get("status"))) {
                    throw new IllegalStateException("Thiết bị đang ngừng sử dụng hoặc đã có phiếu sự cố.");
                }
                int ticket = insert(c, """
                        INSERT INTO dbo.EquipmentMaintenance (EquipmentID,ReportedBy,Status,RestoreStatus)
                        OUTPUT inserted.MaintenanceID VALUES (?,?,'REPORTED',?)
                        """, equipment, actor.id(), item.get("status"));
                status(c, equipment, "OUT_OF_SERVICE");
                history(c, ticket, actor.id(), null, "REPORT", note);
                return null;
            }
            if (work.isEmpty()) {
                throw new IllegalStateException("Phiếu bảo trì đã đóng hoặc chưa được lập.");
            }
            int ticket = (Integer) work.get("id");
            switch (action) {
                case "assign" -> {
                    permit(actor.role() == Role.MANAGER);
                    requireState(work, "REPORTED", "ASSIGNED");
                    if (one(c, """
                            SELECT u.UserID FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID=u.RoleID
                            WHERE u.UserID=? AND r.RoleName='Staff' AND u.Status='ACTIVE'
                            """, assigned).isEmpty()) {
                        throw new IllegalArgumentException("Chọn một nhân viên đang hoạt động.");
                    }
                    update(c, "UPDATE dbo.EquipmentMaintenance SET AssignedTo=?,Status='ASSIGNED' WHERE MaintenanceID=?", assigned, ticket);
                    status(c, equipment, "MAINTENANCE");
                    history(c, ticket, actor.id(), assigned, "ASSIGN", note);
                    notifyAssigned(c, assigned, equipment, "Bạn được giao xử lý sự cố thiết bị");
                }
                case "repair" -> {
                    permit(actor.role() == Role.STAFF && Integer.valueOf(actor.id()).equals(work.get("assigned")));
                    requireState(work, "ASSIGNED");
                    update(c, "UPDATE dbo.EquipmentMaintenance SET Status='REVIEW' WHERE MaintenanceID=?", ticket);
                    history(c, ticket, actor.id(), null, "REPAIR", note);
                }
                case "rework" -> {
                    permit(actor.role() == Role.MANAGER);
                    requireState(work, "REVIEW");
                    update(c, "UPDATE dbo.EquipmentMaintenance SET Status='ASSIGNED' WHERE MaintenanceID=?", ticket);
                    history(c, ticket, actor.id(), null, "REWORK", note);
                    notifyAssigned(c, (Integer) work.get("assigned"), equipment, "Thiết bị cần sửa chữa lại");
                }
                case "approve" -> {
                    permit(actor.role() == Role.MANAGER);
                    requireState(work, "REVIEW");
                    update(c, """
                            UPDATE dbo.EquipmentMaintenance SET Status='COMPLETED',ClosedAt=SYSUTCDATETIME() WHERE MaintenanceID=?
                            """, ticket);
                    status(c, equipment, (String) work.get("previousStatus"));
                    history(c, ticket, actor.id(), null, "APPROVE", note);
                }
                default -> throw new IllegalArgumentException("Thao tác không hợp lệ.");
            }
            return null;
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
        return required(one(c, "SELECT Status AS status FROM dbo.Equipment WITH (UPDLOCK,HOLDLOCK) WHERE EquipmentID=?", id));
    }

    private static Map<String, Object> openWork(Connection c, int id) throws SQLException {
        return one(c, """
                SELECT MaintenanceID AS id,Status AS status,AssignedTo AS assigned,RestoreStatus AS previousStatus
                FROM dbo.EquipmentMaintenance WHERE EquipmentID=? AND ClosedAt IS NULL
                """, id);
    }

    private static void history(Connection c, int id, int actor, Integer assigned, String event, String note) throws SQLException {
        update(c, """
                INSERT INTO dbo.EquipmentMaintenanceHistory (MaintenanceID,ActorID,AssignedTo,EventType,Note) VALUES (?,?,?,?,?)
                """, id, actor, assigned, event, note);
    }

    private static void notifyAssigned(Connection c, int employee, int equipment, String title) throws SQLException {
        update(c, "INSERT INTO dbo.Notifications (UserID,Title,Content,NotificationType) VALUES (?,?,?,'EQUIPMENT')",
                employee, title, "Mở thiết bị #" + equipment + " trong mục Thiết bị để xem công việc.");
    }

    private static void status(Connection c, int equipment, String state) throws SQLException {
        update(c, "UPDATE dbo.Equipment SET Status=? WHERE EquipmentID=?", state, equipment);
    }

    private static void requireState(Map<String, Object> ticket, String... expected) {
        if (!List.of(expected).contains(ticket.get("status"))) {
            throw new IllegalStateException("Phiếu bảo trì đã thay đổi hoặc chưa đến bước này.");
        }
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

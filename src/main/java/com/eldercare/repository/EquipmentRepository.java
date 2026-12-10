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
            return rows(c, INVENTORY + " ORDER BY e.EquipmentName,e.EquipmentID");
        }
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
        return required(one(c, "SELECT Status AS status FROM dbo.Equipment WITH (UPDLOCK,HOLDLOCK) WHERE EquipmentID=?", id));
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

package com.eldercare.repository;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import static com.eldercare.utils.Jdbc.rows;

/**
 * SQL for the public pages: room types, services, buildings, equipment and doctor specialties.
 */
public final class CatalogRepository {

    public List<Map<String, Object>> roomTypes(Connection connection) throws SQLException {
        return rows(connection, """
                SELECT RoomType AS type, Quality AS quality, DisplayName AS displayName,
                       SuggestedBeds AS suggestedBeds, Description AS description,
                       Capacity AS capacity, MonthlyPrice AS price
                FROM dbo.RoomTypes
                ORDER BY CASE UPPER(Quality) WHEN 'STANDARD' THEN 1 WHEN 'DELUXE' THEN 2 WHEN 'LUXURY' THEN 3 ELSE 4 END,
                         Capacity ASC, MonthlyPrice DESC
                """);
    }

    public List<Map<String, Object>> services(Connection connection) throws SQLException {
        return rows(connection, """
                SELECT ServiceName AS name, Description AS description, MonthlyPrice AS price
                FROM dbo.Services WHERE IsActive=1 ORDER BY ServiceID
                """);
    }

    public List<Map<String, Object>> buildings(Connection connection) throws SQLException {
        return rows(connection, """
                SELECT l.BuildingName AS name, COUNT(DISTINCT l.FloorID) AS floors,
                       COUNT(DISTINCT r.RoomID) AS rooms, COUNT(b.BedID) AS beds
                FROM dbo.FacilityLocations l
                LEFT JOIN dbo.Rooms r ON r.FloorID=l.FloorID AND r.Status IN ('AVAILABLE','OCCUPIED','FULL')
                LEFT JOIN dbo.Beds b ON b.RoomID=r.RoomID AND b.Status IN ('AVAILABLE','RESERVED','OCCUPIED')
                WHERE l.Status='ACTIVE'
                GROUP BY l.BuildingName ORDER BY l.BuildingName
                """);
    }

    public List<Map<String, Object>> equipment(Connection connection) throws SQLException {
        return rows(connection, """
                SELECT DISTINCT e.Category AS name
                FROM dbo.Equipment e
                LEFT JOIN dbo.Rooms r ON r.RoomID=e.RoomID
                LEFT JOIN dbo.FacilityLocations l ON l.FloorID=COALESCE(r.FloorID,e.FloorID)
                WHERE e.Status IN ('AVAILABLE','IN_USE') AND NULLIF(LTRIM(RTRIM(e.Category)), N'') IS NOT NULL
                  AND ((e.RoomID IS NULL AND (e.FloorID IS NULL OR l.Status='ACTIVE'))
                       OR (e.RoomID IS NOT NULL AND l.Status='ACTIVE' AND r.Status IN ('AVAILABLE','OCCUPIED','FULL')))
                ORDER BY e.Category
                """);
    }

    public List<Map<String, Object>> specialties(Connection connection) throws SQLException {
        return rows(connection, """
                SELECT DISTINCT LTRIM(RTRIM(u.Specialization)) AS name
                FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID=u.RoleID
                WHERE r.RoleName='Doctor' AND u.Status='ACTIVE'
                  AND NULLIF(LTRIM(RTRIM(u.Specialization)), N'') IS NOT NULL
                ORDER BY name
                """);
    }
}

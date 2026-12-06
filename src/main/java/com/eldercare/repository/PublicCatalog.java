package com.eldercare.repository;


import com.eldercare.utils.Database;

import java.sql.SQLException;
import java.util.Map;

import static com.eldercare.utils.Jdbc.rows;

public final class PublicCatalog {
    public Map<String, Object> load() throws SQLException {
        try (var connection = Database.connect()) {
            return Map.of(
                    "rooms", rows(connection, """
                            SELECT RoomType AS type, Quality AS quality, Capacity AS capacity, MonthlyPrice AS price
                            FROM dbo.RoomTypes ORDER BY Capacity, MonthlyPrice, RoomType, Quality
                            """),
                    "services", rows(connection, """
                            SELECT ServiceName AS name, Description AS description, MonthlyPrice AS price
                            FROM dbo.Services WHERE IsActive=1 ORDER BY ServiceName
                            """),
                    "buildings", rows(connection, """
                            SELECT l.BuildingName AS name, COUNT(DISTINCT l.FloorID) AS floors,
                                   COUNT(DISTINCT r.RoomID) AS rooms, COUNT(b.BedID) AS beds
                            FROM dbo.FacilityLocations l
                            LEFT JOIN dbo.Rooms r ON r.FloorID=l.FloorID AND r.Status IN ('AVAILABLE','OCCUPIED','FULL')
                            LEFT JOIN dbo.Beds b ON b.RoomID=r.RoomID AND b.Status IN ('AVAILABLE','RESERVED','OCCUPIED')
                            WHERE l.Status='ACTIVE'
                            GROUP BY l.BuildingName ORDER BY l.BuildingName
                            """),
                    "equipment", rows(connection, """
                            SELECT DISTINCT e.Category AS name
                            FROM dbo.Equipment e
                            LEFT JOIN dbo.Rooms r ON r.RoomID=e.RoomID
                            LEFT JOIN dbo.FacilityLocations l ON l.FloorID=r.FloorID
                            WHERE e.Status IN ('AVAILABLE','IN_USE') AND NULLIF(LTRIM(RTRIM(e.Category)), N'') IS NOT NULL
                              AND (e.RoomID IS NULL OR (l.Status='ACTIVE' AND r.Status IN ('AVAILABLE','OCCUPIED','FULL')))
                            ORDER BY e.Category
                            """),
                    "specialties", rows(connection, """
                            SELECT DISTINCT LTRIM(RTRIM(u.Specialization)) AS name
                            FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID=u.RoleID
                            WHERE r.RoleName='Doctor' AND u.Status='ACTIVE'
                              AND NULLIF(LTRIM(RTRIM(u.Specialization)), N'') IS NOT NULL
                            ORDER BY name
                            """));
        }
    }

}

package com.eldercare.repository;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static com.eldercare.utils.Jdbc.one;
import static com.eldercare.utils.Jdbc.rows;
import static com.eldercare.utils.Jdbc.update;

/** Health measurements (HealthRecords) entered by nurses, from a file or by hand. */
public final class HealthRepository {

    /** Residents with an active stay: the only ones measurements can be recorded for. */
    public List<Map<String, Object>> residents(Connection connection) throws SQLException {
        return rows(connection, """
                SELECT e.ElderlyID AS id, e.FullName AS name, room.name AS room
                FROM dbo.ElderlyProfiles e
                OUTER APPLY (SELECT TOP (1) CONCAT(l.BuildingName, N' · ', rm.RoomNumber) AS name
                             FROM dbo.ResidencyRecords r JOIN dbo.Beds b ON b.BedID = r.BedID
                             JOIN dbo.Rooms rm ON rm.RoomID = b.RoomID JOIN dbo.FacilityLocations l ON l.FloorID = rm.FloorID
                             WHERE r.ElderlyID = e.ElderlyID AND r.Status = 'ACTIVE') room
                WHERE e.Status = 'ACTIVE'
                  AND EXISTS (SELECT 1 FROM dbo.ResidencyRecords r WHERE r.ElderlyID = e.ElderlyID AND r.Status = 'ACTIVE')
                ORDER BY e.FullName
                """);
    }

    public boolean exists(Connection connection, int resident, LocalDateTime measured) throws SQLException {
        return !one(connection, "SELECT TOP (1) 1 AS ok FROM dbo.HealthRecords WITH (UPDLOCK, HOLDLOCK) WHERE ElderlyID = ? AND MeasuredAt = ?",
                resident, measured).isEmpty();
    }

    public void insert(Connection connection, int resident, int nurse, Map<String, BigDecimal> values,
                       LocalDateTime measured, String source) throws SQLException {
        update(connection, """
                INSERT INTO dbo.HealthRecords (ElderlyID, ImportedBy, HeartRate, SystolicBP, DiastolicBP, SpO2, Temperature,
                       BloodGlucose, MeasuredAt, ImportedAt, SourceFileName)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, GETDATE(), ?)
                """, resident, nurse, values.get("heart"), values.get("systolic"), values.get("diastolic"), values.get("spo"),
                values.get("temperature"), values.get("glucose"), measured, source);
    }

    /** The latest measurements entered, newest first. */
    public List<Map<String, Object>> recent(Connection connection) throws SQLException {
        return rows(connection, """
                SELECT TOP (30) h.MeasuredAt AS measured, h.ImportedAt AS imported, h.HeartRate AS heart, h.SystolicBP AS systolic,
                       h.DiastolicBP AS diastolic, h.SpO2 AS spo, h.Temperature AS temperature, h.BloodGlucose AS glucose,
                       h.SourceFileName AS source, e.FullName AS elderly, u.FullName AS nurse
                FROM dbo.HealthRecords h JOIN dbo.ElderlyProfiles e ON e.ElderlyID = h.ElderlyID
                JOIN dbo.Users u ON u.UserID = h.ImportedBy
                ORDER BY h.ImportedAt DESC, h.MeasuredAt DESC
                """);
    }

    /** The doctor of the resident's next scheduled exam, or null. */
    public Integer nextExamDoctor(Connection connection, int resident) throws SQLException {
        var row = one(connection, """
                SELECT TOP (1) DoctorID AS doctor FROM dbo.MedicalRecords
                WHERE ElderlyID = ? AND Status = 'SCHEDULED' AND DoctorID IS NOT NULL ORDER BY ScheduledAt
                """, resident);
        return (Integer) row.get("doctor");
    }

    public void notifyUser(Connection connection, int user, String title, String content) throws SQLException {
        update(connection, "INSERT INTO dbo.Notifications (UserID, Title, Content, NotificationType) VALUES (?, ?, ?, 'HEALTH')",
                user, title, content);
    }

    /** Notifies every active doctor, used when the resident has no exam scheduled. */
    public void notifyDoctors(Connection connection, String title, String content) throws SQLException {
        update(connection, """
                INSERT INTO dbo.Notifications (UserID, Title, Content, NotificationType)
                SELECT u.UserID, ?, ?, 'HEALTH' FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID = u.RoleID
                WHERE r.RoleName = 'Doctor' AND u.Status = 'ACTIVE'
                """, title, content);
    }
}

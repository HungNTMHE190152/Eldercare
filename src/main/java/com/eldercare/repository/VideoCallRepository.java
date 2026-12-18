package com.eldercare.repository;

import com.eldercare.utils.DataProtection;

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
 * SQL queries and updates for SW05 Scheduled Video Call on {@code dbo.FamilyAppointments}.
 */
public final class VideoCallRepository {
    private static final String CALL_SELECT = """
            SELECT a.AppointmentID AS id, a.FamilyUserID AS familyId, a.ElderlyID AS elderlyId,
                   a.StaffID AS staffId, a.RequestedAt AS requestedAt, a.ScheduledAt AS scheduledAt,
                   a.DurationMinutes AS duration, a.ConfirmedAt AS confirmedAt, a.SessionCode AS sessionCode,
                   a.StartedAt AS startedAt, a.EndedAt AS endedAt, a.Status AS status,
                   a.ElderlyConsent AS elderlyConsent, a.ReviewedBy AS reviewedBy, a.ReviewedAt AS reviewedAt,
                   a.ReviewNote AS reviewNote, a.Purpose AS purpose,
                   e.FullName AS elderly, e.UserID AS elderlyUserId,
                   uf.FullName AS family, uf.Phone AS familyPhone,
                   us.FullName AS staff, us.Position AS staffPosition, ur.FullName AS reviewer,
                   fr.RelationshipType AS relationship,
                   loc.location AS location, loc.stayEnds AS stayEnds
            FROM dbo.FamilyAppointments a
            JOIN dbo.ElderlyProfiles e ON e.ElderlyID = a.ElderlyID
            JOIN dbo.Users uf ON uf.UserID = a.FamilyUserID
            JOIN dbo.FamilyRelationships fr ON fr.FamilyUserID = a.FamilyUserID AND fr.ElderlyID = a.ElderlyID
            LEFT JOIN dbo.Users us ON us.UserID = a.StaffID
            LEFT JOIN dbo.Users ur ON ur.UserID = a.ReviewedBy
            OUTER APPLY (
                SELECT TOP (1)
                       CONCAT(l.BuildingName, N' · Tầng ', l.FloorNumber, N' · Phòng ', rm.RoomNumber, N' · Giường ', b.BedNumber) AS location,
                       rr.PlannedEndDate AS stayEnds
                FROM dbo.ResidencyRecords rr
                JOIN dbo.Beds b ON b.BedID = rr.BedID
                JOIN dbo.Rooms rm ON rm.RoomID = b.RoomID
                JOIN dbo.FacilityLocations l ON l.FloorID = rm.FloorID
                WHERE rr.ElderlyID = a.ElderlyID
                ORDER BY CASE WHEN rr.Status = 'ACTIVE' THEN 0 ELSE 1 END, rr.ResidencyID DESC
            ) loc
            WHERE a.AppointmentType = 'VIDEO_CALL'
            """;

    public List<Map<String, Object>> familyCalls(Connection connection, int familyUserId) throws SQLException {
        return decryptPhones(rows(connection, CALL_SELECT + """
                AND a.FamilyUserID = ?
                ORDER BY CASE a.Status
                    WHEN 'IN_PROGRESS' THEN 0
                    WHEN 'SCHEDULED' THEN 1
                    WHEN 'PENDING' THEN 2
                    ELSE 3 END,
                    ISNULL(a.ScheduledAt, a.RequestedAt) DESC, a.AppointmentID DESC
                """, familyUserId));
    }

    public List<Map<String, Object>> elderlyCalls(Connection connection, int elderlyUserId) throws SQLException {
        return decryptPhones(rows(connection, CALL_SELECT + """
                AND e.UserID = ?
                ORDER BY CASE a.Status
                    WHEN 'IN_PROGRESS' THEN 0
                    WHEN 'SCHEDULED' THEN 1
                    WHEN 'PENDING' THEN 2
                    ELSE 3 END,
                    ISNULL(a.ScheduledAt, a.RequestedAt) DESC, a.AppointmentID DESC
                """, elderlyUserId));
    }

    public List<Map<String, Object>> staffCalls(Connection connection) throws SQLException {
        return decryptPhones(rows(connection, CALL_SELECT + """
                ORDER BY CASE a.Status
                    WHEN 'IN_PROGRESS' THEN 0
                    WHEN 'SCHEDULED' THEN CASE WHEN a.StaffID IS NULL THEN 1 ELSE 2 END
                    WHEN 'PENDING' THEN 3
                    ELSE 4 END,
                    ISNULL(a.ScheduledAt, a.RequestedAt) ASC, a.AppointmentID DESC
                """));
    }

    public Map<String, Object> findCall(Connection connection, int id) throws SQLException {
        var row = one(connection, CALL_SELECT + " AND a.AppointmentID = ?", id);
        DataProtection.decryptField(row, "familyPhone");
        return row;
    }

    private static List<Map<String, Object>> decryptPhones(List<Map<String, Object>> calls) {
        calls.forEach(row -> DataProtection.decryptField(row, "familyPhone"));
        return calls;
    }

    public Map<String, Object> lockCall(Connection connection, int id) throws SQLException {
        return one(connection, """
                SELECT a.AppointmentID AS id, a.FamilyUserID AS familyId, a.ElderlyID AS elderlyId,
                       a.StaffID AS staffId, a.ScheduledAt AS scheduledAt, a.DurationMinutes AS duration,
                       a.ConfirmedAt AS confirmedAt, a.SessionCode AS sessionCode, a.StartedAt AS startedAt,
                       a.EndedAt AS endedAt, a.Status AS status, a.ElderlyConsent AS elderlyConsent,
                       a.ReviewedBy AS reviewedBy, a.ReviewNote AS reviewNote,
                       e.FullName AS elderly, e.UserID AS elderlyUserId, uf.FullName AS family,
                       us.FullName AS staff, ur.FullName AS reviewer,
                       loc.location AS location
                FROM dbo.FamilyAppointments a WITH (UPDLOCK, HOLDLOCK)
                JOIN dbo.ElderlyProfiles e ON e.ElderlyID = a.ElderlyID
                JOIN dbo.Users uf ON uf.UserID = a.FamilyUserID
                LEFT JOIN dbo.Users us ON us.UserID = a.StaffID
                LEFT JOIN dbo.Users ur ON ur.UserID = a.ReviewedBy
                OUTER APPLY (
                    SELECT TOP (1)
                           CONCAT(l.BuildingName, N' · Tầng ', l.FloorNumber, N' · Phòng ', rm.RoomNumber, N' · Giường ', b.BedNumber) AS location
                    FROM dbo.ResidencyRecords rr
                    JOIN dbo.Beds b ON b.BedID = rr.BedID
                    JOIN dbo.Rooms rm ON rm.RoomID = b.RoomID
                    JOIN dbo.FacilityLocations l ON l.FloorID = rm.FloorID
                    WHERE rr.ElderlyID = a.ElderlyID
                    ORDER BY CASE WHEN rr.Status = 'ACTIVE' THEN 0 ELSE 1 END, rr.ResidencyID DESC
                ) loc
                WHERE a.AppointmentID = ? AND a.AppointmentType = 'VIDEO_CALL'
                """, id);
    }

    public List<Map<String, Object>> notifications(Connection connection, int userId, int limit) throws SQLException {
        return rows(connection, """
                SELECT TOP (?) Title AS title, Content AS content, NotificationType AS type, CreatedAt AS created
                FROM dbo.Notifications
                WHERE UserID = ? AND NotificationType IN ('VIDEO_CALL', 'VIDEO_CALL_REMINDER')
                ORDER BY NotificationID DESC
                """, limit, userId);
    }

    public List<Map<String, Object>> verifiedActiveResidentsForFamily(Connection connection, int familyUserId)
            throws SQLException {
        return rows(connection, """
                SELECT DISTINCT e.ElderlyID AS id, e.FullName AS name, fr.RelationshipType AS relationship,
                       loc.location AS location, loc.stayEnds AS stayEnds
                FROM dbo.FamilyRelationships fr
                JOIN dbo.ElderlyProfiles e ON e.ElderlyID = fr.ElderlyID
                JOIN dbo.ResidencyRecords r ON r.ElderlyID = e.ElderlyID
                OUTER APPLY (
                    SELECT TOP (1)
                           CONCAT(l.BuildingName, N' · Tầng ', l.FloorNumber, N' · Phòng ', rm.RoomNumber, N' · Giường ', b.BedNumber) AS location,
                           rr.PlannedEndDate AS stayEnds
                    FROM dbo.ResidencyRecords rr
                    JOIN dbo.Beds b ON b.BedID = rr.BedID
                    JOIN dbo.Rooms rm ON rm.RoomID = b.RoomID
                    JOIN dbo.FacilityLocations l ON l.FloorID = rm.FloorID
                    WHERE rr.ElderlyID = e.ElderlyID AND rr.Status = 'ACTIVE'
                    ORDER BY rr.ResidencyID DESC
                ) loc
                WHERE fr.FamilyUserID = ? AND fr.VerificationStatus = 'VERIFIED'
                  AND e.Status = 'ACTIVE' AND r.Status = 'ACTIVE'
                ORDER BY e.FullName
                """, familyUserId);
    }

    public Map<String, Object> findVerifiedActiveResident(Connection connection, int familyUserId, int elderlyId)
            throws SQLException {
        return one(connection, """
                SELECT TOP (1) e.ElderlyID AS id, e.FullName AS name, e.UserID AS elderlyUserId,
                       loc.location AS location
                FROM dbo.FamilyRelationships fr
                JOIN dbo.ElderlyProfiles e ON e.ElderlyID = fr.ElderlyID
                JOIN dbo.ResidencyRecords r ON r.ElderlyID = e.ElderlyID
                OUTER APPLY (
                    SELECT TOP (1)
                           CONCAT(l.BuildingName, N' · Tầng ', l.FloorNumber, N' · Phòng ', rm.RoomNumber, N' · Giường ', b.BedNumber) AS location
                    FROM dbo.ResidencyRecords rr
                    JOIN dbo.Beds b ON b.BedID = rr.BedID
                    JOIN dbo.Rooms rm ON rm.RoomID = b.RoomID
                    JOIN dbo.FacilityLocations l ON l.FloorID = rm.FloorID
                    WHERE rr.ElderlyID = e.ElderlyID AND rr.Status = 'ACTIVE'
                    ORDER BY rr.ResidencyID DESC
                ) loc
                WHERE fr.FamilyUserID = ? AND fr.ElderlyID = ?
                  AND fr.VerificationStatus = 'VERIFIED'
                  AND e.Status = 'ACTIVE' AND r.Status = 'ACTIVE'
                """, familyUserId, elderlyId);
    }

    public List<Map<String, Object>> videoCallStaffCandidates(Connection connection) throws SQLException {
        return rows(connection, """
                SELECT u.UserID AS id, u.FullName AS name, ISNULL(u.Position, 'Receptionist') AS position,
                       (SELECT COUNT(*) FROM dbo.FamilyAppointments fa
                        WHERE fa.StaffID = u.UserID AND fa.AppointmentType = 'VIDEO_CALL'
                          AND fa.Status IN ('SCHEDULED', 'IN_PROGRESS')) AS activeCallCount
                FROM dbo.Users u
                JOIN dbo.Roles r ON r.RoleID = u.RoleID
                WHERE r.RoleName = 'Staff' AND u.Status = 'ACTIVE'
                  AND (u.Position IS NULL OR u.Position <> 'Cashier')
                ORDER BY CASE u.Position
                    WHEN 'Caregiver' THEN 0
                    WHEN 'Nurse' THEN 1
                    ELSE 2 END,
                    activeCallCount ASC, u.FullName ASC
                """);
    }

    public Map<String, Object> findActiveVideoCallStaff(Connection connection, int staffId) throws SQLException {
        return one(connection, """
                SELECT u.UserID AS id, u.FullName AS name, ISNULL(u.Position, 'Receptionist') AS position
                FROM dbo.Users u
                JOIN dbo.Roles r ON r.RoleID = u.RoleID
                WHERE u.UserID = ? AND r.RoleName = 'Staff' AND u.Status = 'ACTIVE'
                  AND (u.Position IS NULL OR u.Position <> 'Cashier')
                """, staffId);
    }

    public List<Map<String, Object>> staffScheduledAppointments(Connection connection, int staffId, int excludedId)
            throws SQLException {
        return rows(connection, """
                SELECT AppointmentID AS id, AppointmentType AS type, ScheduledAt AS scheduled,
                       ISNULL(DurationMinutes, 30) AS duration
                FROM dbo.FamilyAppointments
                WHERE StaffID = ? AND AppointmentID <> ?
                  AND Status IN ('PENDING', 'SCHEDULED', 'IN_PROGRESS')
                  AND ScheduledAt IS NOT NULL
                """, staffId, excludedId);
    }

    public Map<String, Object> staffOverlappingCareTask(Connection connection, int staffId,
                                                        LocalDateTime start, LocalDateTime end) throws SQLException {
        return one(connection, """
                SELECT TOP (1) t.TaskName AS title, t.ScheduledTime AS scheduled
                FROM dbo.CareTasks t
                JOIN dbo.CarePlans p ON p.CarePlanID = t.CarePlanID
                WHERE t.AssignedEmployeeID = ? AND p.Status IN ('CONFIRMED', 'ACTIVE')
                  AND t.Status NOT IN ('CANCELLED', 'COMPLETED')
                  AND t.ScheduledTime >= ? AND t.ScheduledTime < ?
                ORDER BY t.ScheduledTime
                """, staffId, start, end);
    }

    public List<Map<String, Object>> upcomingCareTasks(Connection connection, int elderlyId,
                                                      LocalDateTime from, LocalDateTime until) throws SQLException {
        return rows(connection, """
                SELECT t.TaskName AS title, t.TaskType AS type, t.ScheduledTime AS scheduled, t.Status AS status
                FROM dbo.CareTasks t
                JOIN dbo.CarePlans p ON p.CarePlanID = t.CarePlanID
                WHERE p.ElderlyID = ? AND p.Status IN ('CONFIRMED', 'ACTIVE')
                  AND t.Status NOT IN ('CANCELLED', 'COMPLETED')
                  AND t.ScheduledTime >= ? AND t.ScheduledTime < ?
                ORDER BY t.ScheduledTime
                """, elderlyId, from, until);
    }

    public List<Map<String, Object>> upcomingExams(Connection connection, int elderlyId,
                                                  LocalDateTime from, LocalDateTime until) throws SQLException {
        return rows(connection, """
                SELECT ExaminationType AS type, ScheduledAt AS scheduled, Status AS status
                FROM dbo.MedicalRecords
                WHERE ElderlyID = ? AND Status = 'SCHEDULED'
                  AND ScheduledAt >= ? AND ScheduledAt < ?
                ORDER BY ScheduledAt
                """, elderlyId, from, until);
    }

    public List<Map<String, Object>> upcomingMedications(Connection connection, int elderlyId,
                                                        LocalDateTime from, LocalDateTime until) throws SQLException {
        return rows(connection, """
                SELECT pr.MedicineName AS medicine, ms.ScheduledTime AS scheduled, ms.Status AS status
                FROM dbo.MedicationSchedules ms
                JOIN dbo.Prescriptions pr ON pr.PrescriptionID = ms.PrescriptionID
                JOIN dbo.MedicalRecords mr ON mr.MedicalRecordID = pr.MedicalRecordID
                WHERE mr.ElderlyID = ? AND pr.Status = 'ACTIVE' AND ms.Status = 'PENDING'
                  AND ms.ScheduledTime >= ? AND ms.ScheduledTime < ?
                ORDER BY ms.ScheduledTime
                """, elderlyId, from, until);
    }

    public List<Map<String, Object>> otherUpcomingAppointments(Connection connection, int elderlyId,
                                                              int excludedId, LocalDateTime from) throws SQLException {
        return rows(connection, """
                SELECT AppointmentID AS id, AppointmentType AS type, ScheduledAt AS scheduled,
                       ISNULL(DurationMinutes, 30) AS duration, Status AS status
                FROM dbo.FamilyAppointments
                WHERE ElderlyID = ? AND AppointmentID <> ?
                  AND Status IN ('PENDING', 'SCHEDULED', 'IN_PROGRESS')
                  AND ScheduledAt IS NOT NULL AND ScheduledAt >= ?
                ORDER BY ScheduledAt
                """, elderlyId, excludedId, from);
    }

    public int insertScheduledCall(Connection connection, int familyUserId, int elderlyId, Integer staffId,
                                   LocalDateTime requestedAt, LocalDateTime scheduledAt, int durationMinutes,
                                   LocalDateTime confirmedAt, String purpose, String reviewNote) throws SQLException {
        return insert(connection, """
                INSERT INTO dbo.FamilyAppointments
                    (FamilyUserID, ElderlyID, StaffID, RequestedAt, ScheduledAt, DurationMinutes,
                     ConfirmedAt, Status, AppointmentType, Purpose, ReviewNote)
                OUTPUT inserted.AppointmentID
                VALUES (?, ?, ?, ?, ?, ?, ?, 'SCHEDULED', 'VIDEO_CALL', ?, ?)
                """, familyUserId, elderlyId, staffId, requestedAt, scheduledAt, durationMinutes,
                confirmedAt, purpose, reviewNote);
    }

    public int insertDirectCallback(Connection connection, int familyUserId, int elderlyId, int callerUserId,
                                    LocalDateTime now, int durationMinutes, Boolean elderlyConsent,
                                    String purpose, String reviewNote) throws SQLException {
        return insert(connection, """
                INSERT INTO dbo.FamilyAppointments
                    (FamilyUserID, ElderlyID, StaffID, RequestedAt, ScheduledAt, DurationMinutes,
                     ConfirmedAt, Status, ElderlyConsent, AppointmentType, ReviewedBy, ReviewedAt, Purpose, ReviewNote)
                OUTPUT inserted.AppointmentID
                VALUES (?, ?, NULL, ?, ?, ?, ?, 'SCHEDULED', ?, 'VIDEO_CALL', ?, ?, ?, ?)
                """, familyUserId, elderlyId, now, now, durationMinutes, now, elderlyConsent,
                callerUserId, now, purpose, reviewNote);
    }

    public void setSessionCode(Connection connection, int id, String sessionCode) throws SQLException {
        update(connection, "UPDATE dbo.FamilyAppointments SET SessionCode = ? WHERE AppointmentID = ?", sessionCode, id);
    }

    public boolean hasActiveDirectOrLiveCall(Connection connection, int familyUserId, int elderlyId) throws SQLException {
        return !one(connection, """
                SELECT TOP (1) AppointmentID FROM dbo.FamilyAppointments
                WHERE FamilyUserID = ? AND ElderlyID = ? AND AppointmentType = 'VIDEO_CALL'
                  AND (Status = 'IN_PROGRESS' OR (Status = 'SCHEDULED' AND StaffID IS NULL AND SessionCode IS NOT NULL))
                """, familyUserId, elderlyId).isEmpty();
    }

    public void assignStaff(Connection connection, int id, Integer staffId, int reviewedBy,
                            LocalDateTime reviewedAt, String reviewNote) throws SQLException {
        update(connection, """
                UPDATE dbo.FamilyAppointments
                SET StaffID = ?, ReviewedBy = ?, ReviewedAt = ?, ReviewNote = ?
                WHERE AppointmentID = ?
                """, staffId, reviewedBy, reviewedAt, reviewNote, id);
    }

    public void rescheduleCall(Connection connection, int id, Integer staffId, LocalDateTime scheduledAt,
                               int durationMinutes, LocalDateTime confirmedAt, String reviewNote) throws SQLException {
        update(connection, """
                UPDATE dbo.FamilyAppointments
                SET StaffID = ?, ScheduledAt = ?, DurationMinutes = ?, ConfirmedAt = ?,
                    Status = 'SCHEDULED', ReviewNote = ?
                WHERE AppointmentID = ?
                """, staffId, scheduledAt, durationMinutes, confirmedAt, reviewNote, id);
    }

    public void prepareDevice(Connection connection, int id, int staffId, String sessionCode,
                              LocalDateTime reviewedAt, String reviewNote) throws SQLException {
        update(connection, """
                UPDATE dbo.FamilyAppointments
                SET StaffID = ?, SessionCode = ?, ReviewedBy = ?, ReviewedAt = ?, ReviewNote = ?
                WHERE AppointmentID = ?
                """, staffId, sessionCode, staffId, reviewedAt, reviewNote, id);
    }

    public void startCall(Connection connection, int id, LocalDateTime startedAt, String reviewNote)
            throws SQLException {
        update(connection, """
                UPDATE dbo.FamilyAppointments
                SET ElderlyConsent = 1, Status = 'IN_PROGRESS', StartedAt = ?, ReviewNote = ?
                WHERE AppointmentID = ?
                """, startedAt, reviewNote, id);
    }

    public void refuseCall(Connection connection, int id, LocalDateTime reviewedAt, String reviewNote)
            throws SQLException {
        update(connection, """
                UPDATE dbo.FamilyAppointments
                SET ElderlyConsent = 0, Status = 'CANCELLED', ReviewedAt = ?, ReviewNote = ?
                WHERE AppointmentID = ?
                """, reviewedAt, reviewNote, id);
    }

    public void completeCall(Connection connection, int id, LocalDateTime endedAt, String reviewNote)
            throws SQLException {
        update(connection, """
                UPDATE dbo.FamilyAppointments
                SET Status = 'COMPLETED', EndedAt = ?, ReviewNote = ?
                WHERE AppointmentID = ?
                """, endedAt, reviewNote, id);
    }

    public void markMissed(Connection connection, int id, int staffId, LocalDateTime reviewedAt, String reviewNote)
            throws SQLException {
        update(connection, """
                UPDATE dbo.FamilyAppointments
                SET Status = 'MISSED', StaffID = ?, ReviewedBy = ?, ReviewedAt = ?, ReviewNote = ?
                WHERE AppointmentID = ?
                """, staffId, staffId, reviewedAt, reviewNote, id);
    }

    public void cancelCall(Connection connection, int id, LocalDateTime reviewedAt, String reviewNote)
            throws SQLException {
        update(connection, """
                UPDATE dbo.FamilyAppointments
                SET Status = 'CANCELLED', ReviewedAt = ?, ReviewNote = ?
                WHERE AppointmentID = ?
                """, reviewedAt, reviewNote, id);
    }

    public Map<String, Object> lockActiveResident(Connection connection, int elderlyId) throws SQLException {
        return one(connection, """
                SELECT ElderlyID FROM dbo.ElderlyProfiles WITH (UPDLOCK, HOLDLOCK)
                WHERE ElderlyID = ? AND Status = 'ACTIVE'
                """, elderlyId);
    }

    public boolean hasActiveStayOn(Connection connection, int elderlyId, LocalDate date) throws SQLException {
        return !one(connection, """
                SELECT TOP (1) ResidencyID FROM dbo.ResidencyRecords
                WHERE ElderlyID = ? AND Status = 'ACTIVE'
                  AND CONVERT(date, StartDate) <= ? AND PlannedEndDate >= ?
                """, elderlyId, date, date).isEmpty();
    }

    public List<Map<String, Object>> activeScheduledAppointments(Connection connection, int elderlyId, int excludedId)
            throws SQLException {
        return rows(connection, """
                SELECT AppointmentID AS id, AppointmentType AS type, ScheduledAt AS scheduled,
                       ISNULL(DurationMinutes, 30) AS duration
                FROM dbo.FamilyAppointments
                WHERE ElderlyID = ? AND AppointmentID <> ?
                  AND Status IN ('PENDING', 'SCHEDULED', 'IN_PROGRESS')
                  AND ScheduledAt IS NOT NULL
                """, elderlyId, excludedId);
    }

    public Map<String, Object> overlappingCareTask(Connection connection, int elderlyId,
                                                   LocalDateTime start, LocalDateTime end) throws SQLException {
        return one(connection, """
                SELECT TOP (1) t.TaskName AS title, t.ScheduledTime AS scheduled
                FROM dbo.CareTasks t
                JOIN dbo.CarePlans p ON p.CarePlanID = t.CarePlanID
                WHERE p.ElderlyID = ? AND p.Status IN ('CONFIRMED', 'ACTIVE')
                  AND t.Status NOT IN ('CANCELLED', 'COMPLETED')
                  AND t.ScheduledTime >= ? AND t.ScheduledTime < ?
                ORDER BY t.ScheduledTime
                """, elderlyId, start, end);
    }

    public List<Map<String, Object>> nearbyExams(Connection connection, int elderlyId,
                                                LocalDateTime from, LocalDateTime until) throws SQLException {
        return rows(connection, """
                SELECT ScheduledAt AS scheduled, ExaminationType AS type
                FROM dbo.MedicalRecords
                WHERE ElderlyID = ? AND Status = 'SCHEDULED'
                  AND ScheduledAt >= ? AND ScheduledAt < ?
                """, elderlyId, from, until);
    }

    public Map<String, Object> overlappingMedication(Connection connection, int elderlyId,
                                                     LocalDateTime start, LocalDateTime end) throws SQLException {
        return one(connection, """
                SELECT TOP (1) pr.MedicineName AS medicine, ms.ScheduledTime AS scheduled
                FROM dbo.MedicationSchedules ms
                JOIN dbo.Prescriptions pr ON pr.PrescriptionID = ms.PrescriptionID
                JOIN dbo.MedicalRecords mr ON mr.MedicalRecordID = pr.MedicalRecordID
                WHERE mr.ElderlyID = ? AND pr.Status = 'ACTIVE' AND ms.Status = 'PENDING'
                  AND ms.ScheduledTime >= ? AND ms.ScheduledTime < ?
                ORDER BY ms.ScheduledTime
                """, elderlyId, start, end);
    }

    public String centerSetting(Connection connection, String key) throws SQLException {
        var row = one(connection, "SELECT SettingValue AS value FROM dbo.CenterSettings WHERE SettingKey = ?", key);
        return row.get("value") instanceof String value && !value.isBlank() ? value.trim() : null;
    }

    public void notifyUser(Connection connection, int userId, String title, String content, String type,
                           LocalDateTime createdAt) throws SQLException {
        update(connection, """
                INSERT INTO dbo.Notifications (UserID, Title, Content, NotificationType, CreatedAt)
                VALUES (?, ?, ?, ?, ?)
                """, userId, title, content, type, createdAt);
    }

    public void notifyAllVideoCallStaff(Connection connection, String title, String content, String type,
                                        LocalDateTime createdAt) throws SQLException {
        update(connection, """
                INSERT INTO dbo.Notifications (UserID, Title, Content, NotificationType, CreatedAt)
                SELECT u.UserID, ?, ?, ?, ?
                FROM dbo.Users u
                JOIN dbo.Roles r ON r.RoleID = u.RoleID
                WHERE r.RoleName = 'Staff' AND u.Status = 'ACTIVE'
                  AND (u.Position IS NULL OR u.Position <> 'Cashier')
                """, title, content, type, createdAt);
    }

    public void notifyOtherVideoCallStaff(Connection connection, int excludedStaffId, String title, String content,
                                          String type, LocalDateTime createdAt) throws SQLException {
        update(connection, """
                INSERT INTO dbo.Notifications (UserID, Title, Content, NotificationType, CreatedAt)
                SELECT u.UserID, ?, ?, ?, ?
                FROM dbo.Users u
                JOIN dbo.Roles r ON r.RoleID = u.RoleID
                WHERE r.RoleName = 'Staff' AND u.Status = 'ACTIVE'
                  AND (u.Position IS NULL OR u.Position <> 'Cashier')
                  AND u.UserID <> ?
                """, title, content, type, createdAt, excludedStaffId);
    }
}

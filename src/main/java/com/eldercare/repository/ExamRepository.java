package com.eldercare.repository;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static com.eldercare.utils.Jdbc.insert;
import static com.eldercare.utils.Jdbc.one;
import static com.eldercare.utils.Jdbc.rows;
import static com.eldercare.utils.Jdbc.update;

/**
 * SQL for scheduling health examinations (MedicalRecords) and their notifications.
 */
public final class ExamRepository {
    /** How far back, in days, the list of finished exams goes. */
    private static final int RECENT_DAYS = 30;
    private static final String EXAM = """
            SELECT m.MedicalRecordID AS id, m.ElderlyID AS resident, e.FullName AS elderly, m.ExaminationType AS type,
                   m.ScheduledAt AS scheduled, m.DoctorID AS doctorId, u.FullName AS doctor, m.Status AS status,
                   m.Symptoms AS reason, m.StartedAt AS started
            FROM dbo.MedicalRecords m JOIN dbo.ElderlyProfiles e ON e.ElderlyID = m.ElderlyID
            LEFT JOIN dbo.Users u ON u.UserID = m.DoctorID
            """;

    // ---- Board ----

    public String cycle(Connection connection) throws SQLException {
        var row = one(connection, "SELECT SettingValue AS value FROM dbo.CenterSettings WHERE SettingKey = 'ExaminationCycle'");
        return row.isEmpty() ? "MONTHLY" : row.get("value").toString();
    }

    /**
     * Residents with an active stay, with what the due date is computed from: check-in time, whether the
     * initial exam is done, the last completed initial or periodic exam, the first exam missed after it,
     * and the pending one if any.
     */
    public List<Map<String, Object>> residents(Connection connection) throws SQLException {
        return rows(connection, """
                SELECT e.ElderlyID AS id, e.FullName AS name, CONCAT(l.BuildingName, N' · ', rm.RoomNumber) AS room,
                       r.PlannedEndDate AS stayEnds, COALESCE(r.CheckedInAt, r.StartDate) AS checkedIn,
                       c.lastAt,
                       (SELECT MIN(m.ScheduledAt) FROM dbo.MedicalRecords m WHERE m.ElderlyID = e.ElderlyID
                          AND m.ExaminationType IN ('INITIAL','PERIODIC','FOLLOW_UP') AND m.Status = 'MISSED'
                          AND (c.lastAt IS NULL OR m.ScheduledAt > c.lastAt)) AS missedAt,
                       CASE WHEN EXISTS (SELECT 1 FROM dbo.MedicalRecords m WHERE m.ElderlyID = e.ElderlyID
                          AND m.ExaminationType = 'INITIAL' AND m.Status = 'COMPLETED') THEN 1 ELSE 0 END AS initialDone,
                       s.ScheduledAt AS examAt, d.FullName AS examDoctor, p.DoctorID AS lastDoctor, p.FullName AS lastDoctorName
                FROM dbo.ElderlyProfiles e
                JOIN dbo.ResidencyRecords r ON r.ElderlyID = e.ElderlyID AND r.Status = 'ACTIVE'
                JOIN dbo.Beds b ON b.BedID = r.BedID JOIN dbo.Rooms rm ON rm.RoomID = b.RoomID
                JOIN dbo.FacilityLocations l ON l.FloorID = rm.FloorID
                OUTER APPLY (SELECT MAX(m.ScheduledAt) AS lastAt FROM dbo.MedicalRecords m WHERE m.ElderlyID = e.ElderlyID
                             AND m.ExaminationType IN ('INITIAL','PERIODIC','FOLLOW_UP') AND m.Status = 'COMPLETED') c
                OUTER APPLY (SELECT TOP (1) m.ScheduledAt, m.DoctorID FROM dbo.MedicalRecords m
                             WHERE m.ElderlyID = e.ElderlyID AND m.Status = 'SCHEDULED'
                               AND m.ExaminationType IN ('INITIAL','PERIODIC','FOLLOW_UP') ORDER BY m.ScheduledAt) s
                LEFT JOIN dbo.Users d ON d.UserID = s.DoctorID
                -- The doctor of the latest completed exam, while still active, is suggested for the next one.
                OUTER APPLY (SELECT TOP (1) m.DoctorID, u.FullName FROM dbo.MedicalRecords m
                             JOIN dbo.Users u ON u.UserID = m.DoctorID AND u.Status = 'ACTIVE'
                             WHERE m.ElderlyID = e.ElderlyID AND m.Status = 'COMPLETED'
                             ORDER BY m.ExaminationDate DESC) p
                WHERE e.Status = 'ACTIVE' ORDER BY e.FullName
                """);
    }

    /**
     * Active doctors, free ones first. A doctor is busy at this time with an exam they started in the last
     * {@code startedHours} hours (busyType STARTED, busyAt = start time), an urgent exam called earlier and not yet done,
     * or a pending exam starting less than {@code minutes} away. busyWith is the resident.
     */
    public List<Map<String, Object>> doctors(Connection connection, LocalDateTime at, int minutes, int startedHours)
            throws SQLException {
        return rows(connection, """
                SELECT u.UserID AS id, u.FullName AS name, u.Specialization AS specialization,
                       b.BusyAt AS busyAt, b.BusyType AS busyType, b.FullName AS busyWith
                FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID = u.RoleID
                OUTER APPLY (SELECT TOP (1) COALESCE(m.StartedAt, m.ScheduledAt) AS BusyAt,
                                    CASE WHEN m.StartedAt IS NOT NULL THEN 'STARTED' ELSE m.ExaminationType END AS BusyType,
                                    e.FullName
                             FROM dbo.MedicalRecords m JOIN dbo.ElderlyProfiles e ON e.ElderlyID = m.ElderlyID
                             WHERE m.DoctorID = u.UserID AND m.Status = 'SCHEDULED'
                               AND (m.StartedAt >= DATEADD(HOUR, -?, ?)
                                    OR m.StartedAt IS NULL AND (ABS(DATEDIFF(MINUTE, m.ScheduledAt, ?)) < ?
                                                               OR m.ExaminationType = 'ADDITIONAL' AND m.ScheduledAt <= ?))
                             ORDER BY CASE WHEN m.StartedAt IS NOT NULL THEN 0 WHEN m.ExaminationType = 'ADDITIONAL' THEN 1 ELSE 2 END,
                                      ABS(DATEDIFF(MINUTE, m.ScheduledAt, ?))) b
                WHERE r.RoleName = 'Doctor' AND u.Status = 'ACTIVE'
                ORDER BY CASE WHEN b.BusyAt IS NULL THEN 0 ELSE 1 END, u.FullName
                """, startedHours, at, at, minutes, at, at);
    }

    public List<Map<String, Object>> scheduled(Connection connection) throws SQLException {
        return rows(connection, EXAM + " WHERE m.Status = 'SCHEDULED' AND e.Status = 'ACTIVE' ORDER BY m.ScheduledAt");
    }

    /** Exams that ended in the last {@value #RECENT_DAYS} days, at most {@value #RECENT_DAYS} of them. */
    public List<Map<String, Object>> recent(Connection connection) throws SQLException {
        return rows(connection, "SELECT TOP (?) * FROM (" + EXAM + """
                WHERE m.Status IN ('COMPLETED','MISSED','CANCELLED') AND m.ScheduledAt >= DATEADD(DAY, ?, GETDATE())
                ) x ORDER BY x.scheduled DESC
                """, RECENT_DAYS, -RECENT_DAYS);
    }

    // ---- Medical record ----

    /** The resident shown at the top of the medical record, or an empty map. */
    public Map<String, Object> patient(Connection connection, int resident) throws SQLException {
        return one(connection, """
                SELECT e.ElderlyID AS id, e.FullName AS elderly, e.DateOfBirth AS birth, e.Gender AS gender,
                       e.CitizenId AS citizenId, e.Address AS address, e.MedicalHistory AS history,
                       e.Allergies AS allergies, bed.code AS bed
                FROM dbo.ElderlyProfiles e
                OUTER APPLY (SELECT TOP (1) b.BedCode AS code FROM dbo.ResidencyRecords r JOIN dbo.Beds b ON b.BedID = r.BedID
                             WHERE r.ElderlyID = e.ElderlyID AND r.Status = 'ACTIVE') bed
                WHERE e.ElderlyID = ?
                """, resident);
    }

    /** Every exam of a resident, newest first. */
    public List<Map<String, Object>> history(Connection connection, int resident) throws SQLException {
        return rows(connection, EXAM + " WHERE m.ElderlyID = ? ORDER BY m.ScheduledAt DESC, m.MedicalRecordID DESC", resident);
    }

    /** One exam of the resident with its full result and the follow-up it booked, or an empty map. */
    public Map<String, Object> record(Connection connection, int exam, int resident) throws SQLException {
        return one(connection, """
                SELECT m.MedicalRecordID AS id, m.ExaminationType AS type, m.Status AS status, m.ScheduledAt AS scheduled,
                       m.StartedAt AS started, m.ExaminationDate AS examined, m.Symptoms AS symptoms,
                       m.Diagnosis AS findings, m.TreatmentPlan AS treatment, m.CareRecommendation AS recommendation,
                       u.FullName AS doctor, src.MedicalRecordID AS sourceId, src.ScheduledAt AS sourceAt,
                       nxt.MedicalRecordID AS nextId, nxt.ScheduledAt AS nextAt, nxt.Symptoms AS nextReason
                FROM dbo.MedicalRecords m LEFT JOIN dbo.Users u ON u.UserID = m.DoctorID
                LEFT JOIN dbo.MedicalRecords src ON src.MedicalRecordID = m.FollowUpOfID
                OUTER APPLY (SELECT TOP (1) n.MedicalRecordID, n.ScheduledAt, n.Symptoms FROM dbo.MedicalRecords n
                             WHERE n.FollowUpOfID = m.MedicalRecordID ORDER BY n.ScheduledAt) nxt
                WHERE m.MedicalRecordID = ? AND m.ElderlyID = ?
                """, exam, resident);
    }

    // ---- Checks for one exam ----

    /** Locks a resident with an active stay. Empty map when there is none. */
    public Map<String, Object> lockStay(Connection connection, int resident) throws SQLException {
        return one(connection, """
                SELECT e.FullName AS name, r.PlannedEndDate AS stayEnds, COALESCE(r.CheckedInAt, r.StartDate) AS checkedIn
                FROM dbo.ElderlyProfiles e WITH (UPDLOCK, HOLDLOCK)
                JOIN dbo.ResidencyRecords r ON r.ElderlyID = e.ElderlyID AND r.Status = 'ACTIVE'
                WHERE e.ElderlyID = ? AND e.Status = 'ACTIVE'
                """, resident);
    }

    /** True when the resident has an initial exam in this status. */
    public boolean hasInitial(Connection connection, int resident, String status) throws SQLException {
        return !one(connection, """
                SELECT TOP (1) MedicalRecordID FROM dbo.MedicalRecords
                WHERE ElderlyID = ? AND ExaminationType = 'INITIAL' AND Status = ?
                """, resident, status).isEmpty();
    }

    /** True when the resident has another pending exam in the routine chain (initial, periodic or follow-up). */
    public boolean hasPending(Connection connection, int resident, int exceptExam) throws SQLException {
        return !nextExam(connection, resident, exceptExam).isEmpty();
    }

    /** The resident's earliest pending routine exam other than {@code exceptExam}, or an empty map. */
    public Map<String, Object> nextExam(Connection connection, int resident, int exceptExam) throws SQLException {
        return one(connection, """
                SELECT TOP (1) m.MedicalRecordID AS id, m.ExaminationType AS type, m.ScheduledAt AS scheduled,
                       m.DoctorID AS doctorId, u.FullName AS doctor
                FROM dbo.MedicalRecords m LEFT JOIN dbo.Users u ON u.UserID = m.DoctorID
                WHERE m.ElderlyID = ? AND m.Status = 'SCHEDULED' AND m.ExaminationType IN ('INITIAL','PERIODIC','FOLLOW_UP')
                  AND m.MedicalRecordID <> ?
                ORDER BY m.ScheduledAt
                """, resident, exceptExam);
    }

    public boolean hasPendingOfType(Connection connection, int resident, String type) throws SQLException {
        return !one(connection, """
                SELECT TOP (1) MedicalRecordID FROM dbo.MedicalRecords WHERE ElderlyID = ? AND Status = 'SCHEDULED' AND ExaminationType = ?
                """, resident, type).isEmpty();
    }

    /** Locks an active doctor account. Returns false when there is none. */
    public boolean lockDoctor(Connection connection, int doctor) throws SQLException {
        return !one(connection, """
                SELECT u.UserID FROM dbo.Users u WITH (UPDLOCK, HOLDLOCK) JOIN dbo.Roles r ON r.RoleID = u.RoleID
                WHERE u.UserID = ? AND r.RoleName = 'Doctor' AND u.Status = 'ACTIVE'
                """, doctor).isEmpty();
    }

    /** True when the doctor has another pending exam starting less than {@code minutes} before or after this time. */
    public boolean doctorBusy(Connection connection, int doctor, LocalDateTime at, int minutes, int exceptExam)
            throws SQLException {
        return !one(connection, """
                SELECT TOP (1) MedicalRecordID FROM dbo.MedicalRecords
                WHERE DoctorID = ? AND ABS(DATEDIFF(MINUTE, ScheduledAt, ?)) < ? AND Status = 'SCHEDULED'
                  AND MedicalRecordID <> ?
                """, doctor, at, minutes, exceptExam).isEmpty();
    }

    // ---- Changes ----

    /** The reason of an urgent exam or follow-up is kept in Symptoms until the doctor records the result. */
    public int insertExam(Connection connection, int resident, int doctor, LocalDateTime at, String type, String reason)
            throws SQLException {
        return insert(connection, """
                INSERT INTO dbo.MedicalRecords (ElderlyID, DoctorID, ScheduledAt, ExaminationType, Status, Symptoms)
                OUTPUT inserted.MedicalRecordID VALUES (?, ?, ?, ?, 'SCHEDULED', ?)
                """, resident, doctor, at, type, reason);
    }

    /** Remembers which exam booked this follow-up, so the follow-up can show what it checks again. */
    public void linkFollowUp(Connection connection, int followUp, int source) throws SQLException {
        update(connection, "UPDATE dbo.MedicalRecords SET FollowUpOfID = ? WHERE MedicalRecordID = ?", source, followUp);
    }

    /** Turns a pending exam not yet started into the follow-up of {@code source}: new time, doctor and reason. */
    public boolean rebookAsFollowUp(Connection connection, int id, int source, LocalDateTime at, int doctor, String reason)
            throws SQLException {
        return update(connection, """
                UPDATE dbo.MedicalRecords SET ScheduledAt = ?, DoctorID = ?, ExaminationType = 'FOLLOW_UP', Symptoms = ?,
                       FollowUpOfID = ?
                WHERE MedicalRecordID = ? AND Status = 'SCHEDULED' AND StartedAt IS NULL
                """, at, doctor, reason, source, id) == 1;
    }

    /** Locks one exam. Empty map when it does not exist. */
    public Map<String, Object> lockExam(Connection connection, int id) throws SQLException {
        return one(connection, """
                SELECT m.ElderlyID AS resident, m.ExaminationType AS type, m.Status AS status, m.DoctorID AS doctorId,
                       m.ScheduledAt AS scheduled, m.StartedAt AS started, e.FullName AS elderly
                FROM dbo.MedicalRecords m WITH (UPDLOCK, HOLDLOCK) JOIN dbo.ElderlyProfiles e ON e.ElderlyID = m.ElderlyID
                WHERE m.MedicalRecordID = ?
                """, id);
    }

    public void reschedule(Connection connection, int id, LocalDateTime at, int doctor) throws SQLException {
        update(connection, "UPDATE dbo.MedicalRecords SET ScheduledAt = ?, DoctorID = ? WHERE MedicalRecordID = ?", at, doctor, id);
    }

    public void cancel(Connection connection, int id) throws SQLException {
        update(connection, "UPDATE dbo.MedicalRecords SET Status = 'CANCELLED' WHERE MedicalRecordID = ?", id);
    }

    /** Marks pending exams scheduled before this time as MISSED and returns them. A started exam is not missed. */
    public List<Map<String, Object>> markMissed(Connection connection, LocalDateTime before) throws SQLException {
        return rows(connection, """
                UPDATE m SET Status = 'MISSED'
                OUTPUT inserted.MedicalRecordID AS id, inserted.DoctorID AS doctorId, inserted.ScheduledAt AS scheduled,
                       e.FullName AS elderly
                FROM dbo.MedicalRecords m JOIN dbo.ElderlyProfiles e ON e.ElderlyID = m.ElderlyID
                WHERE m.Status = 'SCHEDULED' AND m.StartedAt IS NULL AND m.ScheduledAt < ?
                  -- a resident who left misses no periodic/follow-up exam; the initial exam keeps its own flow
                  AND (e.Status = 'ACTIVE' OR m.ExaminationType = 'INITIAL')
                """, before);
    }

    // ---- Notifications ----

    public void notifyUser(Connection connection, int user, String title, String content) throws SQLException {
        update(connection, """
                INSERT INTO dbo.Notifications (UserID, Title, Content, NotificationType) VALUES (?, ?, ?, 'EXAMINATION')
                """, user, title, content);
    }

    /** Notifies every active account with this role. An empty position means any position. */
    public void notifyRole(Connection connection, String role, String position, String title, String content)
            throws SQLException {
        update(connection, """
                INSERT INTO dbo.Notifications (UserID, Title, Content, NotificationType)
                SELECT u.UserID, ?, ?, 'EXAMINATION' FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID = u.RoleID
                WHERE r.RoleName = ? AND u.Status = 'ACTIVE' AND (? = N'' OR u.Position = ?)
                """, title, content, role, position, position);
    }

    /** True when an examination notification with this content was already sent. */
    public boolean notified(Connection connection, String content) throws SQLException {
        return !one(connection, """
                SELECT TOP (1) NotificationID FROM dbo.Notifications WHERE NotificationType = 'EXAMINATION' AND Content = ?
                """, content).isEmpty();
    }
}

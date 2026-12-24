package com.eldercare.repository;

import com.eldercare.dto.PrescriptionDraft;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.eldercare.utils.Jdbc.insert;
import static com.eldercare.utils.Jdbc.one;
import static com.eldercare.utils.Jdbc.rows;
import static com.eldercare.utils.Jdbc.update;

/**
 * Prescriptions, medicine receipts and the medication administration record (MedicationSchedules).
 * Prescription status: CONFIRMED (waiting for the medicine) -> ACTIVE -> COMPLETED, EXPIRED if undelivered past EndDate, or STOPPED by a doctor.
 * Schedule status: PENDING -> GIVEN, REFUSED or MISSED; CANCELLED when stopped.
 */
public final class MedicationRepository {
    /** A finished prescription stays on the family page this many days after its end date. */
    private static final int FINISHED_VISIBLE_DAYS = 30;
    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("HH:mm");

    /** Columns shared by every prescription query. Needs aliases p (Prescriptions), m (MedicalRecords), e (ElderlyProfiles). */
    private static final String COLUMNS = """
            p.PrescriptionID AS id, p.MedicalRecordID AS exam, p.MedicineName AS name, p.Strength AS strength,
            p.AdministrationRoute AS route, p.Dosage AS dosage, p.StockUnit AS unit, p.Frequency AS times,
            p.StartDate AS starts, p.EndDate AS ends, p.Instructions AS instructions, p.Status AS status,
            m.ElderlyID AS resident, m.DoctorID AS doctorId, m.ExaminationDate AS examined, m.Diagnosis AS findings,
            e.FullName AS elderly, d.FullName AS doctor
            """;
    private static final String FROM = """
            FROM dbo.Prescriptions p JOIN dbo.MedicalRecords m ON m.MedicalRecordID = p.MedicalRecordID
            JOIN dbo.ElderlyProfiles e ON e.ElderlyID = m.ElderlyID LEFT JOIN dbo.Users d ON d.UserID = m.DoctorID
            """;

    // ---- Doctor ----

    public int insertPrescription(Connection connection, int exam, PrescriptionDraft draft) throws SQLException {
        String times = draft.times().stream().map(time -> time.format(HOUR)).collect(Collectors.joining(", "));
        return insert(connection, """
                INSERT INTO dbo.Prescriptions (MedicalRecordID, MedicineName, Dosage, Frequency, Instructions, StartDate,
                       EndDate, Status, AdministrationRoute, Strength, StockUnit)
                OUTPUT INSERTED.PrescriptionID VALUES (?, ?, ?, ?, ?, ?, ?, 'CONFIRMED', ?, ?, ?)
                """, exam, draft.name(), draft.dose().stripTrailingZeros().toPlainString(), times, draft.instructions(),
                draft.starts(), draft.ends(), draft.route(), draft.strength(), draft.unit());
    }

    /** Prescriptions of a resident that are still in use or waiting to start. */
    public List<Map<String, Object>> current(Connection connection, int resident) throws SQLException {
        return rows(connection, "SELECT " + COLUMNS + FROM + """
                WHERE m.ElderlyID = ? AND p.Status IN ('CONFIRMED', 'ACTIVE')
                ORDER BY p.StartDate, p.PrescriptionID
                """, resident);
    }

    public List<Map<String, Object>> forExam(Connection connection, int exam) throws SQLException {
        return rows(connection, "SELECT " + COLUMNS + FROM + "WHERE p.MedicalRecordID = ? ORDER BY p.PrescriptionID", exam);
    }

    /** Stops a prescription of this resident and cancels its doses not given yet. Returns false when nothing changed. */
    public boolean stop(Connection connection, int prescription, int resident) throws SQLException {
        int changed = update(connection, """
                UPDATE p SET Status = 'STOPPED' FROM dbo.Prescriptions p
                JOIN dbo.MedicalRecords m ON m.MedicalRecordID = p.MedicalRecordID
                WHERE p.PrescriptionID = ? AND m.ElderlyID = ?
                  AND p.Status IN ('CONFIRMED', 'ACTIVE')
                """, prescription, resident);
        update(connection, "UPDATE dbo.MedicationSchedules SET Status = 'CANCELLED' WHERE PrescriptionID = ? AND Status = 'PENDING'",
                prescription);
        return changed > 0;
    }

    /** The exam and resident details printed at the top of a prescription sheet, or an empty map. */
    public Map<String, Object> sheet(Connection connection, int exam) throws SQLException {
        return one(connection, """
                SELECT m.MedicalRecordID AS exam, m.ElderlyID AS resident, m.ExaminationDate AS examined, m.Diagnosis AS findings, m.TreatmentPlan AS advice,
                       e.FullName AS elderly, e.CitizenId AS citizenId, e.DateOfBirth AS born, e.Gender AS gender,
                       e.Address AS address, d.FullName AS doctor
                FROM dbo.MedicalRecords m JOIN dbo.ElderlyProfiles e ON e.ElderlyID = m.ElderlyID
                LEFT JOIN dbo.Users d ON d.UserID = m.DoctorID
                WHERE m.MedicalRecordID = ?
                """, exam);
    }

    // ---- Family ----

    /** Prescriptions of the residents this account is a verified family member of, newest exam first. */
    public List<Map<String, Object>> family(Connection connection, int user) throws SQLException {
        return rows(connection, "SELECT " + COLUMNS + FROM + """
                WHERE EXISTS (SELECT 1 FROM dbo.FamilyRelationships f WHERE f.ElderlyID = m.ElderlyID
                              AND f.FamilyUserID = ? AND f.VerificationStatus = 'VERIFIED')
                  AND (p.Status NOT IN ('COMPLETED', 'EXPIRED') OR p.EndDate >= DATEADD(DAY, ?, CAST(GETDATE() AS date)))
                ORDER BY m.ExaminationDate DESC, p.MedicalRecordID DESC, p.PrescriptionID
                """, user, -FINISHED_VISIBLE_DAYS);
    }

    /** Recent doses (excluding cancelled) of verified elderly residents for this family account, newest first. */
    public List<Map<String, Object>> familyDoses(Connection connection, int user, LocalDateTime from, LocalDateTime to) throws SQLException {
        return rows(connection, """
                SELECT TOP (100) s.ScheduleID AS id, s.ScheduledTime AS scheduled, s.Status AS status, s.AdministeredAt AS given,
                       s.ActualDosage AS actual, s.Notes AS notes, u.FullName AS nurse,
                       p.PrescriptionID AS prescription, p.MedicineName AS name, p.Strength AS strength,
                       p.AdministrationRoute AS route, p.Dosage AS dosage, p.StockUnit AS unit,
                       e.FullName AS elderly, m.ElderlyID AS resident
                FROM dbo.MedicationSchedules s
                JOIN dbo.Prescriptions p ON p.PrescriptionID = s.PrescriptionID
                JOIN dbo.MedicalRecords m ON m.MedicalRecordID = p.MedicalRecordID
                JOIN dbo.ElderlyProfiles e ON e.ElderlyID = m.ElderlyID
                LEFT JOIN dbo.Users u ON u.UserID = s.AdministeredBy
                WHERE s.Status <> 'CANCELLED'
                  AND EXISTS (SELECT 1 FROM dbo.FamilyRelationships f
                              WHERE f.ElderlyID = m.ElderlyID AND f.FamilyUserID = ? AND f.VerificationStatus = 'VERIFIED')
                  AND s.ScheduledTime >= ? AND s.ScheduledTime < ?
                ORDER BY s.ScheduledTime DESC, e.FullName
                """, user, from, to);
    }

    public boolean isVerifiedFamily(Connection connection, int user, int resident) throws SQLException {
        return !one(connection, """
                SELECT TOP (1) 1 AS ok FROM dbo.FamilyRelationships WHERE FamilyUserID = ? AND ElderlyID = ?
                  AND VerificationStatus = 'VERIFIED'
                """, user, resident).isEmpty();
    }

    // ---- Nurse: receiving medicine ----

    /** Prescriptions still waiting for the family's medicine, for the nurse to receive. */
    public List<Map<String, Object>> toReceive(Connection connection) throws SQLException {
        return rows(connection, "SELECT " + COLUMNS + FROM + """
                WHERE p.Status = 'CONFIRMED' AND e.Status = 'ACTIVE' ORDER BY e.FullName, p.PrescriptionID
                """);
    }

    public Map<String, Object> lockPrescription(Connection connection, int prescription) throws SQLException {
        return one(connection, "SELECT " + COLUMNS + FROM.replace("dbo.Prescriptions p", "dbo.Prescriptions p WITH (UPDLOCK, ROWLOCK)")
                + "WHERE p.PrescriptionID = ?", prescription);
    }

    /** Verified, active family accounts of a resident: the people who can hand over medicine. */
    public List<Map<String, Object>> familyMembers(Connection connection, int resident) throws SQLException {
        return rows(connection, """
                SELECT u.UserID AS id, u.FullName AS name FROM dbo.FamilyRelationships f
                JOIN dbo.Users u ON u.UserID = f.FamilyUserID
                WHERE f.ElderlyID = ? AND f.VerificationStatus = 'VERIFIED' AND u.Status = 'ACTIVE' ORDER BY u.FullName
                """, resident);
    }

    public List<Map<String, Object>> receipts(Connection connection, int prescription) throws SQLException {
        return rows(connection, """
                SELECT t.ReceiptID AS id, t.ReceivedAt AS received,
                       t.VerificationStatus AS status, t.Notes AS notes, s.FullName AS supplier, r.FullName AS receiver
                FROM dbo.MedicineTransactions t LEFT JOIN dbo.Users s ON s.UserID = t.SuppliedBy
                JOIN dbo.Users r ON r.UserID = t.ReceivedBy
                WHERE t.PrescriptionID = ? ORDER BY t.ReceivedAt DESC
                """, prescription);
    }

    /** Recent medicine receipts (accepted or rejected) in the last {@code days} days, newest first. */
    public List<Map<String, Object>> recentReceipts(Connection connection, int days) throws SQLException {
        return rows(connection, """
                SELECT TOP (30) t.ReceiptID AS id, t.ReceivedAt AS received, t.Quantity AS quantity,
                       t.ExpiryDate AS expiry, t.VerificationStatus AS status, t.Notes AS notes,
                       s.FullName AS supplier, r.FullName AS receiver,
                       p.MedicineName AS name, p.Strength AS strength, p.StockUnit AS unit,
                       p.Status AS medStatus, e.FullName AS elderly
                FROM dbo.MedicineTransactions t
                JOIN dbo.Prescriptions p ON p.PrescriptionID = t.PrescriptionID
                JOIN dbo.MedicalRecords m ON m.MedicalRecordID = p.MedicalRecordID
                JOIN dbo.ElderlyProfiles e ON e.ElderlyID = m.ElderlyID
                LEFT JOIN dbo.Users s ON s.UserID = t.SuppliedBy
                JOIN dbo.Users r ON r.UserID = t.ReceivedBy
                WHERE t.TransactionType = 'RECEIPT'
                  AND t.ReceivedAt >= DATEADD(DAY, ?, SYSDATETIME())
                ORDER BY t.ReceivedAt DESC
                """, -days);
    }

    public void insertReceipt(Connection connection, int prescription, int supplier, int nurse, BigDecimal quantity,
                              LocalDate expiry, String status, String notes) throws SQLException {
        update(connection, """
                INSERT INTO dbo.MedicineTransactions (PrescriptionID, SuppliedBy, ReceivedBy, Quantity, ExpiryDate,
                       VerificationStatus, Notes, TransactionType)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'RECEIPT')
                """, prescription, supplier, nurse, quantity, expiry, status, notes);
    }

    public void activate(Connection connection, int prescription) throws SQLException {
        update(connection, "UPDATE dbo.Prescriptions SET Status = 'ACTIVE' WHERE PrescriptionID = ? AND Status = 'CONFIRMED'",
                prescription);
    }

    public void insertSchedule(Connection connection, int prescription, LocalDateTime at) throws SQLException {
        update(connection, "INSERT INTO dbo.MedicationSchedules (PrescriptionID, ScheduledTime, Status, QuantityUsed) VALUES (?, ?, 'PENDING', 0)",
                prescription, at);
    }

    // ---- Nurse: administration record ----

    /** Doses from a time range, plus earlier doses still pending. */
    public List<Map<String, Object>> doses(Connection connection, LocalDateTime from, LocalDateTime to) throws SQLException {
        return rows(connection, """
                SELECT s.ScheduleID AS id, s.ScheduledTime AS scheduled, s.Status AS status, s.AdministeredAt AS given,
                       s.ActualDosage AS actual, s.Notes AS notes, u.FullName AS nurse,
                       p.PrescriptionID AS prescription, p.MedicineName AS name, p.Strength AS strength,
                       p.AdministrationRoute AS route, p.Dosage AS dosage, p.StockUnit AS unit, p.Instructions AS instructions,
                       e.FullName AS elderly, m.ElderlyID AS resident, room.name AS room
                FROM dbo.MedicationSchedules s JOIN dbo.Prescriptions p ON p.PrescriptionID = s.PrescriptionID
                JOIN dbo.MedicalRecords m ON m.MedicalRecordID = p.MedicalRecordID
                JOIN dbo.ElderlyProfiles e ON e.ElderlyID = m.ElderlyID
                LEFT JOIN dbo.Users u ON u.UserID = s.AdministeredBy
                OUTER APPLY (SELECT TOP (1) CONCAT(l.BuildingName, N' · ', rm.RoomNumber) AS name
                             FROM dbo.ResidencyRecords r JOIN dbo.Beds b ON b.BedID = r.BedID
                             JOIN dbo.Rooms rm ON rm.RoomID = b.RoomID JOIN dbo.FacilityLocations l ON l.FloorID = rm.FloorID
                             WHERE r.ElderlyID = m.ElderlyID AND r.Status = 'ACTIVE') room
                WHERE s.Status <> 'CANCELLED' AND e.Status = 'ACTIVE' -- residents who left get no more doses or reminders
                  AND (s.ScheduledTime >= ? AND s.ScheduledTime < ? OR s.Status = 'PENDING' AND s.ScheduledTime < ?)
                ORDER BY s.ScheduledTime, e.FullName
                """, from, to, from);
    }

    /** Doses strictly within a time range (used when viewing a date other than today). */
    public List<Map<String, Object>> dosesForRange(Connection connection, LocalDateTime from, LocalDateTime to) throws SQLException {
        return rows(connection, """
                SELECT s.ScheduleID AS id, s.ScheduledTime AS scheduled, s.Status AS status, s.AdministeredAt AS given,
                       s.ActualDosage AS actual, s.Notes AS notes, u.FullName AS nurse,
                       p.PrescriptionID AS prescription, p.MedicineName AS name, p.Strength AS strength,
                       p.AdministrationRoute AS route, p.Dosage AS dosage, p.StockUnit AS unit, p.Instructions AS instructions,
                       e.FullName AS elderly, m.ElderlyID AS resident, room.name AS room
                FROM dbo.MedicationSchedules s JOIN dbo.Prescriptions p ON p.PrescriptionID = s.PrescriptionID
                JOIN dbo.MedicalRecords m ON m.MedicalRecordID = p.MedicalRecordID
                JOIN dbo.ElderlyProfiles e ON e.ElderlyID = m.ElderlyID
                LEFT JOIN dbo.Users u ON u.UserID = s.AdministeredBy
                OUTER APPLY (SELECT TOP (1) CONCAT(l.BuildingName, N' · ', rm.RoomNumber) AS name
                             FROM dbo.ResidencyRecords r JOIN dbo.Beds b ON b.BedID = r.BedID
                             JOIN dbo.Rooms rm ON rm.RoomID = b.RoomID JOIN dbo.FacilityLocations l ON l.FloorID = rm.FloorID
                             WHERE r.ElderlyID = m.ElderlyID AND r.Status = 'ACTIVE') room
                WHERE s.Status <> 'CANCELLED' AND e.Status = 'ACTIVE'
                  AND s.ScheduledTime >= ? AND s.ScheduledTime < ?
                ORDER BY s.ScheduledTime, e.FullName
                """, from, to);
    }

    public Map<String, Object> lockDose(Connection connection, int dose) throws SQLException {
        return one(connection, """
                SELECT s.ScheduleID AS id, s.PrescriptionID AS prescription, s.ScheduledTime AS scheduled, s.Status AS status
                FROM dbo.MedicationSchedules s WITH (UPDLOCK, ROWLOCK) WHERE s.ScheduleID = ?
                """, dose);
    }

    public int recordDose(Connection connection, int dose, String status, int nurse, BigDecimal used, String actual,
                          String notes) throws SQLException {
        return update(connection, """
                UPDATE dbo.MedicationSchedules SET Status = ?, AdministeredBy = ?, AdministeredAt = GETDATE(),
                       QuantityUsed = ?, ActualDosage = ?, Notes = ?
                WHERE ScheduleID = ? AND Status = 'PENDING'
                """, status, nurse, used, actual, notes, dose);
    }

    /** Statuses of the latest recorded (given, refused or missed) doses of a prescription, newest first. */
    public List<String> lastOutcomes(Connection connection, int prescription, int count) throws SQLException {
        return rows(connection, """
                SELECT TOP (?) Status AS status FROM dbo.MedicationSchedules
                WHERE PrescriptionID = ? AND Status IN ('GIVEN', 'REFUSED', 'MISSED') ORDER BY ScheduledTime DESC
                """, count, prescription).stream().map(row -> (String) row.get("status")).toList();
    }

    /**
     * Marks doses still pending two hours after their time as MISSED (returning affected PrescriptionIDs),
     * expires undelivered CONFIRMED prescriptions past their end date, and completes ACTIVE prescriptions past
     * their end date with no pending doses.
     */
    public List<Integer> sweep(Connection connection, LocalDateTime missedBefore, LocalDate today, String autoMissedNote) throws SQLException {
        var autoMissed = rows(connection, """
                UPDATE dbo.MedicationSchedules
                SET Status = 'MISSED', Notes = COALESCE(Notes, ?)
                OUTPUT INSERTED.PrescriptionID AS prescription
                WHERE Status = 'PENDING' AND ScheduledTime < ?
                """, autoMissedNote, missedBefore).stream()
                .map(row -> ((Number) row.get("prescription")).intValue())
                .toList();
        update(connection, """
                UPDATE p SET Status = 'COMPLETED' FROM dbo.Prescriptions p
                WHERE p.Status = 'ACTIVE' AND p.EndDate < ?
                  AND NOT EXISTS (SELECT 1 FROM dbo.MedicationSchedules s WHERE s.PrescriptionID = p.PrescriptionID AND s.Status = 'PENDING')
                """, today);
        return autoMissed;
    }

    /** Undelivered CONFIRMED prescriptions whose last day is {@code today}, to check if all dose times already passed. */
    public List<Map<String, Object>> confirmedEndingOn(Connection connection, LocalDate today) throws SQLException {
        return rows(connection, """
                SELECT PrescriptionID AS id, StartDate AS starts, EndDate AS ends, Frequency AS times
                FROM dbo.Prescriptions
                WHERE Status = 'CONFIRMED' AND EndDate = ?
                """, today);
    }

    /** Marks a CONFIRMED prescription as EXPIRED when no future dose slots remain. True when it changed. */
    public boolean expirePrescription(Connection connection, int prescription) throws SQLException {
        return update(connection, "UPDATE dbo.Prescriptions SET Status = 'EXPIRED' WHERE PrescriptionID = ? AND Status = 'CONFIRMED'",
                prescription) > 0;
    }

    /** Expires the undelivered prescriptions whose end date has passed and returns their ids. */
    public List<Integer> expireEnded(Connection connection, LocalDate today) throws SQLException {
        return rows(connection, """
                UPDATE dbo.Prescriptions SET Status = 'EXPIRED' OUTPUT INSERTED.PrescriptionID AS id
                WHERE Status = 'CONFIRMED' AND EndDate < ?
                """, today).stream().map(row -> ((Number) row.get("id")).intValue()).toList();
    }

    /** Undelivered prescriptions whose first day has come: the family still has to bring the medicine. */
    public List<Integer> waitingStarted(Connection connection, LocalDate today) throws SQLException {
        return rows(connection, """
                SELECT PrescriptionID AS id FROM dbo.Prescriptions
                WHERE Status = 'CONFIRMED' AND StartDate <= ? AND EndDate >= ?
                """, today, today).stream().map(row -> ((Number) row.get("id")).intValue()).toList();
    }

    /**
     * Active nurses whose shift covers this time, on the resident's floor or with no floor set. A shift is WorkDate +
     * StartTime to EndTime, ending the next day when EndTime is earlier (the night shift).
     */
    public List<Integer> nursesOnShift(Connection connection, int resident, LocalDateTime at) throws SQLException {
        return rows(connection, """
                SELECT DISTINCT u.UserID AS id FROM dbo.ShiftAssignments s
                JOIN dbo.Users u ON u.UserID = s.EmployeeID AND u.Position = 'Nurse' AND u.Status = 'ACTIVE'
                CROSS APPLY (SELECT DATEADD(MINUTE, DATEDIFF(MINUTE, CAST('00:00' AS time), s.StartTime), CAST(s.WorkDate AS datetime2)) AS starts) a
                CROSS APPLY (SELECT DATEADD(MINUTE, (DATEDIFF(MINUTE, s.StartTime, s.EndTime) + 1440) % 1440, a.starts) AS ends) b
                WHERE COALESCE(s.Status, 'ACTIVE') <> 'CANCELLED' AND ? >= a.starts AND ? < b.ends
                  AND (s.FloorID IS NULL OR s.FloorID IN (SELECT rm.FloorID FROM dbo.ResidencyRecords r
                       JOIN dbo.Beds bd ON bd.BedID = r.BedID JOIN dbo.Rooms rm ON rm.RoomID = bd.RoomID
                       WHERE r.ElderlyID = ? AND r.Status = 'ACTIVE'))
                """, at, at, resident).stream().map(row -> (Integer) row.get("id")).toList();
    }

    public List<Integer> activeNurses(Connection connection) throws SQLException {
        return rows(connection, """
                SELECT u.UserID AS id FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID = u.RoleID
                WHERE r.RoleName = 'Staff' AND u.Position = 'Nurse' AND u.Status = 'ACTIVE'
                """).stream().map(row -> (Integer) row.get("id")).toList();
    }

    /** True when this user got a notification with this content in the last {@code minutes} minutes. */
    public boolean notifiedWithin(Connection connection, int user, String content, int minutes) throws SQLException {
        return !one(connection, """
                SELECT TOP (1) NotificationID FROM dbo.Notifications
                WHERE UserID = ? AND Content = ? AND CreatedAt >= DATEADD(MINUTE, ?, SYSDATETIME())
                """, user, content, -minutes).isEmpty();
    }

    /** True when this notice was already sent to anyone, so a one-time notice is not repeated. */
    public boolean notified(Connection connection, String content) throws SQLException {
        return !one(connection, "SELECT TOP (1) NotificationID FROM dbo.Notifications WHERE Content = ?", content).isEmpty();
    }

    public String residentName(Connection connection, int resident) throws SQLException {
        return (String) one(connection, "SELECT FullName AS name FROM dbo.ElderlyProfiles WHERE ElderlyID = ?", resident).get("name");
    }

    // ---- Notifications ----

    public void notifyUser(Connection connection, int user, String title, String content) throws SQLException {
        update(connection, "INSERT INTO dbo.Notifications (UserID, Title, Content, NotificationType) VALUES (?, ?, ?, 'MEDICATION')",
                user, title, content);
    }

    /** Notifies every active nurse. */
    public void notifyNurses(Connection connection, String title, String content) throws SQLException {
        update(connection, """
                INSERT INTO dbo.Notifications (UserID, Title, Content, NotificationType)
                SELECT u.UserID, ?, ?, 'MEDICATION' FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID = u.RoleID
                WHERE r.RoleName = 'Staff' AND u.Position = 'Nurse' AND u.Status = 'ACTIVE'
                """, title, content);
    }

    /** Notifies the verified, active family accounts of a resident. */
    public void notifyFamily(Connection connection, int resident, String title, String content) throws SQLException {
        update(connection, """
                INSERT INTO dbo.Notifications (UserID, Title, Content, NotificationType)
                SELECT u.UserID, ?, ?, 'MEDICATION' FROM dbo.FamilyRelationships f JOIN dbo.Users u ON u.UserID = f.FamilyUserID
                WHERE f.ElderlyID = ? AND f.VerificationStatus = 'VERIFIED' AND u.Status = 'ACTIVE'
                """, title, content, resident);
    }

    /** Dose times stored as "08:00, 20:00". */
    public static List<LocalTime> times(Object value) {
        return java.util.Arrays.stream(String.valueOf(value).split(","))
                .map(String::strip).filter(text -> !text.isEmpty()).map(LocalTime::parse).sorted().toList();
    }
}

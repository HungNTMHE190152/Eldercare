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
 * Prescription status: CONFIRMED (waiting for the medicine) -> ACTIVE -> COMPLETED, or STOPPED by a doctor.
 * A family question is open while ClarificationRequest is set and ClarificationResponse is empty. Schedule status: PENDING -> GIVEN, REFUSED or MISSED; CANCELLED when stopped.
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
            p.ClarificationRequest AS question, p.ClarificationResponse AS answer,
            m.ElderlyID AS resident, m.DoctorID AS doctorId, m.ExaminationDate AS examined, m.Diagnosis AS findings,
            e.FullName AS elderly, d.FullName AS doctor,
            (SELECT COALESCE(SUM(t.Quantity), 0) FROM dbo.MedicineTransactions t
              WHERE t.PrescriptionID = p.PrescriptionID AND t.VerificationStatus = 'ACCEPTED') AS received,
            (SELECT COALESCE(SUM(s.QuantityUsed), 0) FROM dbo.MedicationSchedules s
              WHERE s.PrescriptionID = p.PrescriptionID) AS used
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

    /** Prescriptions whose family asked a question, for the doctor who wrote them. */
    public List<Map<String, Object>> questions(Connection connection, int doctor) throws SQLException {
        return rows(connection, "SELECT " + COLUMNS + FROM + """
                WHERE m.DoctorID = ? AND p.ClarificationRequest IS NOT NULL AND p.ClarificationResponse IS NULL
                  AND p.Status IN ('CONFIRMED', 'ACTIVE') ORDER BY p.MedicalRecordID, p.PrescriptionID
                """, doctor);
    }

    // ---- Family ----

    /** Prescriptions of the residents this account is a verified family member of, newest exam first. */
    public List<Map<String, Object>> family(Connection connection, int user) throws SQLException {
        return rows(connection, "SELECT " + COLUMNS + FROM + """
                WHERE EXISTS (SELECT 1 FROM dbo.FamilyRelationships f WHERE f.ElderlyID = m.ElderlyID
                              AND f.FamilyUserID = ? AND f.VerificationStatus = 'VERIFIED')
                  AND (p.Status <> 'COMPLETED' OR p.EndDate >= DATEADD(DAY, ?, CAST(GETDATE() AS date)))
                ORDER BY m.ExaminationDate DESC, p.MedicalRecordID DESC, p.PrescriptionID
                """, user, -FINISHED_VISIBLE_DAYS);
    }

    /** The prescriptions written at one exam, locked for an update. */
    public List<Map<String, Object>> lockOrder(Connection connection, int exam) throws SQLException {
        return rows(connection, "SELECT " + COLUMNS + FROM.replace("dbo.Prescriptions p", "dbo.Prescriptions p WITH (UPDLOCK, ROWLOCK)")
                + "WHERE p.MedicalRecordID = ? ORDER BY p.PrescriptionID", exam);
    }

    public boolean isVerifiedFamily(Connection connection, int user, int resident) throws SQLException {
        return !one(connection, """
                SELECT TOP (1) 1 AS ok FROM dbo.FamilyRelationships WHERE FamilyUserID = ? AND ElderlyID = ?
                  AND VerificationStatus = 'VERIFIED'
                """, user, resident).isEmpty();
    }

    public int ask(Connection connection, int exam, String question) throws SQLException {
        return update(connection, """
                UPDATE dbo.Prescriptions SET ClarificationRequest = ?, ClarificationResponse = NULL
                WHERE MedicalRecordID = ? AND Status IN ('CONFIRMED', 'ACTIVE')
                  AND (ClarificationRequest IS NULL OR ClarificationResponse IS NOT NULL)
                """, question, exam);
    }

    public int answer(Connection connection, int exam, String answer) throws SQLException {
        return update(connection, """
                UPDATE dbo.Prescriptions SET ClarificationResponse = ?
                WHERE MedicalRecordID = ? AND ClarificationRequest IS NOT NULL AND ClarificationResponse IS NULL
                """, answer, exam);
    }

    // ---- Nurse: receiving medicine ----

    /** Confirmed or active prescriptions, for the nurse to receive medicine and check stock. */
    public List<Map<String, Object>> stock(Connection connection) throws SQLException {
        return rows(connection, "SELECT " + COLUMNS + FROM + """
                WHERE p.Status IN ('CONFIRMED', 'ACTIVE') AND e.Status = 'ACTIVE'
                ORDER BY CASE p.Status WHEN 'CONFIRMED' THEN 0 ELSE 1 END, e.FullName, p.PrescriptionID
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
                SELECT t.ReceiptID AS id, t.Quantity AS quantity, t.ExpiryDate AS expiry, t.ReceivedAt AS received,
                       t.VerificationStatus AS status, t.Notes AS notes, s.FullName AS supplier, r.FullName AS receiver
                FROM dbo.MedicineTransactions t LEFT JOIN dbo.Users s ON s.UserID = t.SuppliedBy
                JOIN dbo.Users r ON r.UserID = t.ReceivedBy
                WHERE t.PrescriptionID = ? ORDER BY t.ReceivedAt DESC
                """, prescription);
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
                WHERE s.Status <> 'CANCELLED'
                  AND (s.ScheduledTime >= ? AND s.ScheduledTime < ? OR s.Status = 'PENDING' AND s.ScheduledTime < ?)
                ORDER BY s.ScheduledTime, e.FullName
                """, from, to, from);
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

    public int pendingDoses(Connection connection, int prescription) throws SQLException {
        return (Integer) one(connection, "SELECT COUNT(*) AS n FROM dbo.MedicationSchedules WHERE PrescriptionID = ? AND Status = 'PENDING'",
                prescription).get("n");
    }

    /** Marks doses still pending two hours after their time as MISSED and ends prescriptions past their last day. */
    public void sweep(Connection connection, LocalDateTime missedBefore, LocalDate today) throws SQLException {
        update(connection, "UPDATE dbo.MedicationSchedules SET Status = 'MISSED' WHERE Status = 'PENDING' AND ScheduledTime < ?",
                missedBefore);
        update(connection, """
                UPDATE p SET Status = 'COMPLETED' FROM dbo.Prescriptions p
                WHERE p.Status = 'ACTIVE' AND p.EndDate < ?
                  AND NOT EXISTS (SELECT 1 FROM dbo.MedicationSchedules s WHERE s.PrescriptionID = p.PrescriptionID AND s.Status = 'PENDING')
                """, today);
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

    /** True when a medication notification with this title and a content starting with this text was sent today. */
    public boolean notifiedToday(Connection connection, String title, String contentStart) throws SQLException {
        return !one(connection, """
                SELECT TOP (1) NotificationID FROM dbo.Notifications WHERE NotificationType = 'MEDICATION'
                  AND Title = ? AND LEFT(Content, ?) = ? AND CreatedAt >= CAST(CAST(GETDATE() AS date) AS datetime)
                """, title, contentStart.length(), contentStart).isEmpty();
    }

    /** Dose times stored as "08:00, 20:00". */
    public static List<LocalTime> times(Object value) {
        return java.util.Arrays.stream(String.valueOf(value).split(","))
                .map(String::strip).filter(text -> !text.isEmpty()).map(LocalTime::parse).sorted().toList();
    }
}

package com.eldercare.repository;

import com.eldercare.dto.CarePlanDraft;
import com.eldercare.dto.CareTaskAssignment;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import static com.eldercare.utils.Jdbc.insert;
import static com.eldercare.utils.Jdbc.one;
import static com.eldercare.utils.Jdbc.rows;
import static com.eldercare.utils.Jdbc.update;

/**
 * SQL for care plans, examinations, health records, shifts and care tasks.
 */
public final class CareRepository {
    private static final String PLAN = """
            SELECT p.CarePlanID AS id, p.ElderlyID AS resident, p.PlanName AS title, p.Description AS description,
                   p.StartDate AS starts, p.EndDate AS ends, p.Status AS status, p.FamilyFeedback AS feedback,
                   p.PreviousPlanID AS previousId,p.ConfirmedAt AS confirmedAt,p.FeedbackAt AS feedbackAt,
                   author.FullName AS author,reviewer.FullName AS confirmer,e.FullName AS elderly
            FROM dbo.CarePlans p JOIN dbo.ElderlyProfiles e ON e.ElderlyID = p.ElderlyID
            JOIN dbo.Users author ON author.UserID=p.CreatedBy
            LEFT JOIN dbo.Users reviewer ON reviewer.UserID=p.ConfirmedBy
            """;
    /** Restricts plans to residents the family member is verified for. Takes the family user ID. */
    private static final String VERIFIED_FAMILY = """
            EXISTS (SELECT 1 FROM dbo.FamilyRelationships f WHERE f.ElderlyID = p.ElderlyID
                    AND f.FamilyUserID = ? AND f.VerificationStatus = 'VERIFIED')
            """;
    private static final String TASKS = """
            SELECT t.TaskID AS id,t.TaskName AS title,t.TaskType AS type,t.Description AS description,t.ScheduledTime AS scheduled,
                   t.Status AS status, e.FullName AS elderly, u.FullName AS staff, s.ShiftName AS shift,
                   t.CarePlanID AS planId, t.AssignedEmployeeID AS employee, p.Status AS planStatus,
                   CONVERT(varchar(16), t.ScheduledTime, 126) AS localTime,
                   p.PlanName AS planTitle,s.WorkDate AS shiftDate,CONVERT(varchar(5),s.StartTime,108) AS shiftStart,
                   CONVERT(varchar(5),s.EndTime,108) AS shiftEnd,leader.FullName AS assignedBy,
                   t.CareCategory AS category, t.Result AS result, t.Notes AS notes,
                   t.IncidentOccurred AS incident, t.ReportedAt AS reportedAt, t.PerformedAt AS performedAt,
                   t.StartedAt AS startedAt,
                   CASE WHEN t.Status='PENDING' AND t.ReportedAt IS NULL AND t.ScheduledTime <= GETDATE()
                        THEN CAST(1 AS bit) ELSE CAST(0 AS bit) END AS startable,
                   CASE WHEN t.Status='IN_PROGRESS' AND t.ReportedAt IS NULL
                        THEN CAST(1 AS bit) ELSE CAST(0 AS bit) END AS reportable,
                   p.ElderlyID AS resident,e.MedicalHistory AS history,e.Allergies AS allergies,residentNeeds.needs,
                   dailyDiary.Status AS diaryStatus,dailyDiary.ManagerReviewNotes AS diaryReviewNotes,
                   CASE WHEN l.FloorID IS NOT NULL THEN CONCAT(l.BuildingName,N' · Tầng ',l.FloorNumber) END AS location
            FROM dbo.CareTasks t JOIN dbo.CarePlans p ON p.CarePlanID = t.CarePlanID
            JOIN dbo.ElderlyProfiles e ON e.ElderlyID = p.ElderlyID
            JOIN dbo.ShiftAssignments s ON s.AssignmentID = t.AssignmentID
            JOIN dbo.Users u ON u.UserID = t.AssignedEmployeeID
            JOIN dbo.Users leader ON leader.UserID = s.AssignedBy
            LEFT JOIN dbo.FacilityLocations l ON l.FloorID = s.FloorID
            OUTER APPLY (
                SELECT TOP (1) a.CareRequirements AS needs
                FROM dbo.ResidencyRecords r JOIN dbo.AdmissionRequests a ON a.RequestID=r.RequestID
                WHERE r.ElderlyID=e.ElderlyID AND r.Status='ACTIVE'
                ORDER BY r.StartDate DESC
            ) residentNeeds
            OUTER APPLY (
                SELECT TOP (1) d.Status,d.ManagerReviewNotes
                FROM dbo.DailyResidentDiaries d
                WHERE d.ElderlyID=p.ElderlyID AND d.DiaryDate=CAST(t.ScheduledTime AS date)
            ) dailyDiary
            """;
    private static final String DAILY_DIARY = """
            SELECT d.DiaryID AS id,d.ElderlyID AS resident,d.DiaryDate AS diaryDate,d.Status AS status,
                   d.MealsSummary AS meals,d.PersonalCareSummary AS personalCare,d.MobilitySummary AS mobility,
                   d.ExerciseSummary AS exercise,d.RecreationSummary AS recreation,d.RestSummary AS rest,
                   d.MedicationSummary AS medication,d.HealthSummary AS health,d.MentalSummary AS mental,
                   d.OtherSummary AS other,d.IncidentsSummary AS incidents,
                   d.IncompleteTasksSummary AS taskSummary,
                   d.StaffNotesSummary AS staffNotes,d.ManagerReviewNotes AS reviewNotes,d.SubmittedAt AS submittedAt,
                   d.RevisionRequestedAt AS revisionRequestedAt,d.StaffEditedAt AS staffEditedAt,d.ApprovedAt AS approvedAt,
                   d.PublishedAt AS publishedAt,e.FullName AS elderly
            FROM dbo.DailyResidentDiaries d JOIN dbo.ElderlyProfiles e ON e.ElderlyID=d.ElderlyID
            """;
    private static final String DAILY_DIARY_FEEDBACK_JSON = """
            CROSS APPLY OPENJSON(COALESCE(d.FamilyFeedbackJson,N'[]'))
            WITH (
                FamilyUserID INT '$.FamilyUserID',
                FeedbackText NVARCHAR(4000) '$.FeedbackText',
                SubmittedAt DATETIME2 '$.SubmittedAt',
                UpdatedAt DATETIME2 '$.UpdatedAt',
                AcknowledgedAt DATETIME2 '$.AcknowledgedAt'
            ) f
            """;

    // ---- Lists ----

    public List<Map<String, Object>> allPlans(Connection connection) throws SQLException {
        return rows(connection, PLAN + " ORDER BY p.CarePlanID DESC");
    }

    /** All active-plan tasks, including reported resident cancellations. */
    public List<Map<String, Object>> managerTasks(Connection connection) throws SQLException {
        return rows(connection, """
                SELECT t.TaskID AS id,t.CarePlanID AS planId,t.TaskName AS title,t.TaskType AS type,
                       t.CareCategory AS category,t.ScheduledTime AS scheduled,t.Status AS status,
                       t.Result AS result,t.Notes AS notes,t.IncidentOccurred AS incident,t.ReportedAt AS reportedAt,
                       t.PerformedAt AS performedAt,t.ReminderSentAt AS reminderSentAt,
                       e.FullName AS elderly,u.FullName AS staff,u.Position AS position,s.ShiftName AS shift,
                       CONCAT(l.BuildingName, N' · Tầng ', l.FloorNumber) AS location
                FROM dbo.CareTasks t JOIN dbo.CarePlans p ON p.CarePlanID=t.CarePlanID
                JOIN dbo.ElderlyProfiles e ON e.ElderlyID=p.ElderlyID
                LEFT JOIN dbo.Users u ON u.UserID=t.AssignedEmployeeID
                LEFT JOIN dbo.ShiftAssignments s ON s.AssignmentID=t.AssignmentID
                LEFT JOIN dbo.FacilityLocations l ON l.FloorID=s.FloorID
                WHERE p.Status='ACTIVE' AND (t.Status<>'CANCELLED' OR t.ReportedAt IS NOT NULL)
                ORDER BY CASE WHEN t.CareCategory='MEDICATION' AND t.Status IN ('PENDING','IN_PROGRESS') THEN 0 ELSE 1 END,
                         CASE WHEN t.Status IN ('PENDING','IN_PROGRESS') THEN 0 ELSE 1 END,t.TaskID DESC
                """);
    }

    /** Atomically claims the one manager reminder for a task that has not been reported yet. */
    public Map<String, Object> markManagerTaskReminderSent(Connection connection, int task) throws SQLException {
        return one(connection, """
                UPDATE t SET ReminderSentAt=SYSDATETIME()
                OUTPUT inserted.AssignedEmployeeID AS employee,inserted.TaskName AS title
                FROM dbo.CareTasks t JOIN dbo.CarePlans p ON p.CarePlanID=t.CarePlanID
                WHERE t.TaskID=? AND p.Status='ACTIVE' AND t.Status IN ('PENDING','IN_PROGRESS')
                  AND t.ReportedAt IS NULL AND t.AssignedEmployeeID IS NOT NULL AND t.ReminderSentAt IS NULL
                """, task);
    }

    public List<Map<String, Object>> activeResidents(Connection connection) throws SQLException {
        return rows(connection, """
                SELECT e.ElderlyID AS id, e.FullName AS name, room.name AS room,
                       CASE WHEN EXISTS (SELECT 1 FROM dbo.MedicalRecords m WHERE m.ElderlyID = e.ElderlyID
                            AND m.Status = 'COMPLETED' AND m.CareRecommendation IS NOT NULL) THEN 1 ELSE 0 END AS hasRecommendation,
                       planRow.CarePlanID AS planId, planRow.Status AS planStatus
                FROM dbo.ElderlyProfiles e
                OUTER APPLY (SELECT TOP (1) CONCAT(l.BuildingName, N' · ', rm.RoomNumber) AS name
                             FROM dbo.ResidencyRecords r JOIN dbo.Beds b ON b.BedID = r.BedID
                             JOIN dbo.Rooms rm ON rm.RoomID = b.RoomID JOIN dbo.FacilityLocations l ON l.FloorID = rm.FloorID
                             WHERE r.ElderlyID = e.ElderlyID AND r.Status = 'ACTIVE' ORDER BY r.ResidencyID DESC) room
                OUTER APPLY (SELECT TOP (1) p.CarePlanID, p.Status FROM dbo.CarePlans p
                             WHERE p.ElderlyID = e.ElderlyID
                               AND p.Status IN ('DRAFT','WAITING_FEEDBACK','REVISION_REQUIRED','FAMILY_ACCEPTED','CONFIRMED','ACTIVE')
                             ORDER BY p.CarePlanID DESC) planRow
                WHERE e.Status = 'ACTIVE'
                  AND EXISTS (SELECT 1 FROM dbo.ResidencyRecords r WHERE r.ElderlyID = e.ElderlyID AND r.Status = 'ACTIVE')
                ORDER BY e.FullName
                """);
    }

    /** Plans sent to a family member (not drafts). */
    public List<Map<String, Object>> familyPlans(Connection connection, int family) throws SQLException {
        return rows(connection, PLAN + " WHERE p.Status <> 'DRAFT' AND " + VERIFIED_FAMILY
                + " ORDER BY p.CarePlanID DESC", family);
    }

    /** All daily diaries for the manager. */
    public List<Map<String, Object>> dailyDiariesForManager(Connection connection) throws SQLException {
        return rows(connection, """
                SELECT d.DiaryID AS id,d.ElderlyID AS resident,d.DiaryDate AS diaryDate,d.Status AS status,
                       d.ManagerReviewNotes AS reviewNotes,d.SubmittedAt AS submittedAt,d.ApprovedAt AS approvedAt,
                       d.PublishedAt AS publishedAt,e.FullName AS elderly
                FROM dbo.DailyResidentDiaries d JOIN dbo.ElderlyProfiles e ON e.ElderlyID=d.ElderlyID
                ORDER BY d.DiaryDate DESC,e.FullName
                """);
    }

    /** Draft and returned diaries for days on which this staff member has an active assignment. */
    public List<Map<String, Object>> dailyDiariesForStaff(Connection connection, int staff) throws SQLException {
        return rows(connection, """
                SELECT d.DiaryID AS id,d.DiaryDate AS diaryDate,d.Status AS status,
                       d.ManagerReviewNotes AS reviewNotes,d.SubmittedAt AS submittedAt,
                       d.RevisionRequestedAt AS revisionRequestedAt,e.FullName AS elderly
                FROM dbo.DailyResidentDiaries d JOIN dbo.ElderlyProfiles e ON e.ElderlyID=d.ElderlyID
                WHERE d.Status IN ('DRAFT','REVISION_REQUIRED') AND EXISTS (
                    SELECT 1 FROM dbo.CarePlans p JOIN dbo.CareTasks t ON t.CarePlanID=p.CarePlanID
                    WHERE p.ElderlyID=d.ElderlyID
                      AND (d.Status<>'DRAFT' OR p.Status='ACTIVE')
                      AND CAST(t.ScheduledTime AS date)=d.DiaryDate AND t.AssignedEmployeeID=?
                      AND (t.Status<>'CANCELLED' OR t.ReportedAt IS NOT NULL))
                ORDER BY d.DiaryDate DESC,e.FullName
                """, staff);
    }

    /** Only published daily diaries for residents connected to this verified family account. */
    public List<Map<String, Object>> familyDailyDiaries(Connection connection, int family) throws SQLException {
        return rows(connection, DAILY_DIARY + """
                WHERE d.Status='PUBLISHED' AND EXISTS (
                    SELECT 1 FROM dbo.FamilyRelationships f WHERE f.ElderlyID=d.ElderlyID
                      AND f.FamilyUserID=? AND f.VerificationStatus='VERIFIED')
                ORDER BY d.DiaryDate DESC,e.FullName
                """, family);
    }

    /** One published diary visible to this verified family member. */
    public Map<String, Object> familyDailyDiary(Connection connection, int diary, int family) throws SQLException {
        return one(connection, DAILY_DIARY + """
                WHERE d.DiaryID=? AND d.Status='PUBLISHED' AND EXISTS (
                    SELECT 1 FROM dbo.FamilyRelationships f WHERE f.ElderlyID=d.ElderlyID
                      AND f.FamilyUserID=? AND f.VerificationStatus='VERIFIED')
                """, diary, family);
    }

    public Map<String, Object> familyDiaryFeedback(Connection connection, int diary, int family) throws SQLException {
        return one(connection, """
                SELECT f.FeedbackText AS feedback,f.SubmittedAt AS submittedAt,f.UpdatedAt AS updatedAt,
                       f.AcknowledgedAt AS acknowledgedAt
                FROM dbo.DailyResidentDiaries d
                """ + DAILY_DIARY_FEEDBACK_JSON + """
                WHERE d.DiaryID=? AND f.FamilyUserID=?
                """, diary, family);
    }

    public List<Map<String, Object>> familyDiaryFeedbacks(Connection connection, int diary) throws SQLException {
        return rows(connection, """
                SELECT f.FamilyUserID AS familyId,f.FeedbackText AS feedback,f.SubmittedAt AS submittedAt,f.UpdatedAt AS updatedAt,
                       f.AcknowledgedAt AS acknowledgedAt,
                       u.FullName AS familyName
                FROM dbo.DailyResidentDiaries d
                """ + DAILY_DIARY_FEEDBACK_JSON + """
                JOIN dbo.Users u ON u.UserID=f.FamilyUserID
                WHERE d.DiaryID=? ORDER BY COALESCE(f.UpdatedAt,f.SubmittedAt) DESC,f.FamilyUserID DESC
                """, diary);
    }

    public int saveFamilyDiaryFeedback(Connection connection, int diary, int family, String feedback)
            throws SQLException {
        var result = one(connection, """
                SET NOCOUNT ON;
                DECLARE @Feedback TABLE (
                    FamilyUserID INT NOT NULL PRIMARY KEY,
                    FeedbackText NVARCHAR(4000) NOT NULL,
                    SubmittedAt DATETIME2 NOT NULL,
                    UpdatedAt DATETIME2 NULL,
                    AcknowledgedAt DATETIME2 NULL
                );
                INSERT INTO @Feedback (FamilyUserID,FeedbackText,SubmittedAt,UpdatedAt,AcknowledgedAt)
                SELECT f.FamilyUserID,f.FeedbackText,f.SubmittedAt,f.UpdatedAt,f.AcknowledgedAt
                FROM dbo.DailyResidentDiaries d WITH (UPDLOCK,HOLDLOCK)
                CROSS APPLY OPENJSON(COALESCE(d.FamilyFeedbackJson,N'[]'))
                WITH (FamilyUserID INT '$.FamilyUserID',FeedbackText NVARCHAR(4000) '$.FeedbackText',
                      SubmittedAt DATETIME2 '$.SubmittedAt',UpdatedAt DATETIME2 '$.UpdatedAt',
                      AcknowledgedAt DATETIME2 '$.AcknowledgedAt') f
                WHERE d.DiaryID=?;

                DECLARE @CanSave BIT=0;
                IF NOT EXISTS (SELECT 1 FROM @Feedback WHERE FamilyUserID=?)
                BEGIN
                    INSERT INTO @Feedback (FamilyUserID,FeedbackText,SubmittedAt,UpdatedAt)
                    VALUES (?,?,SYSDATETIME(),NULL);
                    SET @CanSave=1;
                END
                ELSE IF EXISTS (SELECT 1 FROM @Feedback WHERE FamilyUserID=? AND AcknowledgedAt IS NOT NULL)
                BEGIN
                    UPDATE @Feedback
                    SET FeedbackText=CONCAT(FeedbackText,CHAR(13),CHAR(10),CHAR(13),CHAR(10),N'Phản hồi bổ sung: ',?),
                        UpdatedAt=SYSDATETIME(),AcknowledgedAt=NULL
                    WHERE FamilyUserID=? AND AcknowledgedAt IS NOT NULL;
                    SET @CanSave=1;
                END

                DECLARE @Changed TABLE (DiaryID INT NOT NULL);
                UPDATE d
                SET FamilyFeedbackJson=COALESCE((
                    SELECT FamilyUserID,FeedbackText,SubmittedAt,UpdatedAt,AcknowledgedAt
                    FROM @Feedback ORDER BY FamilyUserID FOR JSON PATH
                ),N'[]')
                OUTPUT inserted.DiaryID INTO @Changed
                FROM dbo.DailyResidentDiaries d
                WHERE d.DiaryID=? AND d.Status='PUBLISHED' AND @CanSave=1;

                SELECT COUNT(*) AS affected FROM @Changed;
                """, diary, family, family, feedback, family, feedback, family, diary);
        return ((Number) result.get("affected")).intValue();
    }

    public int acknowledgeFamilyDiaryFeedback(Connection connection, int diary, int family) throws SQLException {
        var result = one(connection, """
                SET NOCOUNT ON;
                DECLARE @Feedback TABLE (
                    FamilyUserID INT NOT NULL PRIMARY KEY,
                    FeedbackText NVARCHAR(4000) NOT NULL,
                    SubmittedAt DATETIME2 NOT NULL,
                    UpdatedAt DATETIME2 NULL,
                    AcknowledgedAt DATETIME2 NULL
                );
                INSERT INTO @Feedback (FamilyUserID,FeedbackText,SubmittedAt,UpdatedAt,AcknowledgedAt)
                SELECT f.FamilyUserID,f.FeedbackText,f.SubmittedAt,f.UpdatedAt,f.AcknowledgedAt
                FROM dbo.DailyResidentDiaries d WITH (UPDLOCK,HOLDLOCK)
                CROSS APPLY OPENJSON(COALESCE(d.FamilyFeedbackJson,N'[]'))
                WITH (FamilyUserID INT '$.FamilyUserID',FeedbackText NVARCHAR(4000) '$.FeedbackText',
                      SubmittedAt DATETIME2 '$.SubmittedAt',UpdatedAt DATETIME2 '$.UpdatedAt',
                      AcknowledgedAt DATETIME2 '$.AcknowledgedAt') f
                WHERE d.DiaryID=? AND d.Status='PUBLISHED';

                DECLARE @Acknowledged TABLE (FamilyUserID INT NOT NULL PRIMARY KEY);
                UPDATE @Feedback SET AcknowledgedAt=SYSDATETIME()
                OUTPUT inserted.FamilyUserID INTO @Acknowledged
                WHERE FamilyUserID=? AND AcknowledgedAt IS NULL;

                DECLARE @Changed TABLE (DiaryID INT NOT NULL);
                UPDATE d
                SET FamilyFeedbackJson=COALESCE((
                    SELECT FamilyUserID,FeedbackText,SubmittedAt,UpdatedAt,AcknowledgedAt
                    FROM @Feedback ORDER BY FamilyUserID FOR JSON PATH
                ),N'[]')
                OUTPUT inserted.DiaryID INTO @Changed
                FROM dbo.DailyResidentDiaries d
                WHERE d.DiaryID=? AND d.Status='PUBLISHED'
                  AND EXISTS (SELECT 1 FROM @Acknowledged a WHERE a.FamilyUserID=?);

                SELECT COUNT(*) AS affected FROM @Changed;
                """, diary, family, diary, family, family);
        return ((Number) result.get("affected")).intValue();
    }

    /** Residents can see only their own published daily diaries. */
    public List<Map<String, Object>> residentDailyDiaries(Connection connection, int residentUser) throws SQLException {
        return rows(connection, DAILY_DIARY + " WHERE d.Status='PUBLISHED' AND e.UserID=? ORDER BY d.DiaryDate DESC",
                residentUser);
    }

    public Map<String, Object> dailyDiary(Connection connection, int id) throws SQLException {
        return one(connection, DAILY_DIARY + " WHERE d.DiaryID=?", id);
    }

    /** Task outcomes that will be carried into this resident's diary for the scheduled day. */
    public List<Map<String, Object>> diaryTasks(Connection connection, int diary) throws SQLException {
        return rows(connection, """
                SELECT t.TaskID AS id,p.PlanName AS planName,t.TaskName AS title,t.Description AS description,
                       t.CareCategory AS category,t.Status AS status,
                       t.ScheduledTime AS scheduled,t.PerformedAt AS performedAt,t.ReportedAt AS reportedAt,
                       t.Result AS result,t.Notes AS notes,t.IncidentOccurred AS incident,
                       t.AssignedEmployeeID AS employeeId,u.FullName AS staff
                FROM dbo.DailyResidentDiaries d JOIN dbo.CarePlans p ON p.ElderlyID=d.ElderlyID
                JOIN dbo.CareTasks t ON t.CarePlanID=p.CarePlanID AND CAST(t.ScheduledTime AS date)=d.DiaryDate
                LEFT JOIN dbo.Users u ON u.UserID=t.AssignedEmployeeID
                WHERE d.DiaryID=? AND (d.Status<>'DRAFT' OR p.Status='ACTIVE')
                  AND (t.Status<>'CANCELLED' OR t.ReportedAt IS NOT NULL)
                ORDER BY CASE WHEN t.CareCategory='MEDICATION' THEN 0 ELSE 1 END,t.ScheduledTime,t.TaskID
                """, diary);
    }

    /** Pending and completed examinations assigned to this doctor, with the resident's room. Pending first, by time. */
    public List<Map<String, Object>> doctorExams(Connection connection, int doctor) throws SQLException {
        return rows(connection, """
                SELECT m.MedicalRecordID AS id, m.ScheduledAt AS scheduled, m.Status AS status, m.ExaminationType AS type,
                       m.ExaminationDate AS examined, m.Diagnosis AS findings, e.ElderlyID AS resident, e.FullName AS elderly,
                       room.name AS room, m.Symptoms AS reason, m.StartedAt AS started
                FROM dbo.MedicalRecords m JOIN dbo.ElderlyProfiles e ON e.ElderlyID = m.ElderlyID
                OUTER APPLY (SELECT TOP (1) CONCAT(l.BuildingName, N' · ', rm.RoomNumber) AS name
                             FROM dbo.ResidencyRecords r JOIN dbo.Beds b ON b.BedID = r.BedID
                             JOIN dbo.Rooms rm ON rm.RoomID = b.RoomID JOIN dbo.FacilityLocations l ON l.FloorID = rm.FloorID
                             WHERE r.ElderlyID = e.ElderlyID AND r.Status = 'ACTIVE') room
                WHERE e.Status = 'ACTIVE' AND m.DoctorID = ?
                AND m.Status IN ('SCHEDULED','COMPLETED')
                ORDER BY CASE m.Status WHEN 'SCHEDULED' THEN 0 ELSE 1 END,
                         CASE WHEN m.Status = 'SCHEDULED' AND m.ExaminationType = 'ADDITIONAL' THEN 0 ELSE 1 END,
                         CASE m.Status WHEN 'SCHEDULED' THEN m.ScheduledAt END,
                         COALESCE(m.ExaminationDate, m.ScheduledAt) DESC
                """, doctor);
    }

    public List<Map<String, Object>> staffTasks(Connection connection, int staff) throws SQLException {
        return rows(connection, TASKS + """
                WHERE t.AssignedEmployeeID = ? AND s.EmployeeID = ? AND s.Status <> 'CANCELLED'
                AND (t.Status <> 'CANCELLED' OR t.ReportedAt IS NOT NULL) AND p.Status = 'ACTIVE'
                ORDER BY t.ScheduledTime, CASE WHEN t.CareCategory='MEDICATION' THEN 0 ELSE 1 END, t.TaskID
                """, staff, staff);
    }

    /** One active assigned task, visible only to the Staff member responsible for it. */
    public Map<String, Object> staffTask(Connection connection, int task, int staff) throws SQLException {
        return one(connection, TASKS + """
                WHERE t.TaskID = ? AND t.AssignedEmployeeID = ? AND s.EmployeeID = ?
                AND s.Status <> 'CANCELLED' AND (t.Status <> 'CANCELLED' OR t.ReportedAt IS NOT NULL)
                AND p.Status = 'ACTIVE'
                """, task, staff, staff);
    }

    // ---- One plan ----

    public Map<String, Object> findPlan(Connection connection, int id) throws SQLException {
        return one(connection, PLAN + " WHERE p.CarePlanID = ?", id);
    }

    /** The plan if it was sent to this verified family member, or an empty map. */
    public Map<String, Object> findFamilyPlan(Connection connection, int id, int family) throws SQLException {
        return one(connection, PLAN + " WHERE p.CarePlanID = ? AND p.Status <> 'DRAFT' AND " + VERIFIED_FAMILY, id, family);
    }

    public List<Map<String, Object>> planTasks(Connection connection, int id) throws SQLException {
        return rows(connection, TASKS + " WHERE t.CarePlanID = ? ORDER BY t.ScheduledTime", id);
    }

    public List<Map<String, Object>> shiftBoard(Connection connection, LocalDate day) throws SQLException {
        return rows(connection, TASKS + """
                WHERE s.WorkDate=? ORDER BY t.ScheduledTime,t.TaskID
                """, day);
    }

    public List<Map<String, Object>> planHistory(Connection connection, int id, int resident, boolean family)
            throws SQLException {
        return rows(connection, """
                WITH Ancestors AS (
                    SELECT CarePlanID, PreviousPlanID FROM dbo.CarePlans WHERE CarePlanID=? AND ElderlyID=?
                    UNION ALL
                    SELECT p.CarePlanID,p.PreviousPlanID FROM dbo.CarePlans p
                    JOIN Ancestors a ON a.PreviousPlanID=p.CarePlanID WHERE p.ElderlyID=?
                ), Versions AS (
                    SELECT CarePlanID FROM Ancestors WHERE PreviousPlanID IS NULL
                    UNION ALL
                    SELECT p.CarePlanID FROM dbo.CarePlans p
                    JOIN Versions v ON p.PreviousPlanID=v.CarePlanID WHERE p.ElderlyID=?
                )
                """ + PLAN + """
                JOIN Versions v ON v.CarePlanID=p.CarePlanID
                WHERE (?=0 OR p.Status<>'DRAFT')
                ORDER BY p.CarePlanID OPTION (MAXRECURSION 0)
                """, id, resident, resident, resident, family ? 1 : 0);
    }

    /** Active caregivers and nurses. */
    public List<Map<String, Object>> careEmployees(Connection connection) throws SQLException {
        return rows(connection, """
                SELECT u.UserID AS id, u.FullName AS name, u.Position AS position FROM dbo.Users u
                JOIN dbo.Roles r ON r.RoleID=u.RoleID WHERE r.RoleName='Staff'
                AND u.Status='ACTIVE' AND u.Position IN ('Caregiver','Nurse') ORDER BY u.FullName
                """);
    }

    /** Locks the plan and returns resident, status and dates, or an empty map. */
    public Map<String, Object> lockPlan(Connection connection, int id) throws SQLException {
        return one(connection, """
                SELECT ElderlyID AS resident,Status AS status,StartDate AS starts,EndDate AS ends
                FROM dbo.CarePlans WITH (UPDLOCK,HOLDLOCK) WHERE CarePlanID=?
                """, id);
    }

    public boolean isActiveResident(Connection connection, int resident) throws SQLException {
        return !one(connection, "SELECT ElderlyID FROM dbo.ElderlyProfiles WHERE ElderlyID=? AND Status='ACTIVE'",
                resident).isEmpty();
    }

    public int insertPlan(Connection connection, int manager, int resident, Integer previous, CarePlanDraft draft,
                          String status) throws SQLException {
        return insert(connection, """
                INSERT INTO dbo.CarePlans (ElderlyID, CreatedBy, PlanName, Description, StartDate, EndDate, PreviousPlanID, Status)
                OUTPUT inserted.CarePlanID VALUES (?,?,?,?,?,?,?,?)
                """, resident, manager, draft.title(), draft.description(), draft.starts(), draft.ends(), previous, status);
    }

    public void setPlanStatus(Connection connection, int id, String status) throws SQLException {
        update(connection, "UPDATE dbo.CarePlans SET Status=? WHERE CarePlanID=?", status, id);
    }

    public void updateDraft(Connection connection, int id, CarePlanDraft draft) throws SQLException {
        update(connection, """
                UPDATE dbo.CarePlans SET PlanName=?, Description=?, StartDate=?, EndDate=?
                WHERE CarePlanID=? AND Status='DRAFT'
                """, draft.title(), draft.description(), draft.starts(), draft.ends(), id);
    }

    public void deleteDraft(Connection connection, int id) throws SQLException {
        update(connection, "DELETE FROM dbo.CarePlans WHERE CarePlanID=? AND Status='DRAFT'", id);
    }

    public Map<String, Object> lockPendingTask(Connection connection, int plan, int task) throws SQLException {
        return one(connection, """
                SELECT AssignedEmployeeID AS employee, TaskName AS title, TaskType AS type, CareCategory AS category,
                       Description AS description, ScheduledTime AS scheduled
                FROM dbo.CareTasks WITH (UPDLOCK,HOLDLOCK)
                WHERE CarePlanID=? AND TaskID=? AND Status='PENDING'
                """, plan, task);
    }

    public void updateTask(Connection connection, int plan, int task, String title, String description) throws SQLException {
        update(connection, """
                UPDATE dbo.CareTasks SET TaskName=?, Description=?
                WHERE CarePlanID=? AND TaskID=? AND Status='PENDING'
                """, title, description, plan, task);
    }

    public void cancelTask(Connection connection, int plan, int task) throws SQLException {
        update(connection, "UPDATE dbo.CareTasks SET Status='CANCELLED' WHERE CarePlanID=? AND TaskID=? AND Status='PENDING'",
                plan, task);
    }

    public void recordFamilyResponse(Connection connection, int id, String status, boolean additional, String feedback,
                                     int family) throws SQLException {
        update(connection, """
                UPDATE dbo.CarePlans SET Status=?, HasAdditionalFeedback=?, FamilyFeedback=?, FeedbackBy=?,
                       FeedbackAt=SYSDATETIME() WHERE CarePlanID=?
                """, status, additional, feedback, family, id);
    }

    public void confirmPlan(Connection connection, int id, int manager) throws SQLException {
        update(connection, """
                UPDATE dbo.CarePlans SET Status='CONFIRMED', ConfirmedBy=?, ConfirmedAt=SYSDATETIME()
                WHERE CarePlanID=?
                """, manager, id);
    }

    // ---- Resident and health ----

    /** Resident, needs and location, preferring the active stay. Empty map when there is no stay. */
    public Map<String, Object> residentSummary(Connection connection, int id) throws SQLException {
        return one(connection, """
                SELECT TOP (1) e.ElderlyID AS id,e.FullName AS name,e.DateOfBirth AS birth,e.Gender AS gender,
                       e.MedicalHistory AS history,e.Allergies AS allergies,rm.RoomNumber AS room,b.BedNumber AS bed,
                       a.CareRequirements AS needs, r.RequestID AS admission, a.MedicalDocumentPath AS medicalDoc,
                       r.StartDate AS residentSince, r.PlannedEndDate AS stayEnds, l.BuildingName AS building,l.FloorNumber AS floor
                FROM dbo.ElderlyProfiles e JOIN dbo.ResidencyRecords r ON r.ElderlyID=e.ElderlyID
                JOIN dbo.AdmissionRequests a ON a.RequestID=r.RequestID JOIN dbo.Beds b ON b.BedID=r.BedID
                JOIN dbo.Rooms rm ON rm.RoomID=b.RoomID JOIN dbo.FacilityLocations l ON l.FloorID=rm.FloorID
                WHERE e.ElderlyID=? ORDER BY CASE WHEN r.Status='ACTIVE' THEN 0 ELSE 1 END, r.ResidencyID DESC
                """, id);
    }

    /** Last 10 health measurements. */
    public List<Map<String, Object>> health(Connection connection, int resident) throws SQLException {
        return rows(connection, """
                SELECT TOP (10) MeasuredAt AS measured, HeartRate AS heart, SystolicBP AS systolic,
                       DiastolicBP AS diastolic, SpO2 AS spo, Temperature AS temperature, BloodGlucose AS glucose
                FROM dbo.HealthRecords WHERE ElderlyID=? ORDER BY MeasuredAt DESC
                """, resident);
    }

    public Map<String, Object> latestRecommendation(Connection connection, int resident) throws SQLException {
        return one(connection, """
                SELECT TOP (1) m.CareRecommendation AS recommendation, m.ExaminationDate AS examined,
                       m.Diagnosis AS findings,m.Symptoms AS symptoms,m.TreatmentPlan AS treatment,
                       u.FullName AS doctor FROM dbo.MedicalRecords m
                LEFT JOIN dbo.Users u ON u.UserID=m.DoctorID
                WHERE m.ElderlyID=? AND m.Status='COMPLETED' AND m.CareRecommendation IS NOT NULL
                ORDER BY m.ExaminationDate DESC,m.MedicalRecordID DESC
                """, resident);
    }

    public List<Map<String, Object>> admissionServices(Connection connection, Object admission) throws SQLException {
        return rows(connection, """
                SELECT s.ServiceName AS label FROM dbo.RequestServices rs
                JOIN dbo.Services s ON s.ServiceID=rs.ServiceID WHERE rs.RequestID=? ORDER BY s.ServiceName
                """, admission);
    }

    /** Locks an active resident. Returns an empty map when there is none. */
    public Map<String, Object> lockActiveResident(Connection connection, int resident) throws SQLException {
        return one(connection, """
                SELECT ElderlyID FROM dbo.ElderlyProfiles WITH (UPDLOCK,HOLDLOCK) WHERE ElderlyID=? AND Status='ACTIVE'
                """, resident);
    }

    /** True when an active stay covers the whole period. */
    public boolean stayCovers(Connection connection, int resident, LocalDate starts, LocalDate ends) throws SQLException {
        return !one(connection, """
                SELECT TOP (1) ResidencyID FROM dbo.ResidencyRecords
                WHERE ElderlyID=? AND Status='ACTIVE' AND CONVERT(date,StartDate)<=? AND PlannedEndDate>=?
                """, resident, starts, ends).isEmpty();
    }

    public boolean hasRecommendation(Connection connection, int resident) throws SQLException {
        return !one(connection, """
                SELECT TOP (1) MedicalRecordID FROM dbo.MedicalRecords
                WHERE ElderlyID=? AND Status='COMPLETED' AND CareRecommendation IS NOT NULL
                """, resident).isEmpty();
    }

    /** True when another plan that is still in use overlaps the period. */
    public boolean hasOverlappingPlan(Connection connection, int resident, int excludedPlan, LocalDate starts, LocalDate ends)
            throws SQLException {
        return !one(connection, """
                SELECT TOP (1) CarePlanID FROM dbo.CarePlans WHERE ElderlyID=? AND Status IN
                ('DRAFT','WAITING_FEEDBACK','REVISION_REQUIRED','FAMILY_ACCEPTED','CONFIRMED','ACTIVE')
                AND CarePlanID<>? AND StartDate<=? AND (EndDate IS NULL OR EndDate>=?)
                """, resident, excludedPlan, ends, starts).isEmpty();
    }

    // ---- Examinations ----

    /** The examination if it is assigned to this doctor, or an empty map. */
    public Map<String, Object> findExam(Connection connection, int id, int doctor) throws SQLException {
        return one(connection, """
                SELECT m.MedicalRecordID AS id,m.ElderlyID AS resident,m.ScheduledAt AS scheduled,m.Status AS status,
                       m.ExaminationType AS type,m.Symptoms AS symptoms,m.Diagnosis AS findings,
                       m.TreatmentPlan AS treatment,m.CareRecommendation AS recommendation,m.ExaminationDate AS examined,
                       m.StartedAt AS started,
                       src.MedicalRecordID AS sourceId,src.ExaminationDate AS sourceExamined,src.Diagnosis AS sourceFindings,
                       e.FullName AS elderly,e.DateOfBirth AS birth,e.Gender AS gender,
                       e.MedicalHistory AS history,e.Allergies AS allergies,
                       adm.RequestID AS admissionId, adm.MedicalDocumentPath AS medicalDoc, adm.CareRequirements AS needs,
                       (SELECT TOP (1) r.PlannedEndDate FROM dbo.ResidencyRecords r
                        WHERE r.ElderlyID=e.ElderlyID AND r.Status='ACTIVE') AS stayEnds
                FROM dbo.MedicalRecords m JOIN dbo.ElderlyProfiles e ON e.ElderlyID=m.ElderlyID
                LEFT JOIN dbo.MedicalRecords src ON src.MedicalRecordID=m.FollowUpOfID
                OUTER APPLY (SELECT TOP (1) a.RequestID, a.MedicalDocumentPath, a.CareRequirements FROM dbo.AdmissionRequests a
                             WHERE a.ElderlyID=e.ElderlyID AND a.RequestType='ADMISSION'
                             ORDER BY CASE WHEN EXISTS (
                                 SELECT 1 FROM dbo.ResidencyRecords r
                                 WHERE r.RequestID=a.RequestID AND r.Status='ACTIVE'
                             ) THEN 0 ELSE 1 END, a.RequestID DESC) adm
                WHERE m.MedicalRecordID=? AND e.Status='ACTIVE' AND m.DoctorID=?
                """, id, doctor);
    }

    /** Measurements taken in the 24 hours before the exam time, newest first. */
    public List<Map<String, Object>> healthBetween(Connection connection, int resident, LocalDateTime from, LocalDateTime at)
            throws SQLException {
        return rows(connection, """
                SELECT MeasuredAt AS measured, HeartRate AS heart, SystolicBP AS systolic, DiastolicBP AS diastolic,
                       SpO2 AS spo, Temperature AS temperature, BloodGlucose AS glucose
                FROM dbo.HealthRecords WHERE ElderlyID=? AND MeasuredAt>? AND MeasuredAt<=?
                ORDER BY MeasuredAt DESC
                """, resident, from, at);
    }

    /** The last completed exam before this one, or an empty map. */
    public Map<String, Object> previousExam(Connection connection, int resident, int exam) throws SQLException {
        return one(connection, """
                SELECT TOP (1) m.ExaminationType AS type, m.ExaminationDate AS examined, m.Diagnosis AS findings,
                       m.CareRecommendation AS recommendation, u.FullName AS doctor
                FROM dbo.MedicalRecords m LEFT JOIN dbo.Users u ON u.UserID=m.DoctorID
                WHERE m.ElderlyID=? AND m.MedicalRecordID<>? AND m.Status='COMPLETED'
                ORDER BY m.ExaminationDate DESC, m.MedicalRecordID DESC
                """, resident, exam);
    }

    /** Completes a scheduled examination assigned to this doctor. Returns rows changed. */
    /** Records when the doctor starts a pending exam; does nothing when it was already started. */
    public int startExam(Connection connection, int exam, int doctor, LocalDateTime at) throws SQLException {
        return update(connection, """
                UPDATE dbo.MedicalRecords SET StartedAt = ?
                WHERE MedicalRecordID = ? AND DoctorID = ? AND Status = 'SCHEDULED' AND StartedAt IS NULL
                """, at, exam, doctor);
    }

    public int completeExam(Connection connection, int exam, int doctor, String symptoms, String findings,
                            String treatment, String recommendation) throws SQLException {
        return update(connection, """
                UPDATE m SET ExaminationDate=GETDATE(), Symptoms=?, Diagnosis=?, TreatmentPlan=?, CareRecommendation=?,
                       Status='COMPLETED'
                FROM dbo.MedicalRecords m JOIN dbo.ElderlyProfiles e ON e.ElderlyID=m.ElderlyID
                WHERE m.MedicalRecordID=? AND m.Status='SCHEDULED' AND e.Status='ACTIVE'
                  AND m.DoctorID=? AND m.StartedAt IS NOT NULL
                """, symptoms, findings, treatment, recommendation, exam, doctor);
    }

    // ---- Staff assignment ----

    /** Floor of the resident's active stay on this day, or an empty map. */
    public Map<String, Object> residentFloorOn(Connection connection, Object resident, LocalDate day) throws SQLException {
        return one(connection, """
                SELECT TOP (1) r.FloorID AS floor FROM dbo.ResidencyRecords rr
                JOIN dbo.Beds b ON b.BedID=rr.BedID JOIN dbo.Rooms r ON r.RoomID=b.RoomID
                WHERE rr.ElderlyID=? AND rr.Status='ACTIVE' AND CONVERT(date,rr.StartDate)<=? AND rr.PlannedEndDate>=?
                ORDER BY rr.ResidencyID DESC
                """, resident, day, day);
    }

    /** Locks an active Staff account with this position. Returns false when there is none. */
    public boolean lockStaffWithPosition(Connection connection, int employee, String position) throws SQLException {
        return !one(connection, """
                SELECT u.UserID FROM dbo.Users u WITH (UPDLOCK,HOLDLOCK) JOIN dbo.Roles r ON r.RoleID=u.RoleID
                WHERE u.UserID=? AND r.RoleName='Staff' AND u.Status='ACTIVE' AND u.Position=?
                """, employee, position).isEmpty();
    }

    public List<Map<String, Object>> shiftsBetween(Connection connection, int employee, LocalDate from, LocalDate to)
            throws SQLException {
        return rows(connection, """
                SELECT AssignmentID AS id, WorkDate AS day, StartTime AS starts, EndTime AS ends, FloorID AS floor,
                       ShiftName AS name, Status AS status FROM dbo.ShiftAssignments
                WHERE EmployeeID=? AND WorkDate BETWEEN ? AND ?
                """, employee, from, to);
    }

    public int insertShift(Connection connection, int employee, String shift, LocalTime starts, LocalTime ends,
                           int floor, int manager, LocalDate workDate) throws SQLException {
        return insert(connection, """
                INSERT INTO dbo.ShiftAssignments (EmployeeID,ShiftName,StartTime,EndTime,FloorID,AssignedBy,WorkDate)
                OUTPUT inserted.AssignmentID VALUES (?,?,?,?,?,?,?)
                """, employee, shift, starts, ends, floor, manager, workDate);
    }

    public boolean hasTaskAt(Connection connection, int employee, LocalDateTime at, int excludedTask) throws SQLException {
        return !one(connection, """
                SELECT TOP (1) TaskID FROM dbo.CareTasks
                WHERE AssignedEmployeeID=? AND ScheduledTime=? AND Status<>'CANCELLED' AND TaskID<>?
                """, employee, at, excludedTask).isEmpty();
    }

    public int moveTask(Connection connection, int plan, int task, CareTaskAssignment assignment, int shift)
            throws SQLException {
        return update(connection, """
                UPDATE dbo.CareTasks SET AssignedEmployeeID=?, ScheduledTime=?, AssignmentID=?
                WHERE CarePlanID=? AND TaskID=? AND Status='PENDING'
                """, assignment.employee(), assignment.at(), shift, plan, task);
    }

    public void insertTask(Connection connection, int plan, CareTaskAssignment task, int shift) throws SQLException {
        update(connection, """
                INSERT INTO dbo.CareTasks (CarePlanID,AssignedEmployeeID,TaskName,TaskType,CareCategory,Description,ScheduledTime,AssignmentID)
                VALUES (?,?,?,?,?,?,?,?)
                """, plan, task.employee(), task.title(), task.type(), task.category(), task.description(), task.at(), shift);
    }

    public Map<String, Object> lockTask(Connection connection, int task, int employee) throws SQLException {
        return one(connection, """
                SELECT t.Status AS status,t.CareCategory AS category,t.ScheduledTime AS scheduled,t.StartedAt AS startedAt,
                       p.ElderlyID AS resident,e.FullName AS elderly,t.TaskName AS title,t.ReportedAt AS reportedAt,
                       diary.Status AS diaryStatus,diary.ManagerReviewNotes AS diaryReviewNotes
                FROM dbo.CareTasks t WITH (UPDLOCK,HOLDLOCK)
                JOIN dbo.CarePlans p ON p.CarePlanID=t.CarePlanID
                JOIN dbo.ElderlyProfiles e ON e.ElderlyID=p.ElderlyID
                OUTER APPLY (
                    SELECT TOP (1) d.Status,d.ManagerReviewNotes
                    FROM dbo.DailyResidentDiaries d
                    WHERE d.ElderlyID=p.ElderlyID AND d.DiaryDate=CAST(t.ScheduledTime AS date)
                ) diary
                WHERE t.TaskID=? AND t.AssignedEmployeeID=? AND p.Status='ACTIVE'
                """, task, employee);
    }

    public int startTask(Connection connection, int task, int employee) throws SQLException {
        return update(connection, """
                UPDATE dbo.CareTasks SET Status='IN_PROGRESS',StartedAt=SYSDATETIME()
                WHERE TaskID=? AND AssignedEmployeeID=? AND Status='PENDING' AND ReportedAt IS NULL
                """, task, employee);
    }

    public int submitTaskReport(Connection connection, int task, int employee, String outcome,
                                LocalDateTime actualTime, String result, String notes, boolean incident) throws SQLException {
        return update(connection, """
                UPDATE dbo.CareTasks
                SET Status=?,PerformedAt=?,ReportedAt=SYSDATETIME(),Result=?,FailureReason=NULL,Notes=?,IncidentOccurred=?
                WHERE TaskID=? AND AssignedEmployeeID=? AND Status='IN_PROGRESS' AND ReportedAt IS NULL
                """, outcome, actualTime, result, notes, incident, task, employee);
    }

    public int reviseTaskReport(Connection connection, int task, int employee, int diary, String outcome,
                                LocalDateTime actualTime, String result, String notes, boolean incident)
            throws SQLException {
        return update(connection, """
                UPDATE t
                SET Status=?,PerformedAt=?,ReportedAt=SYSDATETIME(),Result=?,FailureReason=NULL,Notes=?,IncidentOccurred=?
                FROM dbo.CareTasks t JOIN dbo.CarePlans p ON p.CarePlanID=t.CarePlanID
                WHERE t.TaskID=? AND t.AssignedEmployeeID=? AND t.ReportedAt IS NOT NULL
                  AND EXISTS (SELECT 1 FROM dbo.DailyResidentDiaries d
                              WHERE d.DiaryID=? AND d.ElderlyID=p.ElderlyID
                                AND d.DiaryDate=CAST(t.ScheduledTime AS date) AND d.Status='REVISION_REQUIRED')
                """, outcome, actualTime, result, notes, incident, task, employee, diary);
    }

    public int ensureDiaryDraft(Connection connection, int resident, LocalDate day) throws SQLException {
        return update(connection, """
                IF NOT EXISTS (SELECT 1 FROM dbo.DailyResidentDiaries WITH (UPDLOCK,HOLDLOCK)
                               WHERE ElderlyID=? AND DiaryDate=?)
                    INSERT INTO dbo.DailyResidentDiaries (ElderlyID,DiaryDate,Status) VALUES (?,?,'DRAFT')
                """, resident, day, resident, day);
    }

    public int reopenPendingDiary(Connection connection, int diary) throws SQLException {
        return update(connection, """
                UPDATE dbo.DailyResidentDiaries SET Status='DRAFT',SubmittedAt=NULL
                WHERE DiaryID=? AND Status='PENDING_REVIEW'
                """, diary);
    }

    public Map<String, Object> lockDiaryForDate(Connection connection, int resident, LocalDate day) throws SQLException {
        return one(connection, """
                SELECT DiaryID AS id,Status AS status,RevisionRequestedAt AS revisionRequestedAt
                FROM dbo.DailyResidentDiaries WITH (UPDLOCK,HOLDLOCK) WHERE ElderlyID=? AND DiaryDate=?
                """, resident, day);
    }

    public Map<String, Object> lockDailyDiary(Connection connection, int diary) throws SQLException {
        return one(connection, """
                SELECT d.DiaryID AS id,d.ElderlyID AS resident,d.DiaryDate AS diaryDate,d.Status AS status,
                       d.ManagerReviewNotes AS reviewNotes,d.RevisionRequestedAt AS revisionRequestedAt,
                       e.FullName AS elderly
                FROM dbo.DailyResidentDiaries d WITH (UPDLOCK,HOLDLOCK)
                JOIN dbo.ElderlyProfiles e ON e.ElderlyID=d.ElderlyID WHERE d.DiaryID=?
                """, diary);
    }

    public int submitGeneratedDailyDiary(Connection connection, int diary, String expectedStatus,
                                         Map<String, String> summary, String taskSummary)
            throws SQLException {
        return update(connection, """
                UPDATE dbo.DailyResidentDiaries
                SET MealsSummary=?,PersonalCareSummary=?,MobilitySummary=?,ExerciseSummary=?,RecreationSummary=?,
                    RestSummary=?,MedicationSummary=?,HealthSummary=?,MentalSummary=?,OtherSummary=?,
                    IncompleteTasksSummary=?,IncidentsSummary=?,StaffNotesSummary=?,Status='PENDING_REVIEW',
                    SubmittedAt=SYSDATETIME(),StaffEditedAt=NULL,ManagerReviewNotes=NULL
                WHERE DiaryID=? AND Status=?
                """, summary.get("MEAL"), summary.get("PERSONAL_CARE"), summary.get("MOBILITY"),
                summary.get("EXERCISE"), summary.get("RECREATION"), summary.get("REST"),
                summary.get("MEDICATION"), summary.get("HEALTH"), summary.get("MENTAL"), summary.get("OTHER"), taskSummary,
                summary.get("INCIDENTS"), summary.get("NOTES"), diary, expectedStatus);
    }

    public boolean diaryTasksReported(Connection connection, int diary) throws SQLException {
        return one(connection, """
                SELECT TOP (1) t.TaskID AS id
                FROM dbo.DailyResidentDiaries d JOIN dbo.CarePlans p ON p.ElderlyID=d.ElderlyID
                JOIN dbo.CareTasks t ON t.CarePlanID=p.CarePlanID AND CAST(t.ScheduledTime AS date)=d.DiaryDate
                WHERE d.DiaryID=? AND (t.Status<>'CANCELLED' OR t.ReportedAt IS NOT NULL) AND t.ReportedAt IS NULL
                  AND (d.Status<>'DRAFT' OR p.Status='ACTIVE')
                """, diary).isEmpty();
    }

    public boolean diaryTaskReportUpdatedSinceRevision(Connection connection, int diary) throws SQLException {
        return !one(connection, """
                SELECT TOP (1) t.TaskID AS id
                FROM dbo.DailyResidentDiaries d JOIN dbo.CarePlans p ON p.ElderlyID=d.ElderlyID
                JOIN dbo.CareTasks t ON t.CarePlanID=p.CarePlanID
                  AND CAST(t.ScheduledTime AS date)=d.DiaryDate
                WHERE d.DiaryID=? AND d.Status='REVISION_REQUIRED'
                  AND t.ReportedAt>d.RevisionRequestedAt
                """, diary).isEmpty();
    }

    public boolean staffHasTaskForDiary(Connection connection, int diary, int staff) throws SQLException {
        return !one(connection, """
                SELECT TOP (1) t.TaskID FROM dbo.DailyResidentDiaries d
                JOIN dbo.CarePlans p ON p.ElderlyID=d.ElderlyID
                JOIN dbo.CareTasks t ON t.CarePlanID=p.CarePlanID
                  AND CAST(t.ScheduledTime AS date)=d.DiaryDate AND t.AssignedEmployeeID=?
                  AND (d.Status<>'DRAFT' OR p.Status='ACTIVE')
                  AND (t.Status<>'CANCELLED' OR t.ReportedAt IS NOT NULL)
                WHERE d.DiaryID=?
                """, staff, diary).isEmpty();
    }

    public int returnDailyDiary(Connection connection, int diary, int manager, String notes) throws SQLException {
        return update(connection, """
                UPDATE dbo.DailyResidentDiaries
                SET Status='REVISION_REQUIRED',ManagerReviewNotes=?,RevisionRequestedAt=SYSDATETIME(),
                    ApprovedBy=NULL,ApprovedAt=NULL
                WHERE DiaryID=? AND Status='PENDING_REVIEW'
                """, notes, diary);
    }

    public int approveDailyDiary(Connection connection, int diary, int manager) throws SQLException {
        return update(connection, """
                UPDATE dbo.DailyResidentDiaries SET Status='APPROVED',ApprovedBy=?,ApprovedAt=SYSDATETIME()
                WHERE DiaryID=? AND Status='PENDING_REVIEW'
                """, manager, diary);
    }

    public int publishDailyDiary(Connection connection, int diary) throws SQLException {
        return update(connection, """
                UPDATE dbo.DailyResidentDiaries SET Status='PUBLISHED',PublishedAt=SYSDATETIME()
                WHERE DiaryID=? AND Status='APPROVED'
                """, diary);
    }

    public List<Map<String, Object>> dueTasksForReminder(Connection connection) throws SQLException {
        return rows(connection, """
                SELECT t.TaskID AS id,t.AssignedEmployeeID AS employee,t.TaskName AS title,e.FullName AS elderly
                FROM dbo.CareTasks t WITH (UPDLOCK,READPAST,ROWLOCK)
                JOIN dbo.CarePlans p ON p.CarePlanID=t.CarePlanID AND p.Status='ACTIVE'
                JOIN dbo.ElderlyProfiles e ON e.ElderlyID=p.ElderlyID
                WHERE t.Status IN ('PENDING','IN_PROGRESS') AND t.ReportedAt IS NULL
                  AND t.ReminderSentAt IS NULL AND t.AssignedEmployeeID IS NOT NULL
                  AND t.ScheduledTime<=GETDATE()
                """);
    }

    public int markReminderSent(Connection connection, int task) throws SQLException {
        return update(connection, """
                UPDATE dbo.CareTasks SET ReminderSentAt=SYSDATETIME()
                WHERE TaskID=? AND ReminderSentAt IS NULL AND ReportedAt IS NULL
                """, task);
    }

    // ---- Notifications ----

    /** Notifies every active, verified family member of the resident. Returns how many were notified. */
    public int notifyVerifiedFamily(Connection connection, int resident, String title, String content) throws SQLException {
        return notifyVerifiedFamily(connection, resident, title, content, "CARE_PLAN");
    }

    /** Notifies every active, verified family member of the resident. Returns how many were notified. */
    public int notifyVerifiedFamily(Connection connection, int resident, String title, String content, String type)
            throws SQLException {
        return update(connection, """
                INSERT INTO dbo.Notifications (UserID,Title,Content,NotificationType)
                SELECT u.UserID, ?, ?, ?
                FROM dbo.FamilyRelationships f JOIN dbo.Users u ON u.UserID=f.FamilyUserID
                WHERE f.ElderlyID=? AND f.VerificationStatus='VERIFIED' AND u.Status='ACTIVE'
                """, title, content, type, resident);
    }

    /** Notifies every active manager. */
    public void notifyManagers(Connection connection, String title, String content) throws SQLException {
        update(connection, """
                INSERT INTO dbo.Notifications (UserID,Title,Content,NotificationType)
                SELECT u.UserID, ?, ?, 'EXAMINATION' FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID=u.RoleID
                WHERE r.RoleName='Manager' AND u.Status='ACTIVE'
                """, title, content);
    }

    public void notifyCareManagers(Connection connection, String title, String content) throws SQLException {
        update(connection, """
                INSERT INTO dbo.Notifications (UserID,Title,Content,NotificationType)
                SELECT u.UserID, ?, ?, 'CARE_TASK' FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID=u.RoleID
                WHERE r.RoleName='Manager' AND u.Status='ACTIVE'
                """, title, content);
    }

    public void notifyEmployee(Connection connection, int employee, String title, String content) throws SQLException {
        update(connection, """
                INSERT INTO dbo.Notifications (UserID,Title,Content,NotificationType) VALUES (?,?,?,'CARE_TASK')
                """, employee, title, content);
    }

    public int notifyDiaryRecipients(Connection connection, int resident, String title, String content)
            throws SQLException {
        return update(connection, """
                INSERT INTO dbo.Notifications (UserID,Title,Content,NotificationType)
                SELECT recipients.UserID, ?, ?, 'CARE_DIARY' FROM (
                    SELECT f.FamilyUserID AS UserID FROM dbo.FamilyRelationships f
                    JOIN dbo.Users u ON u.UserID=f.FamilyUserID AND u.Status='ACTIVE'
                    WHERE f.ElderlyID=? AND f.VerificationStatus='VERIFIED'
                    UNION
                    SELECT e.UserID FROM dbo.ElderlyProfiles e JOIN dbo.Users u ON u.UserID=e.UserID AND u.Status='ACTIVE'
                    WHERE e.ElderlyID=? AND e.UserID IS NOT NULL
                ) recipients
                """, title, content, resident, resident);
    }

    public int notifyDiaryManagers(Connection connection, String title, String content) throws SQLException {
        return update(connection, """
                INSERT INTO dbo.Notifications (UserID,Title,Content,NotificationType)
                SELECT u.UserID, ?, ?, 'CARE_DIARY' FROM dbo.Users u
                JOIN dbo.Roles r ON r.RoleID=u.RoleID
                WHERE r.RoleName='Manager' AND u.Status='ACTIVE'
                """, title, content);
    }

    public void notifyDiaryUser(Connection connection, int user, String title, String content) throws SQLException {
        update(connection, """
                INSERT INTO dbo.Notifications (UserID,Title,Content,NotificationType)
                SELECT UserID,?,?, 'CARE_DIARY' FROM dbo.Users WHERE UserID=? AND Status='ACTIVE'
                """, title, content, user);
    }

    public int notifyDailyDiaryStaff(Connection connection, int diary, String title, String content)
            throws SQLException {
        return update(connection, """
                INSERT INTO dbo.Notifications (UserID,Title,Content,NotificationType)
                SELECT DISTINCT t.AssignedEmployeeID, ?, ?, 'CARE_DIARY'
                FROM dbo.DailyResidentDiaries d JOIN dbo.CarePlans p ON p.ElderlyID=d.ElderlyID
                JOIN dbo.CareTasks t ON t.CarePlanID=p.CarePlanID
                  AND CAST(t.ScheduledTime AS date)=d.DiaryDate
                  AND (t.Status<>'CANCELLED' OR t.ReportedAt IS NOT NULL)
                JOIN dbo.Users u ON u.UserID=t.AssignedEmployeeID AND u.Status='ACTIVE'
                WHERE d.DiaryID=? AND t.AssignedEmployeeID IS NOT NULL
                """, title, content, diary);
    }
}

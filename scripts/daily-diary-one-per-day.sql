/* Consolidate older per-shift diary rows into one diary per resident and date, then remove the diary shift column. */
SET NOCOUNT ON;
SET XACT_ABORT ON;

BEGIN TRY
    BEGIN TRANSACTION;

    IF OBJECT_ID(N'dbo.DailyResidentDiaries', N'U') IS NULL
        THROW 51100, 'dbo.DailyResidentDiaries was not found. Run daily-care-diary.sql first.', 1;

    IF EXISTS (
        SELECT 1 FROM sys.key_constraints
        WHERE parent_object_id=OBJECT_ID(N'dbo.DailyResidentDiaries')
          AND name=N'UQ_DailyResidentDiaries_ResidentDateShift'
    )
        ALTER TABLE dbo.DailyResidentDiaries DROP CONSTRAINT UQ_DailyResidentDiaries_ResidentDateShift;

    /* Do not delete diary IDs while another table still references them. Run the feedback migration first. */
    IF EXISTS (
        SELECT 1
        FROM sys.foreign_keys
        WHERE referenced_object_id=OBJECT_ID(N'dbo.DailyResidentDiaries')
    ) AND EXISTS (
        SELECT 1 FROM dbo.DailyResidentDiaries
        GROUP BY ElderlyID,DiaryDate
        HAVING COUNT(*)>1
    )
        THROW 51101, 'A table still references DailyResidentDiaries. Migrate/remove that dependency before merging duplicate diary rows.', 1;

    /* Keep the earliest row ID, but choose the least-advanced state so a partial day is never prematurely published. */
    SELECT d.ElderlyID,d.DiaryDate,MIN(d.DiaryID) AS KeepDiaryID,
           MIN(CASE d.Status WHEN 'DRAFT' THEN 1 WHEN 'REVISION_REQUIRED' THEN 2
                             WHEN 'PENDING_REVIEW' THEN 3 WHEN 'APPROVED' THEN 4 ELSE 5 END) AS StateRank,
           MIN(d.CreatedAt) AS CreatedAt,MAX(d.StaffEditedAt) AS StaffEditedAt,
           MAX(d.SubmittedAt) AS SubmittedAt,MAX(d.RevisionRequestedAt) AS RevisionRequestedAt,
           MAX(d.ApprovedAt) AS ApprovedAt,MAX(d.PublishedAt) AS PublishedAt
    INTO #DiaryGroups
    FROM dbo.DailyResidentDiaries d
    GROUP BY d.ElderlyID,d.DiaryDate;

    SELECT g.ElderlyID,g.DiaryDate,
           CASE g.StateRank WHEN 1 THEN 'DRAFT' WHEN 2 THEN 'REVISION_REQUIRED'
                            WHEN 3 THEN 'PENDING_REVIEW' WHEN 4 THEN 'APPROVED' ELSE 'PUBLISHED' END AS Status,
           g.CreatedAt,g.StaffEditedAt,
           CASE WHEN g.StateRank>=2 THEN g.SubmittedAt END AS SubmittedAt,
           CASE WHEN g.StateRank=2 THEN g.RevisionRequestedAt END AS RevisionRequestedAt,
           CASE WHEN g.StateRank>=4 THEN approval.ApprovedBy END AS ApprovedBy,
           CASE WHEN g.StateRank>=4 THEN g.ApprovedAt END AS ApprovedAt,
           CASE WHEN g.StateRank=5 THEN g.PublishedAt END AS PublishedAt,
           summaries.MealsSummary,summaries.PersonalCareSummary,summaries.MobilitySummary,
           summaries.ExerciseSummary,summaries.RecreationSummary,summaries.RestSummary,
           summaries.MedicationSummary,summaries.HealthSummary,summaries.MentalSummary,
           summaries.OtherSummary,summaries.IncompleteTasksSummary,summaries.IncidentsSummary,
           summaries.StaffNotesSummary,summaries.ManagerReviewNotes
    INTO #MergedDiaries
    FROM #DiaryGroups g
    OUTER APPLY (
        SELECT STRING_AGG(CONVERT(NVARCHAR(MAX),NULLIF(d.MealsSummary,N'')),NCHAR(10)) AS MealsSummary,
               STRING_AGG(CONVERT(NVARCHAR(MAX),NULLIF(d.PersonalCareSummary,N'')),NCHAR(10)) AS PersonalCareSummary,
               STRING_AGG(CONVERT(NVARCHAR(MAX),NULLIF(d.MobilitySummary,N'')),NCHAR(10)) AS MobilitySummary,
               STRING_AGG(CONVERT(NVARCHAR(MAX),NULLIF(d.ExerciseSummary,N'')),NCHAR(10)) AS ExerciseSummary,
               STRING_AGG(CONVERT(NVARCHAR(MAX),NULLIF(d.RecreationSummary,N'')),NCHAR(10)) AS RecreationSummary,
               STRING_AGG(CONVERT(NVARCHAR(MAX),NULLIF(d.RestSummary,N'')),NCHAR(10)) AS RestSummary,
               STRING_AGG(CONVERT(NVARCHAR(MAX),NULLIF(d.MedicationSummary,N'')),NCHAR(10)) AS MedicationSummary,
               STRING_AGG(CONVERT(NVARCHAR(MAX),NULLIF(d.HealthSummary,N'')),NCHAR(10)) AS HealthSummary,
               STRING_AGG(CONVERT(NVARCHAR(MAX),NULLIF(d.MentalSummary,N'')),NCHAR(10)) AS MentalSummary,
               STRING_AGG(CONVERT(NVARCHAR(MAX),NULLIF(d.OtherSummary,N'')),NCHAR(10)) AS OtherSummary,
               STRING_AGG(CONVERT(NVARCHAR(MAX),NULLIF(d.IncompleteTasksSummary,N'')),NCHAR(10)+NCHAR(10)) AS IncompleteTasksSummary,
               STRING_AGG(CONVERT(NVARCHAR(MAX),NULLIF(d.IncidentsSummary,N'')),NCHAR(10)) AS IncidentsSummary,
               STRING_AGG(CONVERT(NVARCHAR(MAX),NULLIF(d.StaffNotesSummary,N'')),NCHAR(10)) AS StaffNotesSummary,
               STRING_AGG(CONVERT(NVARCHAR(MAX),NULLIF(d.ManagerReviewNotes,N'')),NCHAR(10)) AS ManagerReviewNotes
        FROM dbo.DailyResidentDiaries d
        WHERE d.ElderlyID=g.ElderlyID AND d.DiaryDate=g.DiaryDate
    ) summaries
    OUTER APPLY (
        SELECT TOP (1) d.ApprovedBy
        FROM dbo.DailyResidentDiaries d
        WHERE d.ElderlyID=g.ElderlyID AND d.DiaryDate=g.DiaryDate AND d.ApprovedBy IS NOT NULL
        ORDER BY d.ApprovedAt DESC,d.DiaryID DESC
    ) approval;

    ;WITH FeedbackRows AS (
        SELECT d.ElderlyID,d.DiaryDate,f.FamilyUserID,f.FeedbackText,f.SubmittedAt,f.UpdatedAt,f.AcknowledgedAt,
               ROW_NUMBER() OVER (
                   PARTITION BY d.ElderlyID,d.DiaryDate,f.FamilyUserID
                   ORDER BY COALESCE(f.UpdatedAt,f.SubmittedAt) DESC,d.DiaryID DESC
               ) AS RowNum
        FROM dbo.DailyResidentDiaries d
        CROSS APPLY OPENJSON(COALESCE(d.FamilyFeedbackJson,N'[]'))
        WITH (
            FamilyUserID INT '$.FamilyUserID',
            FeedbackText NVARCHAR(4000) '$.FeedbackText',
            SubmittedAt DATETIME2 '$.SubmittedAt',
            UpdatedAt DATETIME2 '$.UpdatedAt',
            AcknowledgedAt DATETIME2 '$.AcknowledgedAt'
        ) f
        WHERE f.FamilyUserID IS NOT NULL
    ), FeedbackByDay AS (
        SELECT DISTINCT source.ElderlyID,source.DiaryDate,
               COALESCE((
                   SELECT f.FamilyUserID,f.FeedbackText,f.SubmittedAt,f.UpdatedAt,f.AcknowledgedAt
                   FROM FeedbackRows f
                   WHERE f.ElderlyID=source.ElderlyID AND f.DiaryDate=source.DiaryDate AND f.RowNum=1
                   ORDER BY f.FamilyUserID
                   FOR JSON PATH
               ),N'[]') AS FamilyFeedbackJson
        FROM FeedbackRows source
    )
    SELECT ElderlyID,DiaryDate,FamilyFeedbackJson
    INTO #FeedbackByDay
    FROM FeedbackByDay;

    UPDATE target
    SET target.Status=merged.Status,
        target.MealsSummary=merged.MealsSummary,target.PersonalCareSummary=merged.PersonalCareSummary,
        target.MobilitySummary=merged.MobilitySummary,target.ExerciseSummary=merged.ExerciseSummary,
        target.RecreationSummary=merged.RecreationSummary,target.RestSummary=merged.RestSummary,
        target.MedicationSummary=merged.MedicationSummary,target.HealthSummary=merged.HealthSummary,
        target.MentalSummary=merged.MentalSummary,target.OtherSummary=merged.OtherSummary,
        target.IncompleteTasksSummary=merged.IncompleteTasksSummary,target.IncidentsSummary=merged.IncidentsSummary,
        target.StaffNotesSummary=merged.StaffNotesSummary,target.ManagerReviewNotes=merged.ManagerReviewNotes,
        target.FamilyFeedbackJson=COALESCE(feedback.FamilyFeedbackJson,N'[]'),
        target.CreatedAt=merged.CreatedAt,target.StaffEditedAt=merged.StaffEditedAt,
        target.SubmittedAt=merged.SubmittedAt,target.RevisionRequestedAt=merged.RevisionRequestedAt,
        target.ApprovedBy=merged.ApprovedBy,target.ApprovedAt=merged.ApprovedAt,
        target.PublishedAt=merged.PublishedAt
    FROM dbo.DailyResidentDiaries target
    JOIN #DiaryGroups groups ON groups.KeepDiaryID=target.DiaryID
    JOIN #MergedDiaries merged ON merged.ElderlyID=groups.ElderlyID AND merged.DiaryDate=groups.DiaryDate
    LEFT JOIN #FeedbackByDay feedback ON feedback.ElderlyID=groups.ElderlyID AND feedback.DiaryDate=groups.DiaryDate;

    DELETE duplicateDiary
    FROM dbo.DailyResidentDiaries duplicateDiary
    JOIN #DiaryGroups groups ON groups.ElderlyID=duplicateDiary.ElderlyID
                            AND groups.DiaryDate=duplicateDiary.DiaryDate
    WHERE duplicateDiary.DiaryID<>groups.KeepDiaryID;

    IF COL_LENGTH(N'dbo.DailyResidentDiaries', N'ShiftName') IS NOT NULL
    BEGIN
        IF EXISTS (
            SELECT 1 FROM sys.check_constraints
            WHERE parent_object_id=OBJECT_ID(N'dbo.DailyResidentDiaries')
              AND name=N'CK_DailyResidentDiaries_ShiftName'
        )
            ALTER TABLE dbo.DailyResidentDiaries DROP CONSTRAINT CK_DailyResidentDiaries_ShiftName;

        DECLARE @ShiftDefault sysname;
        SELECT @ShiftDefault=dc.name
        FROM sys.default_constraints dc
        JOIN sys.columns c ON c.object_id=dc.parent_object_id AND c.column_id=dc.parent_column_id
        WHERE dc.parent_object_id=OBJECT_ID(N'dbo.DailyResidentDiaries') AND c.name=N'ShiftName';
        IF @ShiftDefault IS NOT NULL
            EXEC(N'ALTER TABLE dbo.DailyResidentDiaries DROP CONSTRAINT ' + QUOTENAME(@ShiftDefault));

        ALTER TABLE dbo.DailyResidentDiaries DROP COLUMN ShiftName;
    END;

    IF NOT EXISTS (
        SELECT 1 FROM sys.key_constraints
        WHERE parent_object_id=OBJECT_ID(N'dbo.DailyResidentDiaries')
          AND name=N'UQ_DailyResidentDiaries_ResidentDate'
    )
    BEGIN
        ALTER TABLE dbo.DailyResidentDiaries
            ADD CONSTRAINT UQ_DailyResidentDiaries_ResidentDate UNIQUE (ElderlyID,DiaryDate);
    END;

    COMMIT TRANSACTION;
    PRINT N'Consolidated daily diaries: one record per resident per date.';
END TRY
BEGIN CATCH
    IF @@TRANCOUNT>0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;
GO

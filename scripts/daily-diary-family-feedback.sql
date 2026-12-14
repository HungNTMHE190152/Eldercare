/* Keep feedback in the diary row so the workflow uses one fewer table. */
SET XACT_ABORT ON;
BEGIN TRANSACTION;

IF COL_LENGTH('dbo.DailyResidentDiaries', 'FamilyFeedbackJson') IS NULL
BEGIN
    ALTER TABLE dbo.DailyResidentDiaries
        ADD FamilyFeedbackJson NVARCHAR(MAX) NOT NULL
            CONSTRAINT DF_DailyResidentDiaries_FamilyFeedbackJson DEFAULT (N'[]') WITH VALUES;
END;
GO

/* Preserve every family's existing comment before removing the old feedback table. */
IF OBJECT_ID('dbo.DailyResidentDiaryFeedback', 'U') IS NOT NULL
BEGIN
    UPDATE d
    SET FamilyFeedbackJson = COALESCE((
        SELECT f.FamilyUserID, f.FeedbackText, f.SubmittedAt, f.UpdatedAt
        FROM dbo.DailyResidentDiaryFeedback f
        WHERE f.DiaryID = d.DiaryID
        ORDER BY f.FamilyUserID
        FOR JSON PATH
    ), N'[]')
    FROM dbo.DailyResidentDiaries d
    WHERE EXISTS (
        SELECT 1 FROM dbo.DailyResidentDiaryFeedback f WHERE f.DiaryID = d.DiaryID
    );

    DROP TABLE dbo.DailyResidentDiaryFeedback;
END;

IF NOT EXISTS (
    SELECT 1 FROM sys.check_constraints
    WHERE parent_object_id = OBJECT_ID('dbo.DailyResidentDiaries')
      AND name = 'CK_DailyResidentDiaries_FamilyFeedbackJson'
)
BEGIN
    ALTER TABLE dbo.DailyResidentDiaries
        ADD CONSTRAINT CK_DailyResidentDiaries_FamilyFeedbackJson
            CHECK (ISJSON(FamilyFeedbackJson) = 1);
END;

COMMIT TRANSACTION;
GO

/* Give legacy feedback entries immutable IDs so each Manager acknowledgement applies to one opinion. */
SET NOCOUNT ON;
SET XACT_ABORT ON;

BEGIN TRY
    BEGIN TRANSACTION;

    IF OBJECT_ID(N'dbo.DailyResidentDiaries',N'U') IS NULL
        THROW 51200, 'dbo.DailyResidentDiaries was not found. Run daily-care-diary.sql first.', 1;

    IF COL_LENGTH(N'dbo.DailyResidentDiaries',N'FamilyFeedbackJson') IS NULL
        THROW 51201, 'FamilyFeedbackJson was not found. Run daily-diary-family-feedback.sql first.', 1;

    UPDATE d
    SET FamilyFeedbackJson=COALESCE((
        SELECT COALESCE(NULLIF(f.FeedbackID,N''),CONVERT(NVARCHAR(36),NEWID())) AS FeedbackID,
               f.FamilyUserID,f.FeedbackText,f.SubmittedAt,f.UpdatedAt,f.AcknowledgedAt
        FROM OPENJSON(COALESCE(d.FamilyFeedbackJson,N'[]'))
        WITH (
            FeedbackID NVARCHAR(36) '$.FeedbackID',
            FamilyUserID INT '$.FamilyUserID',
            FeedbackText NVARCHAR(4000) '$.FeedbackText',
            SubmittedAt DATETIME2 '$.SubmittedAt',
            UpdatedAt DATETIME2 '$.UpdatedAt',
            AcknowledgedAt DATETIME2 '$.AcknowledgedAt'
        ) f
        ORDER BY f.SubmittedAt DESC,f.FamilyUserID
        FOR JSON PATH,INCLUDE_NULL_VALUES
    ),N'[]')
    FROM dbo.DailyResidentDiaries d
    WHERE EXISTS (
        SELECT 1 FROM OPENJSON(COALESCE(d.FamilyFeedbackJson,N'[]'))
        WITH (FeedbackID NVARCHAR(36) '$.FeedbackID') f
        WHERE f.FeedbackID IS NULL OR f.FeedbackID=N''
    );

    COMMIT TRANSACTION;
    PRINT N'Legacy feedback entries now have independent IDs.';
END TRY
BEGIN CATCH
    IF @@TRANCOUNT>0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;
GO

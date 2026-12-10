/* Add verified-family comments to already published daily resident diaries. Safe to rerun. */
IF OBJECT_ID('dbo.DailyResidentDiaryFeedback', 'U') IS NULL
BEGIN
    CREATE TABLE dbo.DailyResidentDiaryFeedback (
        FeedbackID INT IDENTITY(1,1) NOT NULL CONSTRAINT PK_DailyResidentDiaryFeedback PRIMARY KEY,
        DiaryID INT NOT NULL,
        FamilyUserID INT NOT NULL,
        FeedbackText NVARCHAR(4000) NOT NULL,
        SubmittedAt DATETIME2 NOT NULL CONSTRAINT DF_DailyResidentDiaryFeedback_SubmittedAt DEFAULT (SYSDATETIME()),
        UpdatedAt DATETIME2 NULL,
        CONSTRAINT UQ_DailyResidentDiaryFeedback_DiaryFamily UNIQUE (DiaryID, FamilyUserID),
        CONSTRAINT CK_DailyResidentDiaryFeedback_NotBlank CHECK (LEN(LTRIM(RTRIM(FeedbackText))) > 0),
        CONSTRAINT FK_DailyResidentDiaryFeedback_Diary
            FOREIGN KEY (DiaryID) REFERENCES dbo.DailyResidentDiaries(DiaryID),
        CONSTRAINT FK_DailyResidentDiaryFeedback_FamilyUser
            FOREIGN KEY (FamilyUserID) REFERENCES dbo.Users(UserID)
    );
END;
GO

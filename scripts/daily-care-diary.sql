/* Add manager-reviewed daily care diary fields to assigned care tasks. Safe to run more than once. */
IF COL_LENGTH('dbo.CareTasks', 'DiaryStatus') IS NULL
BEGIN
    ALTER TABLE dbo.CareTasks
        ADD DiaryStatus NVARCHAR(20) NOT NULL
            CONSTRAINT DF_CareTasks_DiaryStatus DEFAULT ('NOT_REPORTED') WITH VALUES;
END;
GO

IF COL_LENGTH('dbo.CareTasks', 'ReviewedBy') IS NULL
BEGIN
    ALTER TABLE dbo.CareTasks ADD ReviewedBy INT NULL;
END;
GO

IF COL_LENGTH('dbo.CareTasks', 'ReviewedAt') IS NULL
BEGIN
    ALTER TABLE dbo.CareTasks ADD ReviewedAt DATETIME2 NULL;
END;
GO

IF COL_LENGTH('dbo.CareTasks', 'ReviewNotes') IS NULL
BEGIN
    ALTER TABLE dbo.CareTasks ADD ReviewNotes NVARCHAR(1000) NULL;
END;
GO

IF NOT EXISTS (
    SELECT 1 FROM sys.check_constraints
    WHERE parent_object_id = OBJECT_ID('dbo.CareTasks') AND name = 'CK_CareTasks_DiaryStatus'
)
BEGIN
    ALTER TABLE dbo.CareTasks
        ADD CONSTRAINT CK_CareTasks_DiaryStatus
            CHECK (DiaryStatus IN ('NOT_REPORTED', 'PENDING_REVIEW', 'RETURNED', 'PUBLISHED'));
END;
GO

IF NOT EXISTS (
    SELECT 1 FROM sys.foreign_keys
    WHERE parent_object_id = OBJECT_ID('dbo.CareTasks') AND name = 'FK_CareTasks_DiaryReviewedBy'
)
BEGIN
    ALTER TABLE dbo.CareTasks
        ADD CONSTRAINT FK_CareTasks_DiaryReviewedBy
            FOREIGN KEY (ReviewedBy) REFERENCES dbo.Users(UserID);
END;
GO

IF NOT EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE object_id = OBJECT_ID('dbo.CareTasks') AND name = 'IX_CareTasks_DiaryStatus_ReportedAt'
)
BEGIN
    CREATE INDEX IX_CareTasks_DiaryStatus_ReportedAt
        ON dbo.CareTasks (DiaryStatus, ReportedAt)
        INCLUDE (CarePlanID, AssignedEmployeeID, TaskName, TaskType, ScheduledTime, Status);
END;
GO

/* Per-task report fields: the task report remains distinct from the resident's daily diary. */
IF COL_LENGTH('dbo.CareTasks', 'CareCategory') IS NULL
BEGIN
    ALTER TABLE dbo.CareTasks ADD CareCategory NVARCHAR(30) NOT NULL
        CONSTRAINT DF_CareTasks_CareCategory DEFAULT ('OTHER') WITH VALUES;
END;
GO

IF COL_LENGTH('dbo.CareTasks', 'StartedAt') IS NULL
    ALTER TABLE dbo.CareTasks ADD StartedAt DATETIME2 NULL;
GO

IF COL_LENGTH('dbo.CareTasks', 'Notes') IS NULL
    ALTER TABLE dbo.CareTasks ADD Notes NVARCHAR(1000) NULL;
GO

IF COL_LENGTH('dbo.CareTasks', 'IncidentOccurred') IS NULL
BEGIN
    ALTER TABLE dbo.CareTasks ADD IncidentOccurred BIT NOT NULL
        CONSTRAINT DF_CareTasks_IncidentOccurred DEFAULT (0) WITH VALUES;
END;
GO

IF COL_LENGTH('dbo.CareTasks', 'ReminderSentAt') IS NULL
    ALTER TABLE dbo.CareTasks ADD ReminderSentAt DATETIME2 NULL;
GO

IF NOT EXISTS (
    SELECT 1 FROM sys.check_constraints
    WHERE parent_object_id = OBJECT_ID('dbo.CareTasks') AND name = 'CK_CareTasks_CareCategory'
)
BEGIN
    ALTER TABLE dbo.CareTasks ADD CONSTRAINT CK_CareTasks_CareCategory
        CHECK (CareCategory IN ('MEAL','PERSONAL_CARE','MOBILITY','EXERCISE','RECREATION','REST',
                                'MEDICATION','HEALTH','MENTAL','OTHER'));
END;
GO

IF OBJECT_ID('dbo.DailyResidentDiaries', 'U') IS NULL
BEGIN
    CREATE TABLE dbo.DailyResidentDiaries (
        DiaryID INT IDENTITY(1,1) NOT NULL CONSTRAINT PK_DailyResidentDiaries PRIMARY KEY,
        ElderlyID INT NOT NULL,
        DiaryDate DATE NOT NULL,
        Status NVARCHAR(20) NOT NULL CONSTRAINT DF_DailyResidentDiaries_Status DEFAULT ('DRAFT'),
        MealsSummary NVARCHAR(MAX) NULL,
        PersonalCareSummary NVARCHAR(MAX) NULL,
        MobilitySummary NVARCHAR(MAX) NULL,
        ExerciseSummary NVARCHAR(MAX) NULL,
        RecreationSummary NVARCHAR(MAX) NULL,
        RestSummary NVARCHAR(MAX) NULL,
        MedicationSummary NVARCHAR(MAX) NULL,
        HealthSummary NVARCHAR(MAX) NULL,
        MentalSummary NVARCHAR(MAX) NULL,
        OtherSummary NVARCHAR(MAX) NULL,
        IncompleteTasksSummary NVARCHAR(MAX) NULL,
        IncidentsSummary NVARCHAR(MAX) NULL,
        StaffNotesSummary NVARCHAR(MAX) NULL,
        FamilyFeedbackJson NVARCHAR(MAX) NOT NULL
            CONSTRAINT DF_DailyResidentDiaries_FamilyFeedbackJson DEFAULT (N'[]'),
        ManagerReviewNotes NVARCHAR(1000) NULL,
        CreatedAt DATETIME2 NOT NULL CONSTRAINT DF_DailyResidentDiaries_CreatedAt DEFAULT (SYSDATETIME()),
        SubmittedAt DATETIME2 NULL,
        RevisionRequestedAt DATETIME2 NULL,
        StaffEditedAt DATETIME2 NULL,
        ApprovedBy INT NULL,
        ApprovedAt DATETIME2 NULL,
        PublishedAt DATETIME2 NULL,
        CONSTRAINT UQ_DailyResidentDiaries_ResidentDate UNIQUE (ElderlyID, DiaryDate),
        CONSTRAINT CK_DailyResidentDiaries_Status
            CHECK (Status IN ('DRAFT','PENDING_REVIEW','REVISION_REQUIRED','APPROVED','PUBLISHED')),
        CONSTRAINT CK_DailyResidentDiaries_FamilyFeedbackJson CHECK (ISJSON(FamilyFeedbackJson)=1),
        CONSTRAINT FK_DailyResidentDiaries_Elderly
            FOREIGN KEY (ElderlyID) REFERENCES dbo.ElderlyProfiles(ElderlyID),
        CONSTRAINT FK_DailyResidentDiaries_ApprovedBy
            FOREIGN KEY (ApprovedBy) REFERENCES dbo.Users(UserID)
    );
END;
GO

IF COL_LENGTH('dbo.DailyResidentDiaries', 'OtherSummary') IS NULL
    ALTER TABLE dbo.DailyResidentDiaries ADD OtherSummary NVARCHAR(MAX) NULL;
GO

IF COL_LENGTH('dbo.DailyResidentDiaries', 'StaffEditedAt') IS NULL
    ALTER TABLE dbo.DailyResidentDiaries ADD StaffEditedAt DATETIME2 NULL;
GO

/* Make sure tasks created before this migration also have their one-per-resident/day draft. */
INSERT INTO dbo.DailyResidentDiaries (ElderlyID,DiaryDate,Status)
SELECT DISTINCT p.ElderlyID,CAST(t.ScheduledTime AS date),'DRAFT'
FROM dbo.CareTasks t JOIN dbo.CarePlans p ON p.CarePlanID=t.CarePlanID
WHERE (t.Status<>'CANCELLED' OR t.ReportedAt IS NOT NULL)
  AND NOT EXISTS (SELECT 1 FROM dbo.DailyResidentDiaries d
                  WHERE d.ElderlyID=p.ElderlyID AND d.DiaryDate=CAST(t.ScheduledTime AS date));
GO

IF NOT EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE object_id = OBJECT_ID('dbo.DailyResidentDiaries') AND name = 'IX_DailyResidentDiaries_Status_Date'
)
BEGIN
    CREATE INDEX IX_DailyResidentDiaries_Status_Date
        ON dbo.DailyResidentDiaries (Status, DiaryDate DESC)
        INCLUDE (ElderlyID, SubmittedAt, PublishedAt);
END;
GO

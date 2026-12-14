SET XACT_ABORT ON;
BEGIN TRANSACTION;
IF COL_LENGTH(N'dbo.AdmissionRequests', N'ProcessedBy') IS NULL
    ALTER TABLE dbo.AdmissionRequests ADD ProcessedBy INT NULL REFERENCES dbo.Users(UserID);
IF COL_LENGTH(N'dbo.AdmissionRequests', N'ProcessedAt') IS NULL
    ALTER TABLE dbo.AdmissionRequests ADD ProcessedAt DATETIME2 NULL;
IF COL_LENGTH(N'dbo.AdmissionRequests', N'ProcessingNote') IS NULL
    ALTER TABLE dbo.AdmissionRequests ADD ProcessingNote NVARCHAR(500) NULL;
IF COL_LENGTH(N'dbo.AdmissionRequests', N'PriorEndDate') IS NULL
    ALTER TABLE dbo.AdmissionRequests ADD PriorEndDate DATE NULL;
IF COL_LENGTH(N'dbo.AdmissionRequests', N'SystemGenerated') IS NULL
    ALTER TABLE dbo.AdmissionRequests ADD SystemGenerated BIT NOT NULL DEFAULT 0;
COMMIT TRANSACTION;

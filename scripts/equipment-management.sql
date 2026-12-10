SET XACT_ABORT ON;
SET ANSI_NULLS ON;
SET ANSI_PADDING ON;
SET ANSI_WARNINGS ON;
SET ARITHABORT ON;
SET CONCAT_NULL_YIELDS_NULL ON;
SET QUOTED_IDENTIFIER ON;
SET NUMERIC_ROUNDABORT OFF;
BEGIN TRANSACTION;

IF COL_LENGTH(N'dbo.Equipment', N'FloorID') IS NULL
    ALTER TABLE dbo.Equipment ADD FloorID INT NULL
        CONSTRAINT FK_Equipment_FacilityLocations REFERENCES dbo.FacilityLocations(FloorID);

IF OBJECT_ID(N'dbo.CK_Equipment_OneLocation', N'C') IS NULL
    EXEC(N'ALTER TABLE dbo.Equipment ADD CONSTRAINT CK_Equipment_OneLocation CHECK (RoomID IS NULL OR FloorID IS NULL)');

IF OBJECT_ID(N'dbo.EquipmentMaintenance', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.EquipmentMaintenance (
        MaintenanceID INT IDENTITY PRIMARY KEY,
        EquipmentID INT NOT NULL REFERENCES dbo.Equipment(EquipmentID),
        ReportedBy INT NOT NULL REFERENCES dbo.Users(UserID),
        AssignedTo INT NULL REFERENCES dbo.Users(UserID),
        Status VARCHAR(20) NOT NULL CHECK (Status IN ('REPORTED','ASSIGNED','REVIEW','COMPLETED')),
        RestoreStatus NVARCHAR(30) NOT NULL CHECK (RestoreStatus IN ('AVAILABLE','IN_USE')),
        ReportedAt DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
        ClosedAt DATETIME2 NULL,
        CHECK ((Status = 'COMPLETED' AND ClosedAt IS NOT NULL) OR (Status <> 'COMPLETED' AND ClosedAt IS NULL))
    );
    CREATE UNIQUE INDEX UQ_EquipmentMaintenance_Open ON dbo.EquipmentMaintenance(EquipmentID) WHERE ClosedAt IS NULL;
END;

IF OBJECT_ID(N'dbo.EquipmentMaintenanceHistory', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.EquipmentMaintenanceHistory (
        EventID INT IDENTITY PRIMARY KEY,
        MaintenanceID INT NOT NULL REFERENCES dbo.EquipmentMaintenance(MaintenanceID),
        ActorID INT NOT NULL REFERENCES dbo.Users(UserID),
        AssignedTo INT NULL REFERENCES dbo.Users(UserID),
        EventType VARCHAR(20) NOT NULL CHECK (EventType IN ('REPORT','ASSIGN','REPAIR','REWORK','APPROVE')),
        Note NVARCHAR(2000) NOT NULL,
        EventAt DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME()
    );
    CREATE INDEX IX_EquipmentMaintenanceHistory_Maintenance ON dbo.EquipmentMaintenanceHistory(MaintenanceID,EventID);
END;

COMMIT TRANSACTION;

/* Adds equipment inventory metadata without creating any new database tables. */
SET XACT_ABORT ON;
BEGIN TRANSACTION;

IF COL_LENGTH(N'dbo.Equipment', N'Manufacturer') IS NULL
    ALTER TABLE dbo.Equipment ADD Manufacturer NVARCHAR(120) NULL;

IF COL_LENGTH(N'dbo.Equipment', N'Model') IS NULL
    ALTER TABLE dbo.Equipment ADD Model NVARCHAR(120) NULL;

IF COL_LENGTH(N'dbo.Equipment', N'SerialNumber') IS NULL
    ALTER TABLE dbo.Equipment ADD SerialNumber NVARCHAR(100) NULL;

IF COL_LENGTH(N'dbo.Equipment', N'PurchaseDate') IS NULL
    ALTER TABLE dbo.Equipment ADD PurchaseDate DATE NULL;

IF COL_LENGTH(N'dbo.Equipment', N'WarrantyExpiry') IS NULL
    ALTER TABLE dbo.Equipment ADD WarrantyExpiry DATE NULL;

IF NOT EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE object_id = OBJECT_ID(N'dbo.Equipment') AND name = N'UX_Equipment_SerialNumber'
)
    EXEC(N'CREATE UNIQUE INDEX UX_Equipment_SerialNumber
          ON dbo.Equipment(SerialNumber)
          WHERE SerialNumber IS NOT NULL');

COMMIT TRANSACTION;

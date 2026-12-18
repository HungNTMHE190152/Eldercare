/* Remove the unused legacy DailyDiaries table after verifying it has no data or incoming foreign keys.
   The active workflow stores one row per resident/date in dbo.DailyResidentDiaries. */
SET NOCOUNT ON;

IF OBJECT_ID(N'dbo.DailyDiaries', N'U') IS NULL
BEGIN
    PRINT N'dbo.DailyDiaries does not exist; no action needed.';
    RETURN;
END;

IF EXISTS (SELECT 1 FROM dbo.DailyDiaries)
BEGIN
    RAISERROR(N'dbo.DailyDiaries contains data; migrate it before dropping the table.', 16, 1);
    RETURN;
END;

IF EXISTS (
    SELECT 1
    FROM sys.foreign_keys
    WHERE referenced_object_id = OBJECT_ID(N'dbo.DailyDiaries')
)
BEGIN
    RAISERROR(N'A foreign key references dbo.DailyDiaries; resolve that dependency before dropping the table.', 16, 1);
    RETURN;
END;

DROP TABLE dbo.DailyDiaries;
PRINT N'dbo.DailyDiaries removed; dbo.DailyResidentDiaries is unchanged.';

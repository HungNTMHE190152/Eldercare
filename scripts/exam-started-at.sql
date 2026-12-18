-- The doctor presses "Bắt đầu khám" when an exam starts, so the system knows who is examining right now
-- (shown when calling a doctor for an urgent exam). Adds one column, no new table. Safe to run more than once.
-- Back up the database first.
--   sqlcmd -S localhost,1433 -E -C -b -d ElderCareDB_V3_Simple -f 65001 -i scripts/exam-started-at.sql
SET NOCOUNT ON;
IF COL_LENGTH('dbo.MedicalRecords', 'StartedAt') IS NULL
    ALTER TABLE dbo.MedicalRecords ADD StartedAt datetime2(0) NULL;

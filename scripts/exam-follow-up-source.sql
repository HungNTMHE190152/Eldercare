-- A follow-up exam remembers the exam that booked it, so the doctor sees what is being checked again.
-- Adds one column, no new table. Safe to run more than once.
-- Back up the database first.
--   sqlcmd -S localhost,1433 -E -C -b -d ElderCareDB_V3_Simple -f 65001 -i scripts/exam-follow-up-source.sql
SET NOCOUNT ON;
IF COL_LENGTH('dbo.MedicalRecords', 'FollowUpOfID') IS NULL
BEGIN
    ALTER TABLE dbo.MedicalRecords ADD FollowUpOfID int NULL
        CONSTRAINT FK_MedicalRecords_FollowUpOf REFERENCES dbo.MedicalRecords (MedicalRecordID);
END;

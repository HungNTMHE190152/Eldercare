-- Lecturer feedback on the health examination flow:
--   * a doctor can book a follow-up exam (new ExaminationType FOLLOW_UP); urgent exams use ADDITIONAL;
--   * prescriptions no longer wait for the family to confirm them, so those still waiting become CONFIRMED
--     (waiting for the family to bring the medicine). An open family question stays in ClarificationRequest.
-- No new table. Safe to run more than once. Back up the database first.
--   sqlcmd -S localhost,1433 -E -C -b -d ElderCareDB_V3_Simple -f 65001 -i scripts/exam-follow-up.sql
SET NOCOUNT ON;
SET XACT_ABORT ON;
BEGIN TRANSACTION;

DECLARE @check sysname = (SELECT name FROM sys.check_constraints
                          WHERE parent_object_id = OBJECT_ID('dbo.MedicalRecords') AND definition LIKE '%ExaminationType%');
IF @check IS NOT NULL
    EXEC ('ALTER TABLE dbo.MedicalRecords DROP CONSTRAINT ' + @check);
ALTER TABLE dbo.MedicalRecords ADD CONSTRAINT CK_MedicalRecords_ExaminationType
    CHECK (ExaminationType IN ('INITIAL', 'PERIODIC', 'ADDITIONAL', 'FOLLOW_UP'));

UPDATE dbo.Prescriptions SET Status = 'CONFIRMED' WHERE Status IN ('WAITING_FAMILY', 'QUESTION');

COMMIT TRANSACTION;
PRINT 'Exam follow-up migration done.';

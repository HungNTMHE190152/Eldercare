-- Resets the examination demo (residents E1-E4 from seed-exam-demo.sql) to a clean state relative to today.
-- Run seed-exam-demo.sql once first, then run this script before each demo:
--   sqlcmd -S localhost,1433 -E -C -d ElderCareDB_V3_Simple -f 65001 -i scripts/reset-exam-demo.sql
--
-- Demo story after the reset (D = today):
--   E1 Nguyễn Văn An   checked in D 07:00, initial exam D 15:00 with doctor1
--   E2 Lê Thị Bình     periodic exam D 16:00 with doctor2
--   E3 Phạm Văn Cường  periodic exam yesterday was not done (becomes MISSED), abnormal readings today
--                      -> doctor1 books a make-up exam with themself, examines, sees red values, books a follow-up
--   E4 Hoàng Thị Dung  last periodic exam 28 days ago, due in 2 days without a schedule -> doctor2 books it;
--                      takes Paracetamol 500mg at 08:00, 14:00, 20:00 brought by the family (yesterday given, today pending)
--                      -> Nurse records doses
-- Medication flow to show live: doctor1 examines An and prescribes -> family buys the medicine
-- -> nurse receives and checks it -> nurse gives (reminded every 15 minutes while a dose is due).
SET NOCOUNT ON;
SET XACT_ABORT ON;

DECLARE @e TABLE (Code char(2) PRIMARY KEY, ElderlyID int, DaysIn int);
INSERT @e (Code, ElderlyID, DaysIn)
SELECT RIGHT(c.ContractCode, 2), r.ElderlyID, v.DaysIn
FROM dbo.Contracts c JOIN dbo.AdmissionRequests r ON r.RequestID = c.RequestID
JOIN (VALUES ('E1', 0), ('E2', 35), ('E3', 60), ('E4', 40)) v(Code, DaysIn) ON v.Code = RIGHT(c.ContractCode, 2)
WHERE (c.ContractCode LIKE 'HD-2026-E_' OR c.ContractCode LIKE 'EC-EXAM-E_');
IF (SELECT COUNT(*) FROM @e) <> 4
BEGIN
    RAISERROR('Run scripts/seed-exam-demo.sql first.', 16, 1);
    RETURN;
END;

BEGIN TRANSACTION;

DECLARE @t datetime = CAST(CAST(GETDATE() AS date) AS datetime);
DECLARE @doc1 int = (SELECT UserID FROM dbo.Users WHERE Email = 'doctor1@eldercare.demo');
DECLARE @doc2 int = (SELECT UserID FROM dbo.Users WHERE Email = 'doctor2@eldercare.demo');
DECLARE @nurse int = (SELECT UserID FROM dbo.Users WHERE Email = 'nurse@eldercare.demo');
DECLARE @E1 int = (SELECT ElderlyID FROM @e WHERE Code = 'E1');
DECLARE @E2 int = (SELECT ElderlyID FROM @e WHERE Code = 'E2');
DECLARE @E3 int = (SELECT ElderlyID FROM @e WHERE Code = 'E3');
DECLARE @E4 int = (SELECT ElderlyID FROM @e WHERE Code = 'E4');

-- Clear medication records, examinations, measurements and their notifications
DELETE s FROM dbo.MedicationSchedules s JOIN dbo.Prescriptions p ON p.PrescriptionID = s.PrescriptionID
JOIN dbo.MedicalRecords m ON m.MedicalRecordID = p.MedicalRecordID WHERE m.ElderlyID IN (SELECT ElderlyID FROM @e);
DELETE t FROM dbo.MedicineTransactions t JOIN dbo.Prescriptions p ON p.PrescriptionID = t.PrescriptionID
JOIN dbo.MedicalRecords m ON m.MedicalRecordID = p.MedicalRecordID WHERE m.ElderlyID IN (SELECT ElderlyID FROM @e);
DELETE p FROM dbo.Prescriptions p JOIN dbo.MedicalRecords m ON m.MedicalRecordID = p.MedicalRecordID
WHERE m.ElderlyID IN (SELECT ElderlyID FROM @e);
DELETE FROM dbo.MedicalRecords WHERE ElderlyID IN (SELECT ElderlyID FROM @e);
DELETE FROM dbo.HealthRecords WHERE ElderlyID IN (SELECT ElderlyID FROM @e);
DELETE FROM dbo.Notifications WHERE NotificationType IN ('EXAMINATION', 'MEDICATION', 'HEALTH');

-- Move check-in times so the stay is relative to today
UPDATE r SET StartDate = DATEADD(HOUR, 7, DATEADD(DAY, -e.DaysIn, @t)), CheckedInAt = DATEADD(HOUR, 7, DATEADD(DAY, -e.DaysIn, @t)),
             PlannedEndDate = DATEADD(MONTH, 6, CAST(DATEADD(DAY, -e.DaysIn, @t) AS date))
FROM dbo.ResidencyRecords r JOIN @e e ON e.ElderlyID = r.ElderlyID WHERE r.Status = 'ACTIVE';

INSERT dbo.MedicalRecords (ElderlyID, DoctorID, ScheduledAt, ExaminationDate, ExaminationType, Status, Symptoms, Diagnosis, TreatmentPlan, CareRecommendation) VALUES
 (@E1, @doc1, DATEADD(HOUR, 15, @t), NULL, 'INITIAL', 'SCHEDULED', NULL, NULL, NULL, NULL),
 (@E2, @doc1, DATEADD(HOUR, 9, DATEADD(DAY, -34, @t)), DATEADD(HOUR, 9, DATEADD(DAY, -34, @t)), 'INITIAL', 'COMPLETED',
     N'Mệt mỏi, khát nước', N'Đái tháo đường type 2 kiểm soát chưa tốt', N'Duy trì Metformin, theo dõi đường huyết',
     N'Ăn kiêng ít đường, đo đường huyết mỗi sáng, đi bộ nhẹ 20 phút/ngày'),
 (@E2, @doc2, DATEADD(HOUR, 16, @t), NULL, 'PERIODIC', 'SCHEDULED', NULL, NULL, NULL, NULL),
 (@E3, @doc1, DATEADD(HOUR, 9, DATEADD(DAY, -59, @t)), DATEADD(HOUR, 9, DATEADD(DAY, -59, @t)), 'INITIAL', 'COMPLETED',
     N'Khó thở khi gắng sức, phù nhẹ hai chân', N'Suy tim độ II', N'Lợi tiểu, hạn chế muối',
     N'Hạn chế muối dưới 5g/ngày, đo huyết áp 2 lần/ngày, cân nặng mỗi sáng'),
 (@E3, @doc1, DATEADD(HOUR, 9, DATEADD(DAY, -29, @t)), DATEADD(HOUR, 9, DATEADD(DAY, -29, @t)), 'PERIODIC', 'COMPLETED',
     N'Phù chân giảm', N'Suy tim độ II ổn định', N'Tiếp tục lợi tiểu',
     N'Duy trì chế độ ăn nhạt, theo dõi huyết áp'),
 (@E3, @doc1, DATEADD(HOUR, 9, DATEADD(DAY, -1, @t)), NULL, 'PERIODIC', 'SCHEDULED', NULL, NULL, NULL, NULL),
 (@E4, @doc2, DATEADD(HOUR, 9, DATEADD(DAY, -39, @t)), DATEADD(HOUR, 9, DATEADD(DAY, -39, @t)), 'INITIAL', 'COMPLETED',
     N'Đau khớp gối khi đi lại', N'Thoái hóa khớp gối hai bên', N'Giảm đau khi cần, vật lý trị liệu',
     N'Tập vật lý trị liệu 3 buổi/tuần, hỗ trợ khi đi cầu thang'),
 (@E4, @doc2, DATEADD(HOUR, 9, DATEADD(DAY, -28, @t)), DATEADD(HOUR, 9, DATEADD(DAY, -28, @t)), 'PERIODIC', 'COMPLETED',
     N'Đau khớp giảm', N'Thoái hóa khớp gối ổn định', N'Tiếp tục vật lý trị liệu',
     N'Duy trì lịch tập, theo dõi đau khớp');

INSERT dbo.HealthRecords (ElderlyID, ImportedBy, HeartRate, SystolicBP, DiastolicBP, SpO2, Temperature, BloodGlucose, MeasuredAt, ImportedAt, SourceFileName) VALUES
 (@E1, @nurse, 76, 138, 86, 97, 36.6, 110, DATEADD(HOUR, 8,  @t), GETDATE(), 'demo.csv'),
 (@E1, @nurse, 80, 142, 88, 96, 36.8, NULL, DATEADD(HOUR, 11, @t), GETDATE(), 'demo.csv'),
 (@E2, @nurse, 72, 128, 80, 98, 36.5, 168, DATEADD(HOUR, 6,  @t), GETDATE(), 'demo.csv'),
 (@E2, @nurse, 74, 130, 82, 97, 36.7, 262, DATEADD(HOUR, 20, DATEADD(DAY, -1, @t)), GETDATE(), 'demo.csv'),
 (@E3, @nurse, 118, 185, 112, 90, 37.2, 120, DATEADD(HOUR, 7,  @t), GETDATE(), 'demo.csv'),
 (@E3, @nurse, 124, 178, 104, 91, 38.1, 115, DATEADD(HOUR, 19, DATEADD(DAY, -1, @t)), GETDATE(), 'demo.csv'),
 (@E3, @nurse, 96, 150, 92, 95, 36.9, 118, DATEADD(HOUR, 7,  DATEADD(DAY, -2, @t)), GETDATE(), 'demo.csv'),
 (@E4, @nurse, 70, 124, 78, 98, 36.4, 98,  DATEADD(HOUR, 7,  @t), GETDATE(), 'demo.csv');

-- E4 Dung: an active prescription from her last exam, medicine received, yesterday's doses given
DECLARE @family2 int = (SELECT UserID FROM dbo.Users WHERE Email = 'family2@eldercare.demo');
DECLARE @lastExam int = (SELECT TOP (1) MedicalRecordID FROM dbo.MedicalRecords WHERE ElderlyID = @E4 AND Status = 'COMPLETED'
                         ORDER BY ExaminationDate DESC);
INSERT dbo.Prescriptions (MedicalRecordID, MedicineName, Strength, AdministrationRoute, Dosage, StockUnit, Frequency, Instructions,
                          StartDate, EndDate, Status, FamilyConfirmedBy, FamilyConfirmedAt)
VALUES (@lastExam, N'Paracetamol', N'500mg', 'ORAL', '1', N'viên', '08:00, 14:00, 20:00', N'Uống sau ăn khi đau khớp',
        CAST(DATEADD(DAY, -1, @t) AS date), CAST(DATEADD(DAY, 3, @t) AS date), 'ACTIVE', @family2, DATEADD(HOUR, -30, @t));
DECLARE @rx int = SCOPE_IDENTITY();
INSERT dbo.MedicineTransactions (PrescriptionID, SuppliedBy, ReceivedBy, Quantity, ExpiryDate, VerificationStatus, TransactionType, ReceivedAt)
VALUES (@rx, @family2, @nurse, 15, DATEADD(YEAR, 1, CAST(@t AS date)), 'ACCEPTED', 'RECEIPT', DATEADD(HOUR, -26, @t));
INSERT dbo.MedicationSchedules (PrescriptionID, ScheduledTime, Status, AdministeredBy, AdministeredAt, ActualDosage, QuantityUsed)
SELECT @rx, DATEADD(HOUR, h.H, DATEADD(DAY, d.D, @t)),
       CASE WHEN d.D < 0 THEN 'GIVEN' ELSE 'PENDING' END,
       CASE WHEN d.D < 0 THEN @nurse END, CASE WHEN d.D < 0 THEN DATEADD(MINUTE, 5, DATEADD(HOUR, h.H, DATEADD(DAY, d.D, @t))) END,
       CASE WHEN d.D < 0 THEN N'1 viên' END, CASE WHEN d.D < 0 THEN 1 ELSE 0 END
FROM (VALUES (-1), (0), (1), (2), (3)) d(D) CROSS JOIN (VALUES (8), (14), (20)) h(H);

COMMIT TRANSACTION;
PRINT 'Exam demo reset.';

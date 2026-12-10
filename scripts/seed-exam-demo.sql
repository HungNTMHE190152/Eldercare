-- Demo data for testing the periodic health examination flow (SW04).
-- Idempotent: does nothing when doctor1@eldercare.demo already exists.
-- Password for every demo account: see SeedSepayDemo.DEMO_PASSWORD.
-- Run: sqlcmd -S localhost,1433 -E -C -d ElderCareDB_V3_Simple -f 65001 -i scripts/seed-exam-demo.sql
SET NOCOUNT ON;
SET XACT_ABORT ON;
IF EXISTS (SELECT 1 FROM dbo.Users WHERE Email = 'doctor1@eldercare.demo')
BEGIN
    PRINT 'Exam demo data already exists.';
    RETURN;
END;

BEGIN TRANSACTION;

DECLARE @hash nvarchar(255) = N'pbkdf2-sha256$JBoG1VUqsi/SaSW6e971Gg==$vg9lu8kNqYLdu9+Y5N6KHcnjpzC9nlfutbWGWG4IjYg=';
DECLARE @now datetime = GETDATE();
DECLARE @today date = CAST(@now AS date);
DECLARE @t datetime = CAST(@today AS datetime);

-- Accounts (reuse the SePay demo accounts when they exist)
DECLARE @u TABLE (Email nvarchar(254), RoleName nvarchar(50), FullName nvarchar(150), Position nvarchar(30), Specialization nvarchar(150));
INSERT @u VALUES
 ('admin@eldercare.demo',     'Administrator', N'Quản trị viên Phan Anh Tú', NULL, NULL),
 ('manager@eldercare.demo',   'Manager',       N'Quản lý Trần Quốc Bảo', NULL, NULL),
 ('doctor1@eldercare.demo',   'Doctor',        N'BS. Trần Minh Đức', NULL, N'Nội tổng quát'),
 ('doctor2@eldercare.demo',   'Doctor',        N'BS. Phạm Thu Hà', NULL, N'Lão khoa'),
 ('nurse@eldercare.demo',     'Staff',         N'Điều dưỡng Ngô Thị Mai', 'Nurse', NULL),
 ('caregiver@eldercare.demo', 'Staff',         N'Chăm sóc Đỗ Văn Hùng', 'Caregiver', NULL),
 ('reception@eldercare.demo', 'Staff',         N'Tiếp nhận Lý Thu Trang', 'Receptionist', NULL),
 ('cashier@eldercare.demo',   'Staff',         N'Thu ngân Hoàng Mỹ Linh', 'Cashier', NULL),
 ('family@eldercare.demo',    'Family',        N'Nguyễn Thị Lan (Người thân)', NULL, NULL),
 ('family2@eldercare.demo',   'Family',        N'Lê Văn Tuấn (Người thân)', NULL, NULL);
INSERT dbo.Users (RoleID, FullName, Email, PasswordHash, Position, Specialization, Status)
SELECT r.RoleID, u.FullName, u.Email, @hash, u.Position, u.Specialization, 'ACTIVE'
FROM @u u JOIN dbo.Roles r ON r.RoleName = u.RoleName
WHERE NOT EXISTS (SELECT 1 FROM dbo.Users x WHERE x.Email = u.Email);

DECLARE @manager int = (SELECT UserID FROM dbo.Users WHERE Email = 'manager@eldercare.demo');
DECLARE @doc1 int = (SELECT UserID FROM dbo.Users WHERE Email = 'doctor1@eldercare.demo');
DECLARE @doc2 int = (SELECT UserID FROM dbo.Users WHERE Email = 'doctor2@eldercare.demo');
DECLARE @nurse int = (SELECT UserID FROM dbo.Users WHERE Email = 'nurse@eldercare.demo');
DECLARE @reception int = (SELECT UserID FROM dbo.Users WHERE Email = 'reception@eldercare.demo');
DECLARE @fam1 int = (SELECT UserID FROM dbo.Users WHERE Email = 'family@eldercare.demo');
DECLARE @fam2 int = (SELECT UserID FROM dbo.Users WHERE Email = 'family2@eldercare.demo');

-- Floor B, rooms 201-206 (single standard, one bed each). 205-206 stay free.
DECLARE @floor int = (SELECT FloorID FROM dbo.FacilityLocations WHERE BuildingName = N'Tòa B' AND FloorNumber = 2);
IF @floor IS NULL
BEGIN
    INSERT dbo.FacilityLocations (BuildingName, FloorNumber) VALUES (N'Tòa B', 2);
    SET @floor = SCOPE_IDENTITY();
END;
INSERT dbo.Rooms (FloorID, RoomNumber, RoomTypeID)
SELECT @floor, n, 1 FROM (VALUES ('201'),('202'),('203'),('204'),('205'),('206')) v(n)
WHERE NOT EXISTS (SELECT 1 FROM dbo.Rooms r WHERE r.FloorID = @floor AND r.RoomNumber = v.n);
INSERT dbo.Beds (RoomID, BedNumber)
SELECT r.RoomID, 'B1' FROM dbo.Rooms r
WHERE r.FloorID = @floor AND NOT EXISTS (SELECT 1 FROM dbo.Beds b WHERE b.RoomID = r.RoomID);

-- Residents: code, name, birth, gender, family, room, checked in N days ago, stay months
DECLARE @e TABLE (Code char(2), FullName nvarchar(150), Dob date, Gender nvarchar(30), FamilyID int, Room nvarchar(20),
                  DaysIn int, History nvarchar(400), Allergies nvarchar(200), ElderlyID int NULL, RequestID int NULL,
                  ResidencyID int NULL);
INSERT @e (Code, FullName, Dob, Gender, FamilyID, Room, DaysIn, History, Allergies) VALUES
 ('E1', N'Nguyễn Văn An',   '1948-03-12', N'Nam', @fam1, '201', 0,  N'Tăng huyết áp', N'Không'),
 ('E2', N'Lê Thị Bình',     '1944-07-21', N'Nữ',  @fam2, '202', 35, N'Đái tháo đường type 2', N'Penicillin'),
 ('E3', N'Phạm Văn Cường',  '1941-11-02', N'Nam', @fam1, '203', 60, N'Suy tim độ II, tăng huyết áp', N'Không'),
 ('E4', N'Hoàng Thị Dung',  '1951-01-30', N'Nữ',  @fam2, '204', 40, N'Thoái hóa khớp gối', N'Hải sản');

DECLARE @code char(2), @id int, @req int, @res int, @bed int, @start datetime, @family int, @room nvarchar(20), @days int;
DECLARE c CURSOR LOCAL FAST_FORWARD FOR SELECT Code, FamilyID, Room, DaysIn FROM @e;
OPEN c;
FETCH NEXT FROM c INTO @code, @family, @room, @days;
WHILE @@FETCH_STATUS = 0
BEGIN
    SET @start = DATEADD(HOUR, 7, DATEADD(DAY, -@days, @t));
    SET @bed = (SELECT b.BedID FROM dbo.Beds b JOIN dbo.Rooms r ON r.RoomID = b.RoomID WHERE r.FloorID = @floor AND r.RoomNumber = @room);

    INSERT dbo.ElderlyProfiles (FullName, DateOfBirth, Gender, Address, MedicalHistory, Allergies, Status)
    SELECT FullName, Dob, Gender, N'Hà Nội', History, Allergies, 'ACTIVE' FROM @e WHERE Code = @code;
    SET @id = SCOPE_IDENTITY();

    INSERT dbo.FamilyRelationships (FamilyUserID, ElderlyID, RelationshipType, IsPrimaryContact, VerificationStatus, VerifiedBy, VerifiedAt)
    VALUES (@family, @id, N'Con', 1, 'VERIFIED', @reception, SYSUTCDATETIME());

    INSERT dbo.AdmissionRequests (ElderlyID, FamilyUserID, ReviewedBy, RequestDate, ExpectedAdmissionDate, CareRequirements,
        Status, ReviewedAt, RoomTypeID, ExpectedEndDate, RegisteredBy, RequestType, RequestedBedID)
    VALUES (@id, @family, @manager, DATEADD(DAY, -7, @start), CAST(@start AS date), N'Theo dõi sức khỏe định kỳ',
        'ADMITTED', DATEADD(DAY, -5, @start), 1, DATEADD(MONTH, 6, CAST(@start AS date)), @family, 'ADMISSION', @bed);
    SET @req = SCOPE_IDENTITY();

    UPDATE dbo.Beds SET Status = 'OCCUPIED' WHERE BedID = @bed;
    INSERT dbo.ResidencyRecords (ElderlyID, RequestID, BedID, AssignedBy, StartDate, PlannedEndDate, Status, CheckedInAt)
    VALUES (@id, @req, @bed, @reception, @start, DATEADD(MONTH, 6, CAST(@start AS date)), 'ACTIVE', @start);
    SET @res = SCOPE_IDENTITY();

    INSERT dbo.Contracts (RequestID, CreatedBy, ContractCode, StartDate, EndDate, RoomFee, CareFee, Terms, Status,
        ResidencyID, ConfirmedAt, ApprovedBy, ApprovedAt)
    VALUES (@req, @reception, 'HD-2026-' + @code, CAST(@start AS date), DATEADD(MONTH, 6, CAST(@start AS date)),
        8000000, 0, N'Lưu trú dài hạn, chăm sóc theo kế hoạch hằng tháng.', 'CONFIRMED', @res, @start, @manager, SYSUTCDATETIME());

    UPDATE @e SET ElderlyID = @id, RequestID = @req, ResidencyID = @res WHERE Code = @code;
    FETCH NEXT FROM c INTO @code, @family, @room, @days;
END;
CLOSE c; DEALLOCATE c;

DECLARE @E1 int = (SELECT ElderlyID FROM @e WHERE Code = 'E1');
DECLARE @E2 int = (SELECT ElderlyID FROM @e WHERE Code = 'E2');
DECLARE @E3 int = (SELECT ElderlyID FROM @e WHERE Code = 'E3');
DECLARE @E4 int = (SELECT ElderlyID FROM @e WHERE Code = 'E4');

-- Examinations
INSERT dbo.MedicalRecords (ElderlyID, DoctorID, ScheduledAt, ExaminationDate, ExaminationType, Status, Symptoms, Diagnosis, TreatmentPlan, CareRecommendation) VALUES
 -- E1: checked in today, initial exam waiting for doctor1 this afternoon
 (@E1, @doc1, DATEADD(HOUR, 15, @t), NULL, 'INITIAL', 'SCHEDULED', NULL, NULL, NULL, NULL),
 -- E2: initial done, periodic due today for doctor2
 (@E2, @doc1, DATEADD(HOUR, 9, DATEADD(DAY, -34, @t)), DATEADD(HOUR, 9, DATEADD(DAY, -34, @t)), 'INITIAL', 'COMPLETED',
     N'Mệt mỏi, khát nước', N'Đái tháo đường type 2 kiểm soát chưa tốt', N'Duy trì Metformin, theo dõi đường huyết',
     N'Ăn kiêng ít đường, đo đường huyết mỗi sáng, đi bộ nhẹ 20 phút/ngày'),
 (@E2, @doc2, DATEADD(HOUR, 9, @t), NULL, 'PERIODIC', 'SCHEDULED', NULL, NULL, NULL, NULL),
 -- E3: initial done, periodic was yesterday and nobody examined (should become MISSED)
 (@E3, @doc1, DATEADD(HOUR, 9, DATEADD(DAY, -59, @t)), DATEADD(HOUR, 9, DATEADD(DAY, -59, @t)), 'INITIAL', 'COMPLETED',
     N'Khó thở khi gắng sức, phù nhẹ hai chân', N'Suy tim độ II', N'Lợi tiểu, hạn chế muối',
     N'Hạn chế muối dưới 5g/ngày, đo huyết áp 2 lần/ngày, cân nặng mỗi sáng'),
 (@E3, @doc1, DATEADD(HOUR, 9, DATEADD(DAY, -1, @t)), NULL, 'PERIODIC', 'SCHEDULED', NULL, NULL, NULL, NULL),
 -- E4: last periodic 28 days ago, no next schedule (due in 2 days with MONTHLY cycle)
 (@E4, @doc2, DATEADD(HOUR, 9, DATEADD(DAY, -39, @t)), DATEADD(HOUR, 9, DATEADD(DAY, -39, @t)), 'INITIAL', 'COMPLETED',
     N'Đau khớp gối khi đi lại', N'Thoái hóa khớp gối hai bên', N'Giảm đau khi cần, vật lý trị liệu',
     N'Tập vật lý trị liệu 3 buổi/tuần, hỗ trợ khi đi cầu thang'),
 (@E4, @doc2, DATEADD(HOUR, 9, DATEADD(DAY, -28, @t)), DATEADD(HOUR, 9, DATEADD(DAY, -28, @t)), 'PERIODIC', 'COMPLETED',
     N'Đau khớp giảm', N'Thoái hóa khớp gối ổn định', N'Tiếp tục vật lý trị liệu',
     N'Duy trì lịch tập, theo dõi đau khớp');

-- Health indicators (last 24h for current exams). E3 has abnormal values.
INSERT dbo.HealthRecords (ElderlyID, ImportedBy, HeartRate, SystolicBP, DiastolicBP, SpO2, Temperature, BloodGlucose, MeasuredAt, ImportedAt, SourceFileName) VALUES
 (@E1, @nurse, 76, 138, 86, 97, 36.6, 110, DATEADD(HOUR, 8,  @t), @now, 'seed-exam-demo.csv'),
 (@E1, @nurse, 80, 142, 88, 96, 36.8, NULL, DATEADD(HOUR, 11, @t), @now, 'seed-exam-demo.csv'),
 (@E2, @nurse, 72, 128, 80, 98, 36.5, 168, DATEADD(HOUR, 6,  @t), @now, 'seed-exam-demo.csv'),
 (@E2, @nurse, 74, 130, 82, 97, 36.7, 182, DATEADD(HOUR, 20, DATEADD(DAY, -1, @t)), @now, 'seed-exam-demo.csv'),
 (@E3, @nurse, 118, 185, 112, 90, 37.2, 120, DATEADD(HOUR, 7,  @t), @now, 'seed-exam-demo.csv'),
 (@E3, @nurse, 124, 178, 104, 91, 38.1, 115, DATEADD(HOUR, 19, DATEADD(DAY, -1, @t)), @now, 'seed-exam-demo.csv'),
 (@E4, @nurse, 70, 124, 78, 98, 36.4, 98,  DATEADD(HOUR, 7,  @t), @now, 'seed-exam-demo.csv');

COMMIT TRANSACTION;
PRINT 'Seeded exam demo data.';
SELECT e.Code, e.ElderlyID, e.FullName FROM @e e ORDER BY e.Code;

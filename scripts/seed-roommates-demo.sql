-- Dữ liệu mẫu cư dân đang ở tại một số phòng nhiều giường (Tòa B) kèm bệnh án để test đối chiếu khi đổi phòng.
SET NOCOUNT ON;
GO

DECLARE @FamId INT = (SELECT TOP (1) u.UserID FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID = u.RoleID WHERE r.RoleName = N'Family' AND u.Status = N'ACTIVE' ORDER BY u.UserID);
DECLARE @StaffId INT = (SELECT TOP (1) u.UserID FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID = u.RoleID WHERE r.RoleName = N'Staff' AND u.Status = N'ACTIVE' ORDER BY u.UserID);
DECLARE @MgrId INT = COALESCE((SELECT TOP (1) u.UserID FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID = u.RoleID WHERE r.RoleName = N'Manager' AND u.Status = N'ACTIVE' ORDER BY u.UserID), @StaffId);

DECLARE @Demo TABLE (
    CitizenId NVARCHAR(20),
    FullName NVARCHAR(150),
    Birth DATE,
    Gender NVARCHAR(30),
    History NVARCHAR(MAX),
    Allergies NVARCHAR(MAX),
    CareReq NVARCHAR(MAX),
    Building NVARCHAR(50),
    RoomNum NVARCHAR(20),
    BedNum NVARCHAR(20)
);

INSERT INTO @Demo (CitizenId, FullName, Birth, Gender, History, Allergies, CareReq, Building, RoomNum, BedNum) VALUES
(N'079147000101', N'Trần Thị Mai',    '1947-04-12', N'Nữ',  N'Tăng huyết áp độ 2, thoái hóa khớp gối',       N'Dị ứng phấn hoa và kháng sinh Penicillin', N'Cần phòng yên tĩnh tầng thấp, hỗ trợ đi lại buổi sáng', N'Tòa B', N'B101', N'G1'),
(N'079144000107', N'Nguyễn Văn Hùng', '1944-08-25', N'Nam', N'Đái tháo đường type 2, rối loạn tiền đình',   N'Không dị ứng thuốc, kiêng đường ngọt',     N'Kiểm tra đường huyết trước bữa ăn, hạn chế đèn gắt ban đêm', N'Tòa B', N'B107', N'G1'),
(N'079150000201', N'Phạm Thị Hòa',    '1950-01-18', N'Nữ',  N'Hen phế quản nhẹ, mất ngủ mạn tính',          N'Dị ứng khói bụi và mùi nước hoa nồng',     N'Tránh gió lùa trực tiếp, không gian yên tĩnh về đêm',       N'Tòa B', N'B201', N'G1'),
(N'079142000203', N'Đỗ Thị Kim Chi',  '1942-11-03', N'Nữ',  N'Suy tim độ I, loãng xương',                   N'Dị ứng hải sản (tôm, cua) và dầu gió mạnh', N'Theo dõi nhịp tim hằng ngày, ăn chế độ ít muối',             N'Tòa B', N'B203', N'G1'),
(N'079146000204', N'Lê Minh Tuấn',    '1946-06-15', N'Nam', N'Phục hồi sau tai biến mạch máu não nhẹ',      N'Không dị ứng',                                N'Tập vật lý trị liệu buổi sáng, hỗ trợ di chuyển nhẹ',        N'Tòa B', N'B204', N'G1');

DECLARE @cccd NVARCHAR(20), @name NVARCHAR(150), @birth DATE, @gender NVARCHAR(30),
        @hist NVARCHAR(MAX), @allergy NVARCHAR(MAX), @care NVARCHAR(MAX),
        @bld NVARCHAR(50), @rnum NVARCHAR(20), @bnum NVARCHAR(20),
        @bedId INT, @rtId INT, @price DECIMAL(14,2),
        @elderlyId INT, @reqId INT, @resId INT,
        @today DATE = CONVERT(DATE, GETDATE()),
        @endDate DATE = DATEADD(MONTH, 6, CONVERT(DATE, GETDATE()));

DECLARE curDemo CURSOR LOCAL FAST_FORWARD FOR
    SELECT CitizenId, FullName, Birth, Gender, History, Allergies, CareReq, Building, RoomNum, BedNum FROM @Demo;
OPEN curDemo;
FETCH NEXT FROM curDemo INTO @cccd, @name, @birth, @gender, @hist, @allergy, @care, @bld, @rnum, @bnum;
WHILE @@FETCH_STATUS = 0
BEGIN
    SELECT TOP (1) @bedId = b.BedID, @rtId = r.RoomTypeID, @price = t.MonthlyPrice
    FROM dbo.Beds b
    JOIN dbo.Rooms r ON r.RoomID = b.RoomID
    JOIN dbo.FacilityLocations l ON l.FloorID = r.FloorID
    JOIN dbo.RoomTypes t ON t.RoomTypeID = r.RoomTypeID
    WHERE l.BuildingName = @bld AND r.RoomNumber = @rnum AND b.BedNumber = @bnum
      AND b.Status = N'AVAILABLE'
      AND NOT EXISTS (SELECT 1 FROM dbo.ResidencyRecords rr WHERE rr.BedID = b.BedID AND rr.Status IN (N'RESERVED', N'ACTIVE', N'OCCUPIED'));

    IF @bedId IS NOT NULL AND @FamId IS NOT NULL AND @StaffId IS NOT NULL
       AND NOT EXISTS (SELECT 1 FROM dbo.ElderlyProfiles WHERE CitizenId = @cccd)
    BEGIN
        INSERT INTO dbo.ElderlyProfiles (FullName, CitizenId, DateOfBirth, Gender, Address, MedicalHistory, Allergies, Status)
        VALUES (@name, @cccd, @birth, @gender, N'TP. Hồ Chí Minh', @hist, @allergy, N'ACTIVE');
        SET @elderlyId = SCOPE_IDENTITY();

        INSERT INTO dbo.FamilyRelationships (FamilyUserID, ElderlyID, RelationshipType, IsPrimaryContact, VerificationStatus, VerifiedBy, VerifiedAt)
        VALUES (@FamId, @elderlyId, N'Con ruột', 1, N'VERIFIED', @StaffId, GETDATE());

        INSERT INTO dbo.AdmissionRequests (ElderlyID, FamilyUserID, ReviewedBy, ExpectedAdmissionDate, CareRequirements,
            Status, ReviewNote, ReviewedAt, RoomTypeID, ExpectedEndDate, RegisteredBy, RequestType, RequestedBedID)
        VALUES (@elderlyId, @FamId, @MgrId, DATEADD(DAY, -10, @today), @care,
            N'ADMITTED', N'Hồ sơ lưu trú đang hoạt động', DATEADD(DAY, -10, GETDATE()), @rtId, @endDate, @FamId, N'ADMISSION', @bedId);
        SET @reqId = SCOPE_IDENTITY();

        INSERT INTO dbo.ResidencyRecords (ElderlyID, RequestID, BedID, AssignedBy, StartDate, PlannedEndDate, Status, CheckedInAt)
        VALUES (@elderlyId, @reqId, @bedId, @StaffId, DATEADD(DAY, -10, GETDATE()), @endDate, N'ACTIVE', DATEADD(DAY, -10, GETDATE()));
        SET @resId = SCOPE_IDENTITY();

        INSERT INTO dbo.Contracts (RequestID, CreatedBy, ContractCode, StartDate, EndDate, RoomFee, CareFee,
            Terms, Status, ResidencyID, ConfirmedAt, ApprovedBy, ApprovedAt)
        VALUES (@reqId, @StaffId, CONCAT(N'EC-DEMO-', @cccd), DATEADD(DAY, -10, @today), @endDate, @price, 0,
            N'Hợp đồng lưu trú mẫu để đối chiếu bệnh án cùng phòng.', N'CONFIRMED', @resId, DATEADD(DAY, -10, GETDATE()), @MgrId, DATEADD(DAY, -10, GETDATE()));

        UPDATE dbo.Beds SET Status = N'OCCUPIED' WHERE BedID = @bedId;
    END;

    SET @bedId = NULL;
    FETCH NEXT FROM curDemo INTO @cccd, @name, @birth, @gender, @hist, @allergy, @care, @bld, @rnum, @bnum;
END;
CLOSE curDemo;
DEALLOCATE curDemo;
GO

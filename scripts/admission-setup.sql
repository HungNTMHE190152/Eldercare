-- Script gộp toàn bộ thay đổi DB cho luồng Tiếp nhận (Admission) và Thanh toán SePay.
-- Chỉ thêm cột và dữ liệu trên 29 bảng gốc (không tạo thêm bảng mới), chạy lặp lại an toàn.

SET NOCOUNT ON;
GO

-- 1. Thêm cột chi tiết cổng SePay vào bảng Payments và gỡ bảng log cũ (nếu từng chạy bản trước)
IF COL_LENGTH(N'dbo.Payments', N'GatewayName') IS NULL
    ALTER TABLE dbo.Payments ADD GatewayName NVARCHAR(100) NULL;

IF COL_LENGTH(N'dbo.Payments', N'GatewayNote') IS NULL
    ALTER TABLE dbo.Payments ADD GatewayNote NVARCHAR(500) NULL;

IF OBJECT_ID(N'dbo.SepayWebhookLogs', N'U') IS NOT NULL
    DROP TABLE dbo.SepayWebhookLogs;
GO

-- 2. Thêm cột CCCD 12 số cho tài khoản, người cao tuổi và đại diện gia đình
IF COL_LENGTH(N'dbo.Users', N'CitizenId') IS NULL
    ALTER TABLE dbo.Users ADD CitizenId NVARCHAR(20) NULL;

IF COL_LENGTH(N'dbo.ElderlyProfiles', N'CitizenId') IS NULL
    ALTER TABLE dbo.ElderlyProfiles ADD CitizenId NVARCHAR(20) NULL;

IF COL_LENGTH(N'dbo.FamilyRelationships', N'FamilyCitizenId') IS NULL
    ALTER TABLE dbo.FamilyRelationships ADD FamilyCitizenId NVARCHAR(20) NULL;
GO

-- 3. Liên kết đề xuất ở chung phòng giữa các hồ sơ cùng gia đình (vd: 2 ông bà)
IF COL_LENGTH(N'dbo.AdmissionRequests', N'CompanionRequestID') IS NULL
    ALTER TABLE dbo.AdmissionRequests
        ADD CompanionRequestID INT NULL REFERENCES dbo.AdmissionRequests(RequestID);
GO

-- 4. Chuẩn hóa 9 loại phòng (Tiêu chuẩn 1-4, Cao cấp 1-3, Hạng sang 1-2) và mô tả hiển thị
IF COL_LENGTH(N'dbo.RoomTypes', N'DisplayName') IS NULL
    ALTER TABLE dbo.RoomTypes ADD DisplayName NVARCHAR(100) NULL;

IF COL_LENGTH(N'dbo.RoomTypes', N'SuggestedBeds') IS NULL
    ALTER TABLE dbo.RoomTypes ADD SuggestedBeds NVARCHAR(20) NULL;

IF COL_LENGTH(N'dbo.RoomTypes', N'Description') IS NULL
    ALTER TABLE dbo.RoomTypes ADD Description NVARCHAR(500) NULL;
GO

UPDATE dbo.RoomTypes
SET Capacity = 1, MonthlyPrice = 8000000, DisplayName = N'Phòng tiêu chuẩn · Đơn (1 giường)', SuggestedBeds = N'1',
    Description = N'Phòng 1 giường riêng tư, tiện nghi cơ bản đầy đủ'
WHERE RoomType = N'SINGLE' AND Quality = N'STANDARD';

UPDATE dbo.RoomTypes
SET Capacity = 2, MonthlyPrice = 6500000, DisplayName = N'Phòng tiêu chuẩn · Đôi (2 giường)', SuggestedBeds = N'2',
    Description = N'Phòng 2 giường thoáng mát, phù hợp 2 người hoặc vợ chồng'
WHERE RoomType = N'DOUBLE' AND Quality = N'STANDARD';

IF EXISTS (SELECT 1 FROM dbo.RoomTypes WHERE RoomType = N'STANDARD' AND Quality = N'STANDARD')
   AND NOT EXISTS (SELECT 1 FROM dbo.RoomTypes WHERE RoomType = N'QUAD' AND Quality = N'STANDARD')
    UPDATE dbo.RoomTypes
    SET RoomType = N'QUAD', Quality = N'STANDARD', Capacity = 4, MonthlyPrice = 4500000,
        DisplayName = N'Phòng tiêu chuẩn · Phòng 4 giường', SuggestedBeds = N'4',
        Description = N'Phòng ghép 4 giường, tiện nghi cơ bản, chi phí tiết kiệm nhất'
    WHERE RoomType = N'STANDARD' AND Quality = N'STANDARD';

IF EXISTS (SELECT 1 FROM dbo.RoomTypes WHERE RoomType = N'SINGLE' AND Quality = N'PREMIUM')
   AND NOT EXISTS (SELECT 1 FROM dbo.RoomTypes WHERE RoomType = N'SINGLE' AND Quality = N'DELUXE')
    UPDATE dbo.RoomTypes
    SET Quality = N'DELUXE', Capacity = 1, MonthlyPrice = 12000000,
        DisplayName = N'Phòng cao cấp · Đơn (1 giường)', SuggestedBeds = N'1',
        Description = N'Phòng đơn không gian rộng, nội thất và tiện nghi nâng cao'
    WHERE RoomType = N'SINGLE' AND Quality = N'PREMIUM';

IF EXISTS (SELECT 1 FROM dbo.RoomTypes WHERE RoomType = N'DOUBLE' AND Quality = N'PREMIUM')
   AND NOT EXISTS (SELECT 1 FROM dbo.RoomTypes WHERE RoomType = N'DOUBLE' AND Quality = N'DELUXE')
    UPDATE dbo.RoomTypes
    SET Quality = N'DELUXE', Capacity = 2, MonthlyPrice = 9000000,
        DisplayName = N'Phòng cao cấp · Đôi (2 giường)', SuggestedBeds = N'2',
        Description = N'Phòng đôi rộng rãi, tiện nghi tốt, phù hợp ở ghép 2 người'
    WHERE RoomType = N'DOUBLE' AND Quality = N'PREMIUM';

IF EXISTS (SELECT 1 FROM dbo.RoomTypes WHERE RoomType = N'DELUXE' AND Quality = N'DELUXE')
   AND NOT EXISTS (SELECT 1 FROM dbo.RoomTypes WHERE RoomType = N'TRIPLE' AND Quality = N'DELUXE')
    UPDATE dbo.RoomTypes
    SET RoomType = N'TRIPLE', Quality = N'DELUXE', Capacity = 3, MonthlyPrice = 7500000,
        DisplayName = N'Phòng cao cấp · Phòng 3 giường', SuggestedBeds = N'3',
        Description = N'Phòng 3 giường rộng rãi, thoáng khí, tiện nghi nâng cao'
    WHERE RoomType = N'DELUXE' AND Quality = N'DELUXE';

IF EXISTS (SELECT 1 FROM dbo.RoomTypes WHERE RoomType = N'LUXURY' AND Quality = N'LUXURY')
   AND NOT EXISTS (SELECT 1 FROM dbo.RoomTypes WHERE RoomType = N'DOUBLE' AND Quality = N'LUXURY')
    UPDATE dbo.RoomTypes
    SET RoomType = N'DOUBLE', Quality = N'LUXURY', Capacity = 2, MonthlyPrice = 14000000,
        DisplayName = N'Phòng hạng sang · Đôi (2 giường)', SuggestedBeds = N'2',
        Description = N'Phòng đôi riêng tư cao cấp, lý tưởng cho vợ chồng hoặc người thân ở cùng'
    WHERE RoomType = N'LUXURY' AND Quality = N'LUXURY';

IF NOT EXISTS (SELECT 1 FROM dbo.RoomTypes WHERE RoomType = N'SINGLE' AND Quality = N'STANDARD')
    INSERT INTO dbo.RoomTypes (RoomType, Quality, Capacity, MonthlyPrice, DisplayName, SuggestedBeds, Description)
    VALUES (N'SINGLE', N'STANDARD', 1, 8000000, N'Phòng tiêu chuẩn · Đơn (1 giường)', N'1', N'Phòng 1 giường riêng tư, tiện nghi cơ bản đầy đủ');

IF NOT EXISTS (SELECT 1 FROM dbo.RoomTypes WHERE RoomType = N'DOUBLE' AND Quality = N'STANDARD')
    INSERT INTO dbo.RoomTypes (RoomType, Quality, Capacity, MonthlyPrice, DisplayName, SuggestedBeds, Description)
    VALUES (N'DOUBLE', N'STANDARD', 2, 6500000, N'Phòng tiêu chuẩn · Đôi (2 giường)', N'2', N'Phòng 2 giường thoáng mát, phù hợp 2 người hoặc vợ chồng');

IF NOT EXISTS (SELECT 1 FROM dbo.RoomTypes WHERE RoomType = N'TRIPLE' AND Quality = N'STANDARD')
    INSERT INTO dbo.RoomTypes (RoomType, Quality, Capacity, MonthlyPrice, DisplayName, SuggestedBeds, Description)
    VALUES (N'TRIPLE', N'STANDARD', 3, 5500000, N'Phòng tiêu chuẩn · Phòng 3 giường', N'3', N'Phòng 3 giường gọn gàng, tiện nghi cơ bản, chi phí cân đối');

IF NOT EXISTS (SELECT 1 FROM dbo.RoomTypes WHERE RoomType = N'QUAD' AND Quality = N'STANDARD')
    INSERT INTO dbo.RoomTypes (RoomType, Quality, Capacity, MonthlyPrice, DisplayName, SuggestedBeds, Description)
    VALUES (N'QUAD', N'STANDARD', 4, 4500000, N'Phòng tiêu chuẩn · Phòng 4 giường', N'4', N'Phòng ghép 4 giường, tiện nghi cơ bản, chi phí tiết kiệm nhất');

IF NOT EXISTS (SELECT 1 FROM dbo.RoomTypes WHERE RoomType = N'SINGLE' AND Quality = N'DELUXE')
    INSERT INTO dbo.RoomTypes (RoomType, Quality, Capacity, MonthlyPrice, DisplayName, SuggestedBeds, Description)
    VALUES (N'SINGLE', N'DELUXE', 1, 12000000, N'Phòng cao cấp · Đơn (1 giường)', N'1', N'Phòng đơn không gian rộng, nội thất và tiện nghi nâng cao');

IF NOT EXISTS (SELECT 1 FROM dbo.RoomTypes WHERE RoomType = N'DOUBLE' AND Quality = N'DELUXE')
    INSERT INTO dbo.RoomTypes (RoomType, Quality, Capacity, MonthlyPrice, DisplayName, SuggestedBeds, Description)
    VALUES (N'DOUBLE', N'DELUXE', 2, 9000000, N'Phòng cao cấp · Đôi (2 giường)', N'2', N'Phòng đôi rộng rãi, tiện nghi tốt, phù hợp ở ghép 2 người');

IF NOT EXISTS (SELECT 1 FROM dbo.RoomTypes WHERE RoomType = N'TRIPLE' AND Quality = N'DELUXE')
    INSERT INTO dbo.RoomTypes (RoomType, Quality, Capacity, MonthlyPrice, DisplayName, SuggestedBeds, Description)
    VALUES (N'TRIPLE', N'DELUXE', 3, 7500000, N'Phòng cao cấp · Phòng 3 giường', N'3', N'Phòng 3 giường rộng rãi, thoáng khí, tiện nghi nâng cao');

IF NOT EXISTS (SELECT 1 FROM dbo.RoomTypes WHERE RoomType = N'SINGLE' AND Quality = N'LUXURY')
    INSERT INTO dbo.RoomTypes (RoomType, Quality, Capacity, MonthlyPrice, DisplayName, SuggestedBeds, Description)
    VALUES (N'SINGLE', N'LUXURY', 1, 18000000, N'Phòng hạng sang · Đơn (1 giường)', N'1', N'Phòng đơn biệt lập, không gian sang trọng và tiện nghi cao cấp nhất');

IF NOT EXISTS (SELECT 1 FROM dbo.RoomTypes WHERE RoomType = N'DOUBLE' AND Quality = N'LUXURY')
    INSERT INTO dbo.RoomTypes (RoomType, Quality, Capacity, MonthlyPrice, DisplayName, SuggestedBeds, Description)
    VALUES (N'DOUBLE', N'LUXURY', 2, 14000000, N'Phòng hạng sang · Đôi (2 giường)', N'2', N'Phòng đôi riêng tư cao cấp, lý tưởng cho vợ chồng hoặc người thân ở cùng');
GO

-- 5. Khởi tạo phòng và giường cố định ở Tòa B (Tầng 1: Tiêu chuẩn, Tầng 2: Cao cấp, Tầng 3: Hạng sang)
DECLARE @B1 INT, @B2 INT, @B3 INT;

IF NOT EXISTS (SELECT 1 FROM dbo.FacilityLocations WHERE BuildingName = N'Tòa B' AND FloorNumber = 1)
    INSERT INTO dbo.FacilityLocations (BuildingName, FloorNumber, Status) VALUES (N'Tòa B', 1, N'ACTIVE');
IF NOT EXISTS (SELECT 1 FROM dbo.FacilityLocations WHERE BuildingName = N'Tòa B' AND FloorNumber = 2)
    INSERT INTO dbo.FacilityLocations (BuildingName, FloorNumber, Status) VALUES (N'Tòa B', 2, N'ACTIVE');
IF NOT EXISTS (SELECT 1 FROM dbo.FacilityLocations WHERE BuildingName = N'Tòa B' AND FloorNumber = 3)
    INSERT INTO dbo.FacilityLocations (BuildingName, FloorNumber, Status) VALUES (N'Tòa B', 3, N'ACTIVE');

SELECT @B1 = FloorID FROM dbo.FacilityLocations WHERE BuildingName = N'Tòa B' AND FloorNumber = 1;
SELECT @B2 = FloorID FROM dbo.FacilityLocations WHERE BuildingName = N'Tòa B' AND FloorNumber = 2;
SELECT @B3 = FloorID FROM dbo.FacilityLocations WHERE BuildingName = N'Tòa B' AND FloorNumber = 3;

DECLARE @SeedRooms TABLE (FloorId INT, RoomNumber NVARCHAR(20), RoomType NVARCHAR(30), Quality NVARCHAR(30), Beds INT);
INSERT INTO @SeedRooms (FloorId, RoomNumber, RoomType, Quality, Beds) VALUES
    (@B1, N'B101', N'QUAD',   N'STANDARD', 4),
    (@B1, N'B104', N'QUAD',   N'STANDARD', 4),
    (@B1, N'B105', N'TRIPLE', N'STANDARD', 3),
    (@B1, N'B106', N'TRIPLE', N'STANDARD', 3),
    (@B1, N'B107', N'DOUBLE', N'STANDARD', 2),
    (@B1, N'B108', N'DOUBLE', N'STANDARD', 2),
    (@B1, N'B109', N'DOUBLE', N'STANDARD', 2),
    (@B1, N'B110', N'SINGLE', N'STANDARD', 1),
    (@B1, N'B111', N'SINGLE', N'STANDARD', 1),
    (@B2, N'B201', N'TRIPLE', N'DELUXE',   3),
    (@B2, N'B202', N'TRIPLE', N'DELUXE',   3),
    (@B2, N'B203', N'DOUBLE', N'DELUXE',   2),
    (@B2, N'B204', N'DOUBLE', N'DELUXE',   2),
    (@B2, N'B205', N'DOUBLE', N'DELUXE',   2),
    (@B2, N'B206', N'SINGLE', N'DELUXE',   1),
    (@B2, N'B207', N'SINGLE', N'DELUXE',   1),
    (@B3, N'B301', N'DOUBLE', N'LUXURY',   2),
    (@B3, N'B302', N'DOUBLE', N'LUXURY',   2),
    (@B3, N'B303', N'SINGLE', N'LUXURY',   1),
    (@B3, N'B304', N'SINGLE', N'LUXURY',   1);

DECLARE @f INT, @rn NVARCHAR(20), @rt NVARCHAR(30), @q NVARCHAR(30), @cnt INT, @rtId INT, @roomId INT, @i INT, @bn NVARCHAR(20);
DECLARE cur CURSOR LOCAL FAST_FORWARD FOR SELECT FloorId, RoomNumber, RoomType, Quality, Beds FROM @SeedRooms;
OPEN cur;
FETCH NEXT FROM cur INTO @f, @rn, @rt, @q, @cnt;
WHILE @@FETCH_STATUS = 0
BEGIN
    SET @rtId = (SELECT RoomTypeID FROM dbo.RoomTypes WHERE RoomType = @rt AND Quality = @q);
    SET @roomId = (SELECT RoomID FROM dbo.Rooms WHERE FloorID = @f AND RoomNumber = @rn);
    IF @roomId IS NULL
    BEGIN
        INSERT INTO dbo.Rooms (FloorID, RoomNumber, RoomTypeID, Status) VALUES (@f, @rn, @rtId, N'AVAILABLE');
        SET @roomId = SCOPE_IDENTITY();
    END;
    SET @i = 1;
    WHILE @i <= @cnt
    BEGIN
        SET @bn = CONCAT(N'G', @i);
        IF NOT EXISTS (SELECT 1 FROM dbo.Beds WHERE RoomID = @roomId AND BedNumber = @bn)
            INSERT INTO dbo.Beds (RoomID, BedNumber) VALUES (@roomId, @bn);
        SET @i = @i + 1;
    END;
    FETCH NEXT FROM cur INTO @f, @rn, @rt, @q, @cnt;
END;
CLOSE cur;
DEALLOCATE cur;
GO

-- 6. Cập nhật mô tả 4 dịch vụ gốc và thêm 4 dịch vụ trải nghiệm/tiện ích kèm theo
UPDATE dbo.Services
SET Description = N'Hỗ trợ ăn uống, vệ sinh cá nhân và sinh hoạt mỗi ngày'
WHERE ServiceName IN (N'Basic Daily Care', N'Hỗ trợ sinh hoạt hằng ngày')
  AND (Description IS NULL OR LTRIM(RTRIM(Description)) = N'');

UPDATE dbo.Services
SET Description = N'Theo dõi sinh hiệu, cấp phát thuốc và điều dưỡng chuyên sâu'
WHERE ServiceName IN (N'Nursing Care', N'Chăm sóc điều dưỡng')
  AND (Description IS NULL OR LTRIM(RTRIM(Description)) = N'');

UPDATE dbo.Services
SET Description = N'Bài tập phục hồi vận động, xoa bóp và trị liệu định kỳ'
WHERE ServiceName IN (N'Physical Rehabilitation', N'Hỗ trợ phục hồi thể chất')
  AND (Description IS NULL OR LTRIM(RTRIM(Description)) = N'');

UPDATE dbo.Services
SET Description = N'Thực đơn riêng theo bệnh lý (tiểu đường, tim mạch, ít muối)'
WHERE ServiceName IN (N'Special Nutrition', N'Dinh dưỡng theo nhu cầu')
  AND (Description IS NULL OR LTRIM(RTRIM(Description)) = N'');

IF NOT EXISTS (SELECT 1 FROM dbo.Services WHERE ServiceName = N'Guided Excursions & Travel')
    INSERT INTO dbo.Services (ServiceName, MonthlyPrice, Description, IsActive)
    VALUES (N'Guided Excursions & Travel', 1200000, N'Tham quan ngoại khóa, du lịch nhẹ có điều dưỡng và xe đưa đón đi cùng', 1);

IF NOT EXISTS (SELECT 1 FROM dbo.Services WHERE ServiceName = N'Wellness & Therapeutic Spa')
    INSERT INTO dbo.Services (ServiceName, MonthlyPrice, Description, IsActive)
    VALUES (N'Wellness & Therapeutic Spa', 900000, N'Ngâm chân thảo dược, massage bấm huyệt và chăm sóc thư giãn hằng tuần', 1);

IF NOT EXISTS (SELECT 1 FROM dbo.Services WHERE ServiceName = N'Hospital Escort & Transport')
    INSERT INTO dbo.Services (ServiceName, MonthlyPrice, Description, IsActive)
    VALUES (N'Hospital Escort & Transport', 800000, N'Đưa đón khám chuyên khoa tuyến trên có nhân viên đi kèm', 1);

IF NOT EXISTS (SELECT 1 FROM dbo.Services WHERE ServiceName = N'Social Clubs & Recreation')
    INSERT INTO dbo.Services (ServiceName, MonthlyPrice, Description, IsActive)
    VALUES (N'Social Clubs & Recreation', 500000, N'Dưỡng sinh, cờ tướng, âm nhạc, đọc sách và giao lưu văn nghệ', 1);
GO

-- 7. Thêm mã định danh riêng (BedCode) cho từng giường và chỉ mục duy nhất
IF COL_LENGTH(N'dbo.Beds', N'BedCode') IS NULL
    ALTER TABLE dbo.Beds ADD BedCode NVARCHAR(40) NULL;
GO

;WITH RawCodes AS (
    SELECT b.BedID,
           UPPER(CONCAT(
               CASE WHEN l.BuildingName LIKE N'%A%' THEN N'A'
                    WHEN l.BuildingName LIKE N'%B%' THEN N'B'
                    ELSE CONCAT(N'T', l.FloorNumber) END,
               N'-',
               REPLACE(r.RoomNumber, N' ', N''),
               N'-',
               REPLACE(b.BedNumber, N' ', N'')
           )) AS BaseCode
    FROM dbo.Beds b
    JOIN dbo.Rooms r ON r.RoomID = b.RoomID
    JOIN dbo.FacilityLocations l ON l.FloorID = r.FloorID
    WHERE b.Status <> N'INACTIVE'
      AND (b.BedCode IS NULL OR LTRIM(RTRIM(b.BedCode)) = N'')
),
RankedCodes AS (
    SELECT BedID, BaseCode,
           ROW_NUMBER() OVER (PARTITION BY BaseCode ORDER BY BedID) AS rn
    FROM RawCodes
)
UPDATE b
SET b.BedCode = LEFT(
    CASE WHEN rc.rn = 1 AND NOT EXISTS (SELECT 1 FROM dbo.Beds ex WHERE ex.BedCode = rc.BaseCode AND ex.Status <> N'INACTIVE')
         THEN rc.BaseCode
         ELSE CONCAT(rc.BaseCode, N'-', b.BedID) END,
    40)
FROM dbo.Beds b
JOIN RankedCodes rc ON rc.BedID = b.BedID;
GO

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'UQ_Beds_BedCode' AND object_id = OBJECT_ID(N'dbo.Beds'))
    CREATE UNIQUE INDEX UQ_Beds_BedCode ON dbo.Beds(BedCode)
    WHERE BedCode IS NOT NULL AND Status <> N'INACTIVE';
GO

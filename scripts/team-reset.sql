/*
 * Đưa database ElderCareDB_V3_Simple về cùng một bộ dữ liệu cho cả nhóm.
 * XÓA TOÀN BỘ dữ liệu trong mọi bảng dbo, rồi nạp lại:
 *   - danh mục: vai trò, loại phòng, dịch vụ, tầng, phòng, giường, cài đặt trung tâm;
 *   - 12 tài khoản demo @eldercare.demo (admin, manager, doctor1, doctor2, nurse, caregiver,
 *     reception, cashier, family, family2, family3, elderly);
 *   - cư dân của tài khoản elderly đang ở giường 27 (hồ sơ, hợp đồng, hóa đơn đã thanh toán).
 * Mật khẩu chung của mọi tài khoản demo: Eldercare@2026
 * Cần schema đã chạy đủ migration trong scripts/. Lỗi ở bất kỳ bước nào sẽ hoàn tác toàn bộ.
 *
 * sqlcmd -S tcp:127.0.0.1,1433 -E -C -b -f 65001 -d ElderCareDB_V3_Simple -i scripts/team-reset.sql
 */
SET NOCOUNT ON;
SET XACT_ABORT ON;
IF DB_NAME() <> N'ElderCareDB_V3_Simple' THROW 50000, N'Chạy script trên database ElderCareDB_V3_Simple.', 1;

BEGIN TRANSACTION;

DECLARE @sql nvarchar(max);
SELECT @sql = STRING_AGG(CAST(N'ALTER TABLE dbo.' + QUOTENAME(name) + N' NOCHECK CONSTRAINT ALL;' AS nvarchar(max)), CHAR(10))
FROM sys.tables WHERE schema_id = SCHEMA_ID(N'dbo');
EXEC sp_executesql @sql;
SELECT @sql = STRING_AGG(CAST(N'DELETE FROM dbo.' + QUOTENAME(name) + N';' AS nvarchar(max)), CHAR(10))
FROM sys.tables WHERE schema_id = SCHEMA_ID(N'dbo');
EXEC sp_executesql @sql;

DECLARE @Hash nvarchar(200) = N'pbkdf2-sha256$XYl8boleypN+DwYFZM6K3g==$z2jnyjbpbwIFA9l+VU7QAUZ9kh4H+pZkmyWg0/bbn34=';

-- Roles
SET IDENTITY_INSERT dbo.[Roles] ON;
INSERT INTO dbo.[Roles] ([RoleID],[RoleName]) VALUES (N'1',N'Administrator');
INSERT INTO dbo.[Roles] ([RoleID],[RoleName]) VALUES (N'2',N'Manager');
INSERT INTO dbo.[Roles] ([RoleID],[RoleName]) VALUES (N'3',N'Staff');
INSERT INTO dbo.[Roles] ([RoleID],[RoleName]) VALUES (N'4',N'Family');
INSERT INTO dbo.[Roles] ([RoleID],[RoleName]) VALUES (N'5',N'Doctor');
INSERT INTO dbo.[Roles] ([RoleID],[RoleName]) VALUES (N'6',N'Elderly');
SET IDENTITY_INSERT dbo.[Roles] OFF;

-- RoomTypes
SET IDENTITY_INSERT dbo.[RoomTypes] ON;
INSERT INTO dbo.[RoomTypes] ([RoomTypeID],[RoomType],[Quality],[Capacity],[MonthlyPrice],[DisplayName],[SuggestedBeds],[Description]) VALUES (N'1',N'SINGLE',N'STANDARD',N'1',N'8000000.00',N'Phòng tiêu chuẩn · Đơn (1 giường)',N'1',N'Phòng 1 giường riêng tư, tiện nghi cơ bản đầy đủ');
INSERT INTO dbo.[RoomTypes] ([RoomTypeID],[RoomType],[Quality],[Capacity],[MonthlyPrice],[DisplayName],[SuggestedBeds],[Description]) VALUES (N'2',N'SINGLE',N'DELUXE',N'1',N'12000000.00',N'Phòng cao cấp · Đơn (1 giường)',N'1',N'Phòng đơn không gian rộng, nội thất và tiện nghi nâng cao');
INSERT INTO dbo.[RoomTypes] ([RoomTypeID],[RoomType],[Quality],[Capacity],[MonthlyPrice],[DisplayName],[SuggestedBeds],[Description]) VALUES (N'3',N'DOUBLE',N'STANDARD',N'2',N'6500000.00',N'Phòng tiêu chuẩn · Đôi (2 giường)',N'2',N'Phòng 2 giường thoáng mát, phù hợp 2 người hoặc vợ chồng');
INSERT INTO dbo.[RoomTypes] ([RoomTypeID],[RoomType],[Quality],[Capacity],[MonthlyPrice],[DisplayName],[SuggestedBeds],[Description]) VALUES (N'4',N'DOUBLE',N'DELUXE',N'2',N'9000000.00',N'Phòng cao cấp · Đôi (2 giường)',N'2',N'Phòng đôi rộng rãi, tiện nghi tốt, phù hợp ở ghép 2 người');
INSERT INTO dbo.[RoomTypes] ([RoomTypeID],[RoomType],[Quality],[Capacity],[MonthlyPrice],[DisplayName],[SuggestedBeds],[Description]) VALUES (N'5',N'TRIPLE',N'STANDARD',N'3',N'5500000.00',N'Phòng tiêu chuẩn · Phòng 3 giường',N'3',N'Phòng 3 giường gọn gàng, tiện nghi cơ bản, chi phí cân đối');
INSERT INTO dbo.[RoomTypes] ([RoomTypeID],[RoomType],[Quality],[Capacity],[MonthlyPrice],[DisplayName],[SuggestedBeds],[Description]) VALUES (N'6',N'QUAD',N'STANDARD',N'4',N'4500000.00',N'Phòng tiêu chuẩn · Phòng 4 giường',N'4',N'Phòng ghép 4 giường, tiện nghi cơ bản, chi phí tiết kiệm nhất');
INSERT INTO dbo.[RoomTypes] ([RoomTypeID],[RoomType],[Quality],[Capacity],[MonthlyPrice],[DisplayName],[SuggestedBeds],[Description]) VALUES (N'7',N'TRIPLE',N'DELUXE',N'3',N'7500000.00',N'Phòng cao cấp · Phòng 3 giường',N'3',N'Phòng 3 giường rộng rãi, thoáng khí, tiện nghi nâng cao');
INSERT INTO dbo.[RoomTypes] ([RoomTypeID],[RoomType],[Quality],[Capacity],[MonthlyPrice],[DisplayName],[SuggestedBeds],[Description]) VALUES (N'8',N'SINGLE',N'LUXURY',N'1',N'18000000.00',N'Phòng hạng sang · Đơn (1 giường)',N'1',N'Phòng đơn biệt lập, không gian sang trọng và tiện nghi cao cấp nhất');
INSERT INTO dbo.[RoomTypes] ([RoomTypeID],[RoomType],[Quality],[Capacity],[MonthlyPrice],[DisplayName],[SuggestedBeds],[Description]) VALUES (N'9',N'DOUBLE',N'LUXURY',N'2',N'14000000.00',N'Phòng hạng sang · Đôi (2 giường)',N'2',N'Phòng đôi riêng tư cao cấp, lý tưởng cho vợ chồng hoặc người thân ở cùng');
SET IDENTITY_INSERT dbo.[RoomTypes] OFF;

-- Services
SET IDENTITY_INSERT dbo.[Services] ON;
INSERT INTO dbo.[Services] ([ServiceID],[ServiceName],[MonthlyPrice],[Description],[IsActive]) VALUES (N'1',N'Hỗ trợ sinh hoạt hằng ngày',N'2000000.00',N'Hỗ trợ vệ sinh cá nhân, ăn uống, đi lại và nhắc giờ sinh hoạt mỗi ngày.',N'1');
INSERT INTO dbo.[Services] ([ServiceID],[ServiceName],[MonthlyPrice],[Description],[IsActive]) VALUES (N'2',N'Chăm sóc điều dưỡng',N'3000000.00',N'Điều dưỡng theo dõi chỉ số sức khỏe, cho uống thuốc đúng giờ theo đơn bác sĩ.',N'1');
INSERT INTO dbo.[Services] ([ServiceID],[ServiceName],[MonthlyPrice],[Description],[IsActive]) VALUES (N'3',N'Hỗ trợ phục hồi thể chất',N'1500000.00',N'Bài tập vận động nhẹ theo kế hoạch để duy trì sức khỏe và khả năng đi lại.',N'1');
INSERT INTO dbo.[Services] ([ServiceID],[ServiceName],[MonthlyPrice],[Description],[IsActive]) VALUES (N'4',N'Dinh dưỡng theo nhu cầu',N'1000000.00',N'Thực đơn riêng theo bệnh lý như ăn nhạt, ăn mềm hoặc ít đường.',N'1');
INSERT INTO dbo.[Services] ([ServiceID],[ServiceName],[MonthlyPrice],[Description],[IsActive]) VALUES (N'5',N'Guided Excursions & Travel',N'1200000.00',N'Tham quan ngoại khóa, du lịch nhẹ có điều dưỡng và xe đưa đón đi cùng',N'1');
INSERT INTO dbo.[Services] ([ServiceID],[ServiceName],[MonthlyPrice],[Description],[IsActive]) VALUES (N'6',N'Wellness & Therapeutic Spa',N'900000.00',N'Ngâm chân thảo dược, massage bấm huyệt và chăm sóc thư giãn hằng tuần',N'1');
INSERT INTO dbo.[Services] ([ServiceID],[ServiceName],[MonthlyPrice],[Description],[IsActive]) VALUES (N'7',N'Hospital Escort & Transport',N'800000.00',N'Đưa đón khám chuyên khoa tuyến trên có nhân viên đi kèm',N'1');
INSERT INTO dbo.[Services] ([ServiceID],[ServiceName],[MonthlyPrice],[Description],[IsActive]) VALUES (N'8',N'Social Clubs & Recreation',N'500000.00',N'Dưỡng sinh, cờ tướng, âm nhạc, đọc sách và giao lưu văn nghệ',N'1');
SET IDENTITY_INSERT dbo.[Services] OFF;

-- FacilityLocations
SET IDENTITY_INSERT dbo.[FacilityLocations] ON;
INSERT INTO dbo.[FacilityLocations] ([FloorID],[BuildingName],[FloorNumber],[Status]) VALUES (N'1',N'Tòa B',N'2',N'ACTIVE');
INSERT INTO dbo.[FacilityLocations] ([FloorID],[BuildingName],[FloorNumber],[Status]) VALUES (N'2',N'Tòa B',N'1',N'ACTIVE');
INSERT INTO dbo.[FacilityLocations] ([FloorID],[BuildingName],[FloorNumber],[Status]) VALUES (N'3',N'Tòa B',N'3',N'ACTIVE');
SET IDENTITY_INSERT dbo.[FacilityLocations] OFF;

-- Rooms
SET IDENTITY_INSERT dbo.[Rooms] ON;
INSERT INTO dbo.[Rooms] ([RoomID],[FloorID],[RoomNumber],[RoomTypeID],[Status]) VALUES (N'1',N'1',N'201',N'1',N'AVAILABLE');
INSERT INTO dbo.[Rooms] ([RoomID],[FloorID],[RoomNumber],[RoomTypeID],[Status]) VALUES (N'10',N'2',N'B106',N'5',N'AVAILABLE');
INSERT INTO dbo.[Rooms] ([RoomID],[FloorID],[RoomNumber],[RoomTypeID],[Status]) VALUES (N'11',N'2',N'B107',N'3',N'AVAILABLE');
INSERT INTO dbo.[Rooms] ([RoomID],[FloorID],[RoomNumber],[RoomTypeID],[Status]) VALUES (N'12',N'2',N'B108',N'3',N'AVAILABLE');
INSERT INTO dbo.[Rooms] ([RoomID],[FloorID],[RoomNumber],[RoomTypeID],[Status]) VALUES (N'13',N'2',N'B109',N'3',N'AVAILABLE');
INSERT INTO dbo.[Rooms] ([RoomID],[FloorID],[RoomNumber],[RoomTypeID],[Status]) VALUES (N'14',N'2',N'B110',N'1',N'AVAILABLE');
INSERT INTO dbo.[Rooms] ([RoomID],[FloorID],[RoomNumber],[RoomTypeID],[Status]) VALUES (N'15',N'2',N'B111',N'1',N'AVAILABLE');
INSERT INTO dbo.[Rooms] ([RoomID],[FloorID],[RoomNumber],[RoomTypeID],[Status]) VALUES (N'16',N'1',N'B201',N'7',N'AVAILABLE');
INSERT INTO dbo.[Rooms] ([RoomID],[FloorID],[RoomNumber],[RoomTypeID],[Status]) VALUES (N'17',N'1',N'B202',N'7',N'AVAILABLE');
INSERT INTO dbo.[Rooms] ([RoomID],[FloorID],[RoomNumber],[RoomTypeID],[Status]) VALUES (N'18',N'1',N'B203',N'4',N'AVAILABLE');
INSERT INTO dbo.[Rooms] ([RoomID],[FloorID],[RoomNumber],[RoomTypeID],[Status]) VALUES (N'19',N'1',N'B204',N'4',N'AVAILABLE');
INSERT INTO dbo.[Rooms] ([RoomID],[FloorID],[RoomNumber],[RoomTypeID],[Status]) VALUES (N'2',N'1',N'202',N'1',N'AVAILABLE');
INSERT INTO dbo.[Rooms] ([RoomID],[FloorID],[RoomNumber],[RoomTypeID],[Status]) VALUES (N'20',N'1',N'B205',N'4',N'AVAILABLE');
INSERT INTO dbo.[Rooms] ([RoomID],[FloorID],[RoomNumber],[RoomTypeID],[Status]) VALUES (N'21',N'1',N'B206',N'2',N'AVAILABLE');
INSERT INTO dbo.[Rooms] ([RoomID],[FloorID],[RoomNumber],[RoomTypeID],[Status]) VALUES (N'22',N'1',N'B207',N'2',N'AVAILABLE');
INSERT INTO dbo.[Rooms] ([RoomID],[FloorID],[RoomNumber],[RoomTypeID],[Status]) VALUES (N'23',N'3',N'B301',N'9',N'AVAILABLE');
INSERT INTO dbo.[Rooms] ([RoomID],[FloorID],[RoomNumber],[RoomTypeID],[Status]) VALUES (N'24',N'3',N'B302',N'9',N'AVAILABLE');
INSERT INTO dbo.[Rooms] ([RoomID],[FloorID],[RoomNumber],[RoomTypeID],[Status]) VALUES (N'25',N'3',N'B303',N'8',N'AVAILABLE');
INSERT INTO dbo.[Rooms] ([RoomID],[FloorID],[RoomNumber],[RoomTypeID],[Status]) VALUES (N'26',N'3',N'B304',N'8',N'AVAILABLE');
INSERT INTO dbo.[Rooms] ([RoomID],[FloorID],[RoomNumber],[RoomTypeID],[Status]) VALUES (N'3',N'1',N'203',N'1',N'AVAILABLE');
INSERT INTO dbo.[Rooms] ([RoomID],[FloorID],[RoomNumber],[RoomTypeID],[Status]) VALUES (N'4',N'1',N'204',N'1',N'AVAILABLE');
INSERT INTO dbo.[Rooms] ([RoomID],[FloorID],[RoomNumber],[RoomTypeID],[Status]) VALUES (N'5',N'1',N'205',N'1',N'AVAILABLE');
INSERT INTO dbo.[Rooms] ([RoomID],[FloorID],[RoomNumber],[RoomTypeID],[Status]) VALUES (N'6',N'1',N'206',N'1',N'AVAILABLE');
INSERT INTO dbo.[Rooms] ([RoomID],[FloorID],[RoomNumber],[RoomTypeID],[Status]) VALUES (N'7',N'2',N'B101',N'6',N'AVAILABLE');
INSERT INTO dbo.[Rooms] ([RoomID],[FloorID],[RoomNumber],[RoomTypeID],[Status]) VALUES (N'8',N'2',N'B104',N'6',N'AVAILABLE');
INSERT INTO dbo.[Rooms] ([RoomID],[FloorID],[RoomNumber],[RoomTypeID],[Status]) VALUES (N'9',N'2',N'B105',N'5',N'AVAILABLE');
SET IDENTITY_INSERT dbo.[Rooms] OFF;

-- Beds
SET IDENTITY_INSERT dbo.[Beds] ON;
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'1',N'1',N'B1',N'OCCUPIED');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'10',N'7',N'G4',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'11',N'8',N'G1',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'12',N'8',N'G2',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'13',N'8',N'G3',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'14',N'8',N'G4',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'15',N'9',N'G1',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'16',N'9',N'G2',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'17',N'9',N'G3',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'18',N'10',N'G1',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'19',N'10',N'G2',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'2',N'2',N'B1',N'OCCUPIED');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'20',N'10',N'G3',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'21',N'11',N'G1',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'22',N'11',N'G2',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'23',N'12',N'G1',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'24',N'12',N'G2',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'25',N'13',N'G1',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'26',N'13',N'G2',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'27',N'14',N'G1',N'OCCUPIED');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'28',N'15',N'G1',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'29',N'16',N'G1',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'3',N'3',N'B1',N'OCCUPIED');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'30',N'16',N'G2',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'31',N'16',N'G3',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'32',N'17',N'G1',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'33',N'17',N'G2',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'34',N'17',N'G3',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'35',N'18',N'G1',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'36',N'18',N'G2',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'37',N'19',N'G1',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'38',N'19',N'G2',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'39',N'20',N'G1',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'4',N'4',N'B1',N'OCCUPIED');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'40',N'20',N'G2',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'41',N'21',N'G1',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'42',N'22',N'G1',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'43',N'23',N'G1',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'44',N'23',N'G2',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'45',N'24',N'G1',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'46',N'24',N'G2',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'47',N'25',N'G1',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'48',N'26',N'G1',N'OCCUPIED');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'5',N'5',N'B1',N'OCCUPIED');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'6',N'6',N'B1',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'7',N'7',N'G1',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'8',N'7',N'G2',N'AVAILABLE');
INSERT INTO dbo.[Beds] ([BedID],[RoomID],[BedNumber],[Status]) VALUES (N'9',N'7',N'G3',N'AVAILABLE');
SET IDENTITY_INSERT dbo.[Beds] OFF;

-- CenterSettings
INSERT INTO dbo.[CenterSettings] ([SettingKey],[SettingValue]) VALUES (N'AfternoonShift',N'14:00-22:00');
INSERT INTO dbo.[CenterSettings] ([SettingKey],[SettingValue]) VALUES (N'CenterName',N'ElderCare Center');
INSERT INTO dbo.[CenterSettings] ([SettingKey],[SettingValue]) VALUES (N'ExaminationCycle',N'MONTHLY');
INSERT INTO dbo.[CenterSettings] ([SettingKey],[SettingValue]) VALUES (N'MorningShift',N'06:00-14:00');
INSERT INTO dbo.[CenterSettings] ([SettingKey],[SettingValue]) VALUES (N'NightShift',N'22:00-06:00');
INSERT INTO dbo.[CenterSettings] ([SettingKey],[SettingValue]) VALUES (N'VideoCallHours',N'08:00-20:00');
INSERT INTO dbo.[CenterSettings] ([SettingKey],[SettingValue]) VALUES (N'VisitingHours',N'08:00-17:00');

-- Users
SET IDENTITY_INSERT dbo.[Users] ON;
INSERT INTO dbo.[Users] ([UserID],[RoleID],[FullName],[Email],[PasswordHash],[Phone],[Status],[CreatedAt],[Position],[Specialization],[CitizenId]) VALUES (N'1',N'1',N'Quản trị viên Phan Anh Tú',N'admin@eldercare.demo',@Hash,NULL,N'ACTIVE',N'2026-12-08T01:00:24.507',NULL,NULL,NULL);
INSERT INTO dbo.[Users] ([UserID],[RoleID],[FullName],[Email],[PasswordHash],[Phone],[Status],[CreatedAt],[Position],[Specialization],[CitizenId]) VALUES (N'10',N'4',N'Lê Văn Tuấn (Người thân)',N'family2@eldercare.demo',@Hash,NULL,N'ACTIVE',N'2026-12-08T01:00:24.507',NULL,NULL,NULL);
INSERT INTO dbo.[Users] ([UserID],[RoleID],[FullName],[Email],[PasswordHash],[Phone],[Status],[CreatedAt],[Position],[Specialization],[CitizenId]) VALUES (N'11',N'4',N'Lê Thị Hoa (Người thân)',N'family3@eldercare.demo',@Hash,N'enc:v1:AbukEvM4ZQa3OQMJTFrAKb1LpyV8kIgNcXE+EVfHTHM2woykRiY=',N'ACTIVE',N'2026-12-14T22:38:45.370',NULL,NULL,N'079080005678');
INSERT INTO dbo.[Users] ([UserID],[RoleID],[FullName],[Email],[PasswordHash],[Phone],[Status],[CreatedAt],[Position],[Specialization],[CitizenId]) VALUES (N'13',N'6',N'Trần Văn Phúc',N'elderly@eldercare.demo',@Hash,N'enc:v1:d3lKoSG7bl2C/8ceA4W1+qlkvwhxE0qfMGbE+T3EsCOHmfKlP/c=',N'ACTIVE',N'2026-12-16T09:02:14.860',NULL,NULL,N'079046001234');
INSERT INTO dbo.[Users] ([UserID],[RoleID],[FullName],[Email],[PasswordHash],[Phone],[Status],[CreatedAt],[Position],[Specialization],[CitizenId]) VALUES (N'2',N'2',N'Quản lý Trần Quốc Bảo',N'manager@eldercare.demo',@Hash,NULL,N'ACTIVE',N'2026-12-08T01:00:24.507',NULL,NULL,NULL);
INSERT INTO dbo.[Users] ([UserID],[RoleID],[FullName],[Email],[PasswordHash],[Phone],[Status],[CreatedAt],[Position],[Specialization],[CitizenId]) VALUES (N'3',N'5',N'BS. Trần Minh Đức',N'doctor1@eldercare.demo',@Hash,N'enc:v1:qNWVUHUvGP10Dg87IdflDXf3UR8Fnj2puFQ+6AuZ0pJZ+TNE+Qxh',N'ACTIVE',N'2026-12-08T01:00:24.507',NULL,N'Nội tổng quát',NULL);
INSERT INTO dbo.[Users] ([UserID],[RoleID],[FullName],[Email],[PasswordHash],[Phone],[Status],[CreatedAt],[Position],[Specialization],[CitizenId]) VALUES (N'4',N'5',N'BS. Phạm Thu Hà',N'doctor2@eldercare.demo',@Hash,NULL,N'ACTIVE',N'2026-12-08T01:00:24.507',NULL,N'Lão khoa',NULL);
INSERT INTO dbo.[Users] ([UserID],[RoleID],[FullName],[Email],[PasswordHash],[Phone],[Status],[CreatedAt],[Position],[Specialization],[CitizenId]) VALUES (N'5',N'3',N'Mai',N'nurse@eldercare.demo',@Hash,N'enc:v1:aJMpIvHAXGIEO8dbs5fxwUXLrI8VgDXLysISqrxOXnuxhmTkz1s=',N'ACTIVE',N'2026-12-08T01:00:24.507',N'Nurse',NULL,NULL);
INSERT INTO dbo.[Users] ([UserID],[RoleID],[FullName],[Email],[PasswordHash],[Phone],[Status],[CreatedAt],[Position],[Specialization],[CitizenId]) VALUES (N'6',N'3',N'Chăm sóc Đỗ Văn Hùng',N'caregiver@eldercare.demo',@Hash,NULL,N'ACTIVE',N'2026-12-08T01:00:24.507',N'Caregiver',NULL,NULL);
INSERT INTO dbo.[Users] ([UserID],[RoleID],[FullName],[Email],[PasswordHash],[Phone],[Status],[CreatedAt],[Position],[Specialization],[CitizenId]) VALUES (N'7',N'3',N'Tiếp nhận Lý Thu Trang',N'reception@eldercare.demo',@Hash,NULL,N'ACTIVE',N'2026-12-08T01:00:24.507',N'Receptionist',NULL,NULL);
INSERT INTO dbo.[Users] ([UserID],[RoleID],[FullName],[Email],[PasswordHash],[Phone],[Status],[CreatedAt],[Position],[Specialization],[CitizenId]) VALUES (N'8',N'3',N'Thu ngân Hoàng Mỹ Linh',N'cashier@eldercare.demo',@Hash,NULL,N'ACTIVE',N'2026-12-08T01:00:24.507',N'Cashier',NULL,NULL);
INSERT INTO dbo.[Users] ([UserID],[RoleID],[FullName],[Email],[PasswordHash],[Phone],[Status],[CreatedAt],[Position],[Specialization],[CitizenId]) VALUES (N'9',N'4',N'Nguyễn Thị Lan (Người thân)',N'family@eldercare.demo',@Hash,NULL,N'ACTIVE',N'2026-12-08T01:00:24.507',NULL,NULL,NULL);
SET IDENTITY_INSERT dbo.[Users] OFF;

-- ElderlyProfiles
SET IDENTITY_INSERT dbo.[ElderlyProfiles] ON;
INSERT INTO dbo.[ElderlyProfiles] ([ElderlyID],[UserID],[FullName],[DateOfBirth],[Gender],[Address],[MedicalHistory],[Allergies],[Status],[CitizenId]) VALUES (N'5',N'13',N'Trần Văn Phúc',N'1946-03-15',N'Nam',N'12 Lê Lợi, Huế',N'Tăng huyết áp',N'Không',N'ACTIVE',N'079046001234');
SET IDENTITY_INSERT dbo.[ElderlyProfiles] OFF;

-- FamilyRelationships
SET IDENTITY_INSERT dbo.[FamilyRelationships] ON;
INSERT INTO dbo.[FamilyRelationships] ([RelationshipID],[FamilyUserID],[ElderlyID],[RelationshipType],[IsPrimaryContact],[VerificationStatus],[VerifiedBy],[VerifiedAt],[VerificationDocumentPath],[RepresentativeAuthority],[FamilyCitizenId]) VALUES (N'5',N'11',N'5',N'Con ruột',N'1',N'VERIFIED',N'7',N'2026-12-14T22:39:15.3592628',N'ad8ed7f6-0d6b-4635-b0e4-cdd231b209da.pdf',NULL,N'079080005678');
SET IDENTITY_INSERT dbo.[FamilyRelationships] OFF;

-- AdmissionRequests
SET IDENTITY_INSERT dbo.[AdmissionRequests] ON;
INSERT INTO dbo.[AdmissionRequests] ([RequestID],[ElderlyID],[FamilyUserID],[ReviewedBy],[RequestDate],[ExpectedAdmissionDate],[CareRequirements],[Status],[ReviewNote],[ReviewedAt],[RoomTypeID],[ExpectedEndDate],[MedicalDocumentPath],[RegisteredBy],[RequestType],[OriginalRequestID],[RequestedBedID],[CompanionRequestID],[ProcessedBy],[ProcessedAt],[ProcessingNote],[PriorEndDate],[SystemGenerated]) VALUES (N'5',N'5',N'11',N'7',N'2026-12-14T22:39:10.460',N'2026-12-14',NULL,N'ADMITTED',NULL,N'2026-12-14T22:39:15.360',N'1',N'2027-03-14',N'aacf4ee9-f700-40c7-90fd-e2b985dd252d.pdf',N'11',N'ADMISSION',NULL,N'27',NULL,NULL,NULL,NULL,NULL,N'0');
SET IDENTITY_INSERT dbo.[AdmissionRequests] OFF;

-- RequestServices
INSERT INTO dbo.[RequestServices] ([RequestID],[ServiceID],[AgreedMonthlyPrice]) VALUES (N'5',N'1',N'2000000.00');

-- ResidencyRecords
SET IDENTITY_INSERT dbo.[ResidencyRecords] ON;
INSERT INTO dbo.[ResidencyRecords] ([ResidencyID],[ElderlyID],[RequestID],[BedID],[AssignedBy],[StartDate],[EndDate],[Status],[EndReason],[ReservedUntil],[PlannedEndDate],[CheckedInAt],[CheckedOutAt]) VALUES (N'5',N'5',N'5',N'27',N'7',N'2026-12-14T22:39:34',NULL,N'ACTIVE',NULL,NULL,N'2027-03-14',N'2026-12-14T22:39:34',NULL);
SET IDENTITY_INSERT dbo.[ResidencyRecords] OFF;

-- Contracts
SET IDENTITY_INSERT dbo.[Contracts] ON;
INSERT INTO dbo.[Contracts] ([ContractID],[RequestID],[CreatedBy],[ContractCode],[StartDate],[EndDate],[RoomFee],[CareFee],[Terms],[Status],[ResidencyID],[ConfirmedAt],[DocumentPath],[ApprovedBy],[ApprovedAt],[ApprovalNote]) VALUES (N'5',N'5',N'7',N'EC-002079be-d682-48d7-a6fc-662c8566a386',N'2026-12-14',N'2027-03-14',N'8000000.00',N'2000000.00',N'Hợp đồng 3 tháng',N'CONFIRMED',N'5',N'2026-12-14T22:39:26.340',NULL,N'2',N'2026-12-14T22:39:25.3476952',NULL);
SET IDENTITY_INSERT dbo.[Contracts] OFF;

-- Invoices
SET IDENTITY_INSERT dbo.[Invoices] ON;
INSERT INTO dbo.[Invoices] ([InvoiceID],[ContractID],[InvoiceCode],[BillingMonth],[RoomFee],[CareFee],[AdditionalFee],[Discount],[DueDate],[CreatedAt],[Status],[CreatedBy]) VALUES (N'2',N'5',N'IN-c9badbd5-38bc-4d14-b8ae-1a60ac21daf1',N'2026-12-01',N'8000000.00',N'2000000.00',N'1000000.00',N'0.00',N'2026-12-14',N'2026-12-14T22:39:26.367',N'PAID',N'7');
SET IDENTITY_INSERT dbo.[Invoices] OFF;

-- Payments
SET IDENTITY_INSERT dbo.[Payments] ON;
INSERT INTO dbo.[Payments] ([PaymentID],[InvoiceID],[PaidBy],[TransactionCode],[Amount],[PaymentMethod],[PaymentDate],[Status],[GatewayTransactionCode],[VerifiedAt],[GatewayName],[GatewayNote]) VALUES (N'1',N'2',N'11',N'PT-5',N'11000000.00',N'CASH',N'2026-12-14T22:39:33.570',N'SUCCESS',NULL,N'2026-12-14T22:39:33.570',NULL,NULL);
SET IDENTITY_INSERT dbo.[Payments] OFF;

-- Giường chỉ còn có người ở khi có kỳ lưu trú đang hiệu lực.
UPDATE b SET Status = N'AVAILABLE' FROM dbo.Beds b
WHERE b.Status = N'OCCUPIED'
  AND NOT EXISTS (SELECT 1 FROM dbo.ResidencyRecords r WHERE r.BedID = b.BedID AND r.Status IN (N'ACTIVE', N'RESERVED'));

-- Mã tự tăng tiếp tục ngay sau dữ liệu đã nạp.
SELECT @sql = STRING_AGG(CAST(N'DECLARE @m' + CAST(i.object_id AS nvarchar(20)) + N' int = (SELECT ISNULL(MAX('
       + QUOTENAME(i.name) + N'), 0) FROM dbo.' + QUOTENAME(t.name) + N'); DBCC CHECKIDENT (''dbo.' + t.name
       + N''', RESEED, @m' + CAST(i.object_id AS nvarchar(20)) + N') WITH NO_INFOMSGS;' AS nvarchar(max)), CHAR(10))
FROM sys.identity_columns i JOIN sys.tables t ON t.object_id = i.object_id
WHERE t.schema_id = SCHEMA_ID(N'dbo') AND i.last_value IS NOT NULL;
EXEC sp_executesql @sql;

SELECT @sql = STRING_AGG(CAST(N'ALTER TABLE dbo.' + QUOTENAME(name) + N' WITH CHECK CHECK CONSTRAINT ALL;' AS nvarchar(max)), CHAR(10))
FROM sys.tables WHERE schema_id = SCHEMA_ID(N'dbo');
EXEC sp_executesql @sql;

COMMIT TRANSACTION;
PRINT N'Đã đưa database về bộ dữ liệu chung của nhóm.';

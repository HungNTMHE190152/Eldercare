/*
   Seed one realistic daily-care workflow for local development.
   Run scripts/daily-care-diary.sql first, then run this file against ElderCareDB_V3_Simple.
   Safe to re-run: seed users, resident, plan, shifts, tasks and diary are found by stable keys.
   Pending tasks are scheduled in the last 20 minutes so the demo can start immediately.

   Local sign-in accounts (same password for all four): AnBinh@Care2026!
   Manager:   hoangminh.le@eldercare.local
   Caregiver: thuha.tran@eldercare.local
   Nurse:     minhquan.do@eldercare.local
   Family:    ngoclan.pham@eldercare.local
*/
SET NOCOUNT ON;
SET XACT_ABORT ON;

BEGIN TRY
    BEGIN TRANSACTION;

    DECLARE @PasswordHash NVARCHAR(255) =
        N'pbkdf2-sha256$Y/NTiJ+U8UMbP5HqE8h6jQ==$J1JsBh5NEGsvS24EGsBTzUVkV204elyMU0aJPRttmNo=';
    DECLARE @ManagerRoleID INT = (SELECT RoleID FROM dbo.Roles WHERE RoleName = 'Manager');
    DECLARE @StaffRoleID INT = (SELECT RoleID FROM dbo.Roles WHERE RoleName = 'Staff');
    DECLARE @FamilyRoleID INT = (SELECT RoleID FROM dbo.Roles WHERE RoleName = 'Family');

    IF @ManagerRoleID IS NULL OR @StaffRoleID IS NULL OR @FamilyRoleID IS NULL
        THROW 51000, 'Required Manager, Staff, or Family role is missing.', 1;

    DECLARE @ManagerID INT = (SELECT UserID FROM dbo.Users WHERE Email = 'hoangminh.le@eldercare.local');
    IF @ManagerID IS NULL
    BEGIN
        INSERT INTO dbo.Users (RoleID, FullName, Email, PasswordHash, Phone, Status)
        VALUES (@ManagerRoleID, N'Lê Hoàng Minh', 'hoangminh.le@eldercare.local', @PasswordHash,
                '0903001001', 'ACTIVE');
        SET @ManagerID = CONVERT(INT, SCOPE_IDENTITY());
    END;

    DECLARE @CaregiverID INT = (SELECT UserID FROM dbo.Users WHERE Email = 'thuha.tran@eldercare.local');
    IF @CaregiverID IS NULL
    BEGIN
        INSERT INTO dbo.Users (RoleID, FullName, Email, PasswordHash, Phone, Position, Status)
        VALUES (@StaffRoleID, N'Trần Thu Hà', 'thuha.tran@eldercare.local', @PasswordHash,
                '0903001002', 'Caregiver', 'ACTIVE');
        SET @CaregiverID = CONVERT(INT, SCOPE_IDENTITY());
    END;

    DECLARE @NurseID INT = (SELECT UserID FROM dbo.Users WHERE Email = 'minhquan.do@eldercare.local');
    IF @NurseID IS NULL
    BEGIN
        INSERT INTO dbo.Users (RoleID, FullName, Email, PasswordHash, Phone, Position, Status)
        VALUES (@StaffRoleID, N'Đỗ Minh Quân', 'minhquan.do@eldercare.local', @PasswordHash,
                '0903001003', 'Nurse', 'ACTIVE');
        SET @NurseID = CONVERT(INT, SCOPE_IDENTITY());
    END;

    DECLARE @FamilyID INT = (SELECT UserID FROM dbo.Users WHERE Email = 'ngoclan.pham@eldercare.local');
    IF @FamilyID IS NULL
    BEGIN
        INSERT INTO dbo.Users (RoleID, FullName, Email, PasswordHash, Phone, Status)
        VALUES (@FamilyRoleID, N'Phạm Ngọc Lan', 'ngoclan.pham@eldercare.local', @PasswordHash,
                '0903001004', 'ACTIVE');
        SET @FamilyID = CONVERT(INT, SCOPE_IDENTITY());
    END;

    DECLARE @ResidentID INT = (
        SELECT ElderlyID FROM dbo.ElderlyProfiles
        WHERE FullName = N'Nguyễn Thị Bích Hạnh' AND DateOfBirth = '1942-02-18'
    );
    IF @ResidentID IS NULL
    BEGIN
        INSERT INTO dbo.ElderlyProfiles
            (FullName, DateOfBirth, Gender, Address, MedicalHistory, Allergies, Status)
        VALUES
            (N'Nguyễn Thị Bích Hạnh', '1942-02-18', N'Nữ', N'Quận Bình Thạnh, Thành phố Hồ Chí Minh',
             N'Tăng huyết áp; theo dõi chỉ số theo hồ sơ y tế.', N'Chưa ghi nhận dị ứng trong hồ sơ.', 'ACTIVE');
        SET @ResidentID = CONVERT(INT, SCOPE_IDENTITY());
    END;
    ELSE
    BEGIN
        UPDATE dbo.ElderlyProfiles SET Status = 'ACTIVE' WHERE ElderlyID = @ResidentID;
    END;

    IF NOT EXISTS (
        SELECT 1 FROM dbo.FamilyRelationships
        WHERE FamilyUserID = @FamilyID AND ElderlyID = @ResidentID
    )
    BEGIN
        INSERT INTO dbo.FamilyRelationships
            (FamilyUserID, ElderlyID, RelationshipType, IsPrimaryContact,
             VerificationStatus, VerifiedBy, VerifiedAt)
        VALUES (@FamilyID, @ResidentID, N'Con gái', 1, 'VERIFIED', @ManagerID, SYSDATETIME());
    END;

    DECLARE @Today DATE = CONVERT(DATE, GETDATE());
    DECLARE @PlanID INT = (
        SELECT TOP (1) CarePlanID FROM dbo.CarePlans
        WHERE ElderlyID = @ResidentID AND PlanName = N'Chăm sóc sinh hoạt hằng ngày'
          AND StartDate = @Today
        ORDER BY CarePlanID DESC
    );
    IF @PlanID IS NULL
    BEGIN
        INSERT INTO dbo.CarePlans
            (ElderlyID, CreatedBy, PlanName, Description, StartDate, EndDate,
             Status, ConfirmedBy, ConfirmedAt, ManagerApprovedBy, ManagerApprovedAt)
        VALUES
            (@ResidentID, @ManagerID, N'Chăm sóc sinh hoạt hằng ngày',
             N'Theo dõi ăn uống, vệ sinh, vận động, sức khỏe, thuốc theo y lệnh và tâm trạng cư dân.',
             @Today, DATEADD(DAY, 365, @Today), 'ACTIVE', @ManagerID, SYSDATETIME(), @ManagerID, SYSDATETIME());
        SET @PlanID = CONVERT(INT, SCOPE_IDENTITY());
    END;

    DECLARE @FloorID INT = (
        SELECT FloorID FROM dbo.FacilityLocations
        WHERE BuildingName = N'Trung tâm dưỡng lão An Bình' AND FloorNumber = 1
    );
    IF @FloorID IS NULL
    BEGIN
        INSERT INTO dbo.FacilityLocations (BuildingName, FloorNumber, Status)
        VALUES (N'Trung tâm dưỡng lão An Bình', 1, 'ACTIVE');
        SET @FloorID = CONVERT(INT, SCOPE_IDENTITY());
    END;

    /* The plan detail and task assignment screens require an active room and residency. */
    DECLARE @RoomTypeID INT = (SELECT RoomTypeID FROM dbo.RoomTypes WHERE RoomType = 'SINGLE' AND Quality = 'STANDARD');
    IF @RoomTypeID IS NULL
        THROW 51001, 'The SINGLE / STANDARD room type is missing.', 1;

    DECLARE @RoomID INT = (SELECT RoomID FROM dbo.Rooms WHERE FloorID = @FloorID AND RoomNumber = N'101');
    IF @RoomID IS NULL
    BEGIN
        INSERT INTO dbo.Rooms (FloorID, RoomNumber, RoomTypeID, Status)
        VALUES (@FloorID, N'101', @RoomTypeID, 'OCCUPIED');
        SET @RoomID = CONVERT(INT, SCOPE_IDENTITY());
    END;
    ELSE
    BEGIN
        UPDATE dbo.Rooms SET RoomTypeID = @RoomTypeID, Status = 'OCCUPIED' WHERE RoomID = @RoomID;
    END;

    DECLARE @BedID INT = (SELECT BedID FROM dbo.Beds WHERE RoomID = @RoomID AND BedNumber = N'A');
    IF @BedID IS NULL
    BEGIN
        INSERT INTO dbo.Beds (RoomID, BedNumber, Status)
        VALUES (@RoomID, N'A', 'OCCUPIED');
        SET @BedID = CONVERT(INT, SCOPE_IDENTITY());
    END;
    ELSE
    BEGIN
        UPDATE dbo.Beds SET Status = 'OCCUPIED' WHERE BedID = @BedID;
    END;

    DECLARE @StayEnd DATE = DATEADD(DAY, 365, @Today);
    DECLARE @AdmissionID INT = (
        SELECT TOP (1) RequestID FROM dbo.AdmissionRequests
        WHERE ElderlyID = @ResidentID AND FamilyUserID = @FamilyID
          AND RequestType = 'ADMISSION'
          AND CareRequirements = N'Lưu trú dài hạn; hỗ trợ sinh hoạt và theo dõi sức khỏe hằng ngày.'
        ORDER BY RequestID DESC
    );
    IF @AdmissionID IS NULL
    BEGIN
        INSERT INTO dbo.AdmissionRequests
            (ElderlyID, FamilyUserID, ReviewedBy, ExpectedAdmissionDate, CareRequirements, Status,
             ReviewedAt, RoomTypeID, ExpectedEndDate, RegisteredBy, RequestType, RequestedBedID)
        VALUES
            (@ResidentID, @FamilyID, @ManagerID, @Today,
             N'Lưu trú dài hạn; hỗ trợ sinh hoạt và theo dõi sức khỏe hằng ngày.',
             'CONFIRMED', SYSDATETIME(), @RoomTypeID, @StayEnd, @FamilyID, 'ADMISSION', @BedID);
        SET @AdmissionID = CONVERT(INT, SCOPE_IDENTITY());
    END;
    ELSE
    BEGIN
        UPDATE dbo.AdmissionRequests
        SET ReviewedBy = @ManagerID, ExpectedAdmissionDate = @Today,
            ExpectedEndDate = @StayEnd, Status = 'CONFIRMED', ReviewedAt = SYSDATETIME(),
            RoomTypeID = @RoomTypeID, RequestedBedID = @BedID
        WHERE RequestID = @AdmissionID;
    END;

    IF NOT EXISTS (SELECT 1 FROM dbo.ResidencyRecords WHERE RequestID = @AdmissionID)
    BEGIN
        INSERT INTO dbo.ResidencyRecords
            (ElderlyID, RequestID, BedID, AssignedBy, StartDate, PlannedEndDate, Status, CheckedInAt)
        VALUES (@ResidentID, @AdmissionID, @BedID, @ManagerID, GETDATE(), @StayEnd, 'ACTIVE', GETDATE());
    END;
    ELSE
    BEGIN
        UPDATE dbo.ResidencyRecords
        SET BedID = @BedID, AssignedBy = @ManagerID, PlannedEndDate = @StayEnd,
            Status = 'ACTIVE', CheckedInAt = COALESCE(CheckedInAt, GETDATE())
        WHERE RequestID = @AdmissionID;
    END;

    DECLARE @CaregiverShiftID INT = (
        SELECT AssignmentID FROM dbo.ShiftAssignments
        WHERE EmployeeID = @CaregiverID AND WorkDate = @Today AND ShiftName = 'Morning'
    );
    IF @CaregiverShiftID IS NULL
    BEGIN
        INSERT INTO dbo.ShiftAssignments
            (EmployeeID, ShiftName, StartTime, EndTime, FloorID, AssignedBy, WorkDate, Status)
        VALUES (@CaregiverID, 'Morning', '06:00', '14:00', @FloorID, @ManagerID, @Today, 'SCHEDULED');
        SET @CaregiverShiftID = CONVERT(INT, SCOPE_IDENTITY());
    END;

    DECLARE @NurseShiftID INT = (
        SELECT AssignmentID FROM dbo.ShiftAssignments
        WHERE EmployeeID = @NurseID AND WorkDate = @Today AND ShiftName = 'Morning'
    );
    IF @NurseShiftID IS NULL
    BEGIN
        INSERT INTO dbo.ShiftAssignments
            (EmployeeID, ShiftName, StartTime, EndTime, FloorID, AssignedBy, WorkDate, Status)
        VALUES (@NurseID, 'Morning', '06:00', '14:00', @FloorID, @ManagerID, @Today, 'SCHEDULED');
        SET @NurseShiftID = CONVERT(INT, SCOPE_IDENTITY());
    END;

    DECLARE @TaskSeed TABLE (
        TaskName NVARCHAR(150) NOT NULL,
        TaskType NVARCHAR(20) NOT NULL,
        CareCategory NVARCHAR(30) NOT NULL,
        Description NVARCHAR(1000) NOT NULL,
        OffsetMinutes INT NOT NULL,
        EmployeeID INT NOT NULL,
        AssignmentID INT NOT NULL
    );

    INSERT INTO @TaskSeed (TaskName, TaskType, CareCategory, Description, OffsetMinutes, EmployeeID, AssignmentID)
    VALUES
        (N'Hỗ trợ ăn sáng và ghi nhận lượng ăn', 'DAILY_CARE', 'MEAL',
         N'Hỗ trợ cư dân dùng bữa; ghi nhận lượng thức ăn, nước uống và phản hồi nếu ăn ít hoặc từ chối.', 0, @CaregiverID, @CaregiverShiftID),
        (N'Hỗ trợ vệ sinh cá nhân buổi sáng', 'DAILY_CARE', 'PERSONAL_CARE',
         N'Hỗ trợ vệ sinh răng miệng, rửa mặt và thay trang phục; bảo đảm an toàn và riêng tư.', 3, @CaregiverID, @CaregiverShiftID),
        (N'Đo huyết áp, mạch và thân nhiệt', 'NURSING', 'HEALTH',
         N'Đo và ghi nhận chỉ số theo quy trình của trung tâm; báo quản lý chuyên môn nếu có dấu hiệu bất thường.', 6, @NurseID, @NurseShiftID),
        (N'Hỗ trợ dùng thuốc buổi sáng theo y lệnh', 'NURSING', 'MEDICATION',
         N'Đối chiếu hồ sơ thuốc đang hiệu lực, đúng cư dân và đúng thời điểm; ghi nhận đã dùng, từ chối hoặc bỏ lỡ. Không tự ý bù liều.', 9, @NurseID, @NurseShiftID),
        (N'Tập vận động nhẹ có hỗ trợ', 'DAILY_CARE', 'EXERCISE',
         N'Hướng dẫn vận động nhẹ phù hợp khả năng; dừng hoạt động và báo điều dưỡng nếu cư dân mệt hoặc chóng mặt.', 12, @CaregiverID, @CaregiverShiftID),
        (N'Trò chuyện và ghi nhận tâm trạng', 'DAILY_CARE', 'MENTAL',
         N'Trò chuyện ngắn, ghi nhận tâm trạng và phản hồi của cư dân; báo quản lý nếu có thay đổi đáng chú ý.', 15, @CaregiverID, @CaregiverShiftID);

    DECLARE @DemoScheduleBase DATETIME = DATEADD(MINUTE, -20, GETDATE());

    UPDATE existing
    SET ScheduledTime = DATEADD(MINUTE, seed.OffsetMinutes, @DemoScheduleBase)
    FROM dbo.CareTasks existing
    JOIN @TaskSeed seed ON seed.TaskName = existing.TaskName
    WHERE existing.CarePlanID = @PlanID AND CONVERT(DATE, existing.ScheduledTime) = @Today
      AND existing.Status = 'PENDING' AND existing.ReportedAt IS NULL;

    INSERT INTO dbo.CareTasks
        (CarePlanID, AssignedEmployeeID, TaskName, TaskType, CareCategory,
         Description, ScheduledTime, AssignmentID, Status)
    SELECT @PlanID, seed.EmployeeID, seed.TaskName, seed.TaskType, seed.CareCategory,
           seed.Description, DATEADD(MINUTE, seed.OffsetMinutes, @DemoScheduleBase),
           seed.AssignmentID, 'PENDING'
    FROM @TaskSeed seed
    WHERE NOT EXISTS (
        SELECT 1 FROM dbo.CareTasks existing
        WHERE existing.CarePlanID = @PlanID AND existing.TaskName = seed.TaskName
          AND CONVERT(DATE, existing.ScheduledTime) = @Today
    );

    INSERT INTO dbo.DailyResidentDiaries (ElderlyID,DiaryDate,ShiftName,Status)
    SELECT DISTINCT @ResidentID,@Today,shift.ShiftName,'DRAFT'
    FROM @TaskSeed seed JOIN dbo.ShiftAssignments shift ON shift.AssignmentID=seed.AssignmentID
    WHERE NOT EXISTS (
        SELECT 1 FROM dbo.DailyResidentDiaries diary
        WHERE diary.ElderlyID=@ResidentID AND diary.DiaryDate=@Today
          AND diary.ShiftName=shift.ShiftName
    )
      AND NOT EXISTS (
        SELECT 1 FROM dbo.DailyResidentDiaries diary
        WHERE diary.ElderlyID=@ResidentID AND diary.DiaryDate=@Today
          AND diary.ShiftName='FULL_DAY' AND diary.Status<>'DRAFT'
    );

    COMMIT TRANSACTION;

    SELECT N'Nguyễn Thị Bích Hạnh' AS Resident,
           N'Lê Hoàng Minh' AS Manager,
           N'Trần Thu Hà' AS Caregiver,
           N'Đỗ Minh Quân' AS Nurse,
           N'Phạm Ngọc Lan' AS FamilyMember,
           COUNT(*) AS SeededTasks
    FROM dbo.CareTasks
    WHERE CarePlanID = @PlanID AND CONVERT(DATE, ScheduledTime) = @Today;
END TRY
BEGIN CATCH
    IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;

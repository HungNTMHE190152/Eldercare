/*
  ElderCare | Cài đặt và nạp dữ liệu DEMO trên SQL Server 2019/2022 trở lên.
  Mở toàn bộ tệp trong SSMS rồi Execute. Không cần chạy thêm script hay bật SQLCMD Mode.
  Ví dụ với Windows Authentication và SQL Express:
  sqlcmd -S ".\SQLEXPRESS" -E -C -b -I -f 65001 -i data.sql

  Tạo database nếu chưa tồn tại. Nếu đã có bảng thì dừng, không xóa hoặc ghi đè.
  Muốn dùng tên khác, thay toàn bộ ElderCareDB_V3_Simple và đặt ELDERCARE_DB_NAME tương ứng.
  Ngày tháng mẫu tính theo giờ Việt Nam vào thời điểm nhập. Chỉ dùng cho mục đích trình diễn.
  Đây là dữ liệu giả lập. Không chứa tệp tải lên, khóa mã hóa, thông tin SePay hoặc SMTP.

  Đăng nhập: thêm @eldercare.demo sau tên tài khoản. Mật khẩu demo chung: Eldercare@2026
  admin, manager, reception, cashier, doctor1, doctor2, nurse, caregiver,
  family, family2, family3, elderly. Không dùng các tài khoản này trên môi trường thật.

  Gợi ý thử nghiệm:
    family3 / elderly: kế hoạch, nhật ký và thuốc của Trần Văn Phúc.
    family: xem đề xuất chờ xác nhận. family2: hóa đơn nâng hạng đang chờ thanh toán.
    reception / manager: hồ sơ mới, giữ giường, duyệt hợp đồng và chuyển phòng.
    cashier: hóa đơn đầu kỳ, chuyển phòng và hóa đơn tháng.
    doctor1 / doctor2: khám đầu vào, định kỳ và tái khám. nurse / caregiver: công việc hôm nay.
*/
USE [master];
GO
IF DB_ID(N'ElderCareDB_V3_Simple') IS NULL
    EXEC(N'CREATE DATABASE [ElderCareDB_V3_Simple] COLLATE SQL_Latin1_General_CP1_CI_AS');
GO
USE [ElderCareDB_V3_Simple];
GO
SET NOCOUNT ON;
SET XACT_ABORT ON;
SET ANSI_NULLS ON;
SET ANSI_PADDING ON;
SET ANSI_WARNINGS ON;
SET QUOTED_IDENTIFIER ON;
SET ARITHABORT ON;
SET CONCAT_NULL_YIELDS_NULL ON;
SET NUMERIC_ROUNDABORT OFF;

IF DB_NAME() <> N'ElderCareDB_V3_Simple' OR DB_ID() <= 4
    THROW 51000, N'Sai database đích. Đã dừng cài đặt.', 1;
IF EXISTS (SELECT 1 FROM sys.tables WHERE is_ms_shipped = 0)
    THROW 51001, N'Database đã có bảng. Dữ liệu được giữ nguyên. Hãy dùng một database trống.', 1;
IF @@TRANCOUNT <> 0
    THROW 51002, N'Hãy chạy script trong một kết nối mới, không có giao dịch đang mở.', 1;

BEGIN TRY
BEGIN TRANSACTION;

-- 1. Lược đồ cuối cùng, bao gồm các cập nhật của dự án.
-- DailyResidentDiaries thay thế DailyDiaries. PasswordResetTokens để trống.

CREATE TABLE dbo.[Roles] (
    [RoleID] int IDENTITY(1,1) NOT NULL,
    [RoleName] nvarchar(50) NOT NULL,
    CONSTRAINT [PK_Roles] PRIMARY KEY CLUSTERED ([RoleID]),
    CONSTRAINT [UQ_Roles_RoleName] UNIQUE NONCLUSTERED ([RoleName])
);

CREATE TABLE dbo.[Users] (
    [UserID] int IDENTITY(1,1) NOT NULL,
    [RoleID] int NOT NULL,
    [FullName] nvarchar(150) NOT NULL,
    [Email] nvarchar(254) NOT NULL,
    [PasswordHash] nvarchar(255) NOT NULL,
    [Phone] nvarchar(255) NULL,
    [Status] nvarchar(30) NOT NULL CONSTRAINT [DF_Users_Status] DEFAULT ('ACTIVE'),
    [CreatedAt] datetime NOT NULL CONSTRAINT [DF_Users_CreatedAt] DEFAULT (getdate()),
    [Position] nvarchar(30) NULL,
    [Specialization] nvarchar(150) NULL,
    [CitizenId] nvarchar(20) NULL,
    CONSTRAINT [PK_Users] PRIMARY KEY CLUSTERED ([UserID]),
    CONSTRAINT [UQ_Users_Email] UNIQUE NONCLUSTERED ([Email])
);

CREATE TABLE dbo.[CenterSettings] (
    [SettingKey] nvarchar(80) NOT NULL,
    [SettingValue] nvarchar(500) NOT NULL,
    CONSTRAINT [PK_CenterSettings] PRIMARY KEY CLUSTERED ([SettingKey])
);

CREATE TABLE dbo.[Services] (
    [ServiceID] int IDENTITY(1,1) NOT NULL,
    [ServiceName] nvarchar(150) NOT NULL,
    [MonthlyPrice] decimal(14,2) NOT NULL,
    [Description] nvarchar(500) NULL,
    [IsActive] bit NOT NULL CONSTRAINT [DF_Services_IsActive] DEFAULT ((1)),
    CONSTRAINT [PK_Services] PRIMARY KEY CLUSTERED ([ServiceID]),
    CONSTRAINT [CK_Services_1] CHECK ([MonthlyPrice]>=(0))
);

CREATE TABLE dbo.[RoomTypes] (
    [RoomTypeID] int IDENTITY(1,1) NOT NULL,
    [RoomType] nvarchar(30) NOT NULL,
    [Quality] nvarchar(30) NOT NULL,
    [Capacity] int NOT NULL,
    [MonthlyPrice] decimal(14,2) NOT NULL,
    [DisplayName] nvarchar(100) NULL,
    [SuggestedBeds] nvarchar(20) NULL,
    [Description] nvarchar(500) NULL,
    CONSTRAINT [PK_RoomTypes] PRIMARY KEY CLUSTERED ([RoomTypeID]),
    CONSTRAINT [UQ_RoomTypes_RoomType_Quality] UNIQUE NONCLUSTERED ([RoomType], [Quality]),
    CONSTRAINT [CK_RoomTypes_1] CHECK ([Capacity]>(0) AND [MonthlyPrice]>=(0))
);

CREATE TABLE dbo.[FacilityLocations] (
    [FloorID] int IDENTITY(1,1) NOT NULL,
    [BuildingName] nvarchar(100) NOT NULL,
    [FloorNumber] int NOT NULL,
    [Status] nvarchar(30) NOT NULL CONSTRAINT [DF_FacilityLocations_Status] DEFAULT ('ACTIVE'),
    CONSTRAINT [PK_FacilityLocations] PRIMARY KEY CLUSTERED ([FloorID]),
    CONSTRAINT [UQ_FacilityLocations_BuildingName_FloorNumber] UNIQUE NONCLUSTERED ([BuildingName], [FloorNumber])
);

CREATE TABLE dbo.[Rooms] (
    [RoomID] int IDENTITY(1,1) NOT NULL,
    [FloorID] int NOT NULL,
    [RoomNumber] nvarchar(20) NOT NULL,
    [RoomTypeID] int NOT NULL,
    [Status] nvarchar(30) NOT NULL CONSTRAINT [DF_Rooms_Status] DEFAULT ('AVAILABLE'),
    CONSTRAINT [PK_Rooms] PRIMARY KEY CLUSTERED ([RoomID]),
    CONSTRAINT [UQ_Rooms_FloorID_RoomNumber] UNIQUE NONCLUSTERED ([FloorID], [RoomNumber])
);

CREATE TABLE dbo.[Beds] (
    [BedID] int IDENTITY(1,1) NOT NULL,
    [RoomID] int NOT NULL,
    [BedNumber] nvarchar(20) NOT NULL,
    [Status] nvarchar(30) NOT NULL CONSTRAINT [DF_Beds_Status] DEFAULT ('AVAILABLE'),
    [BedCode] nvarchar(40) NULL,
    CONSTRAINT [PK_Beds] PRIMARY KEY CLUSTERED ([BedID]),
    CONSTRAINT [UQ_Beds_RoomID_BedNumber] UNIQUE NONCLUSTERED ([RoomID], [BedNumber])
);

CREATE TABLE dbo.[ElderlyProfiles] (
    [ElderlyID] int IDENTITY(1,1) NOT NULL,
    [UserID] int NULL,
    [FullName] nvarchar(150) NOT NULL,
    [DateOfBirth] date NOT NULL,
    [Gender] nvarchar(30) NOT NULL,
    [Address] nvarchar(500) NULL,
    [MedicalHistory] nvarchar(max) NULL,
    [Allergies] nvarchar(max) NULL,
    [Status] nvarchar(30) NOT NULL CONSTRAINT [DF_ElderlyProfiles_Status] DEFAULT ('PENDING'),
    [CitizenId] nvarchar(20) NULL,
    CONSTRAINT [PK_ElderlyProfiles] PRIMARY KEY CLUSTERED ([ElderlyID])
);

CREATE TABLE dbo.[FamilyRelationships] (
    [RelationshipID] int IDENTITY(1,1) NOT NULL,
    [FamilyUserID] int NOT NULL,
    [ElderlyID] int NOT NULL,
    [RelationshipType] nvarchar(50) NOT NULL,
    [IsPrimaryContact] bit NOT NULL CONSTRAINT [DF_FamilyRelationships_IsPrimaryContact] DEFAULT ((0)),
    [VerificationStatus] nvarchar(20) NOT NULL CONSTRAINT [DF_FamilyRelationships_VerificationStatus] DEFAULT ('PENDING'),
    [VerifiedBy] int NULL,
    [VerifiedAt] datetime2(7) NULL,
    [VerificationDocumentPath] nvarchar(500) NULL,
    [RepresentativeAuthority] nvarchar(255) NULL,
    [FamilyCitizenId] nvarchar(20) NULL,
    CONSTRAINT [PK_FamilyRelationships] PRIMARY KEY CLUSTERED ([RelationshipID]),
    CONSTRAINT [UQ_FamilyRelationships_FamilyUserID_ElderlyID] UNIQUE NONCLUSTERED ([FamilyUserID], [ElderlyID]),
    CONSTRAINT [CK_FamilyRelationships_1] CHECK ([VerificationStatus]='REJECTED' OR [VerificationStatus]='VERIFIED' OR [VerificationStatus]='PENDING'),
    CONSTRAINT [CK_FamilyRelationships_2] CHECK ([VerificationStatus]<>'VERIFIED' OR [VerifiedBy] IS NOT NULL AND [VerifiedAt] IS NOT NULL)
);

CREATE TABLE dbo.[AdmissionRequests] (
    [RequestID] int IDENTITY(1,1) NOT NULL,
    [ElderlyID] int NOT NULL,
    [FamilyUserID] int NOT NULL,
    [ReviewedBy] int NULL,
    [RequestDate] datetime NOT NULL CONSTRAINT [DF_AdmissionRequests_RequestDate] DEFAULT (getdate()),
    [ExpectedAdmissionDate] date NOT NULL,
    [CareRequirements] nvarchar(max) NULL,
    [Status] nvarchar(30) NOT NULL CONSTRAINT [DF_AdmissionRequests_Status] DEFAULT ('PENDING'),
    [ReviewNote] nvarchar(max) NULL,
    [ReviewedAt] datetime NULL,
    [RoomTypeID] int NOT NULL,
    [ExpectedEndDate] date NOT NULL,
    [MedicalDocumentPath] nvarchar(500) NULL,
    [RegisteredBy] int NOT NULL,
    [RequestType] nvarchar(20) NOT NULL CONSTRAINT [DF_AdmissionRequests_RequestType] DEFAULT ('ADMISSION'),
    [OriginalRequestID] int NULL,
    [RequestedBedID] int NULL,
    [CompanionRequestID] int NULL,
    [ProcessedBy] int NULL,
    [ProcessedAt] datetime2(7) NULL,
    [ProcessingNote] nvarchar(500) NULL,
    [PriorEndDate] date NULL,
    [SystemGenerated] bit NOT NULL CONSTRAINT [DF_AdmissionRequests_SystemGenerated] DEFAULT ((0)),
    [ApprovedRoomFee] decimal(14,2) NULL,
    [TransferApprover] int NULL,
    CONSTRAINT [PK_AdmissionRequests] PRIMARY KEY CLUSTERED ([RequestID]),
    CONSTRAINT [UQ_AdmissionRequests_RequestID_ElderlyID] UNIQUE NONCLUSTERED ([RequestID], [ElderlyID]),
    CONSTRAINT [CK_AdmissionRequests_1] CHECK ([RequestType]='DISCHARGE' OR [RequestType]='TRANSFER' OR [RequestType]='EXTENSION' OR [RequestType]='ADMISSION'),
    CONSTRAINT [CK_AdmissionRequests_2] CHECK ([ExpectedEndDate]>[ExpectedAdmissionDate]),
    CONSTRAINT [CK_AdmissionRequests_3] CHECK ([RequestType]='ADMISSION' OR [OriginalRequestID] IS NOT NULL)
);

CREATE TABLE dbo.[RequestServices] (
    [RequestID] int NOT NULL,
    [ServiceID] int NOT NULL,
    [AgreedMonthlyPrice] decimal(14,2) NULL,
    CONSTRAINT [PK_RequestServices] PRIMARY KEY CLUSTERED ([RequestID], [ServiceID])
);

CREATE TABLE dbo.[ResidencyRecords] (
    [ResidencyID] int IDENTITY(1,1) NOT NULL,
    [ElderlyID] int NOT NULL,
    [RequestID] int NOT NULL,
    [BedID] int NOT NULL,
    [AssignedBy] int NULL,
    [StartDate] datetime NOT NULL,
    [EndDate] datetime NULL,
    [Status] nvarchar(30) NOT NULL CONSTRAINT [DF_ResidencyRecords_Status] DEFAULT ('RESERVED'),
    [EndReason] nvarchar(500) NULL,
    [ReservedUntil] datetime NULL,
    [PlannedEndDate] date NOT NULL,
    [CheckedInAt] datetime NULL,
    [CheckedOutAt] datetime NULL,
    CONSTRAINT [PK_ResidencyRecords] PRIMARY KEY CLUSTERED ([ResidencyID]),
    CONSTRAINT [CK_ResidencyRecords_1] CHECK ([PlannedEndDate]>=CONVERT([date],[StartDate])),
    CONSTRAINT [CK_ResidencyRecords_2] CHECK ([EndDate] IS NULL OR [EndDate]>=[StartDate])
);

CREATE TABLE dbo.[Contracts] (
    [ContractID] int IDENTITY(1,1) NOT NULL,
    [RequestID] int NOT NULL,
    [CreatedBy] int NOT NULL,
    [ContractCode] nvarchar(50) NOT NULL,
    [StartDate] date NOT NULL,
    [EndDate] date NULL,
    [RoomFee] decimal(14,2) NOT NULL,
    [CareFee] decimal(14,2) NOT NULL,
    [Terms] nvarchar(max) NULL,
    [Status] nvarchar(30) NOT NULL CONSTRAINT [DF_Contracts_Status] DEFAULT ('DRAFT'),
    [ResidencyID] int NOT NULL,
    [ConfirmedAt] datetime NULL,
    [DocumentPath] nvarchar(500) NULL,
    [ApprovedBy] int NULL,
    [ApprovedAt] datetime2(7) NULL,
    [ApprovalNote] nvarchar(500) NULL,
    [SignedPdf] varbinary(max) NULL,
    CONSTRAINT [PK_Contracts] PRIMARY KEY CLUSTERED ([ContractID]),
    CONSTRAINT [UQ_Contracts_ContractCode] UNIQUE NONCLUSTERED ([ContractCode]),
    CONSTRAINT [CK_Contracts_1] CHECK ([EndDate] IS NULL OR [EndDate]>[StartDate]),
    CONSTRAINT [CK_Contracts_2] CHECK ([RoomFee]>=(0) AND [CareFee]>=(0))
);

CREATE TABLE dbo.[Invoices] (
    [InvoiceID] int IDENTITY(1,1) NOT NULL,
    [ContractID] int NOT NULL,
    [InvoiceCode] nvarchar(50) NOT NULL,
    [BillingMonth] date NOT NULL,
    [RoomFee] decimal(14,2) NOT NULL CONSTRAINT [DF_Invoices_RoomFee] DEFAULT ((0)),
    [CareFee] decimal(14,2) NOT NULL CONSTRAINT [DF_Invoices_CareFee] DEFAULT ((0)),
    [AdditionalFee] decimal(14,2) NOT NULL CONSTRAINT [DF_Invoices_AdditionalFee] DEFAULT ((0)),
    [Discount] decimal(14,2) NOT NULL CONSTRAINT [DF_Invoices_Discount] DEFAULT ((0)),
    [TotalAmount] AS ((([RoomFee]+[CareFee])+[AdditionalFee])-[Discount]),
    [DueDate] date NOT NULL,
    [CreatedAt] datetime NOT NULL CONSTRAINT [DF_Invoices_CreatedAt] DEFAULT (getdate()),
    [Status] nvarchar(30) NOT NULL CONSTRAINT [DF_Invoices_Status] DEFAULT ('UNPAID'),
    [CreatedBy] int NOT NULL,
    [InvoiceKind] varchar(12) NULL CONSTRAINT [DF_StayInvoiceKind] DEFAULT ('INITIAL'),
    [TransferRequestID] int NULL,
    [PeriodStart] date NULL,
    [PeriodEnd] date NULL,
    [HoldUntil] datetime2(7) NULL,
    CONSTRAINT [PK_Invoices] PRIMARY KEY CLUSTERED ([InvoiceID]),
    CONSTRAINT [UQ_Invoices_InvoiceCode] UNIQUE NONCLUSTERED ([InvoiceCode]),
    CONSTRAINT [CK_Invoices_1] CHECK ([RoomFee]>=(0) AND [CareFee]>=(0) AND [AdditionalFee]>=(0) AND [Discount]>=(0) AND [Discount]<=(([RoomFee]+[CareFee])+[AdditionalFee]))
);

CREATE TABLE dbo.[Payments] (
    [PaymentID] int IDENTITY(1,1) NOT NULL,
    [InvoiceID] int NOT NULL,
    [PaidBy] int NOT NULL,
    [TransactionCode] nvarchar(100) NOT NULL,
    [Amount] decimal(14,2) NOT NULL,
    [PaymentMethod] nvarchar(50) NOT NULL,
    [PaymentDate] datetime NOT NULL CONSTRAINT [DF_Payments_PaymentDate] DEFAULT (getdate()),
    [Status] nvarchar(30) NOT NULL CONSTRAINT [DF_Payments_Status] DEFAULT ('PENDING'),
    [GatewayTransactionCode] nvarchar(100) NULL,
    [VerifiedAt] datetime NULL,
    [GatewayName] nvarchar(100) NULL,
    [GatewayNote] nvarchar(500) NULL,
    CONSTRAINT [PK_Payments] PRIMARY KEY CLUSTERED ([PaymentID]),
    CONSTRAINT [UQ_Payments_TransactionCode] UNIQUE NONCLUSTERED ([TransactionCode]),
    CONSTRAINT [CK_Payments_1] CHECK ([Amount]>(0)),
    CONSTRAINT [CK_Payments_2] CHECK ([Status]='CANCELLED' OR [Status]='FAILED' OR [Status]='SUCCESS' OR [Status]='PENDING')
);

CREATE TABLE dbo.[TransferOffers] (
    [TransferID] int NOT NULL,
    [ContractID] int NOT NULL,
    [ResidencyID] int NOT NULL,
    [TargetBedID] int NOT NULL,
    [PreviousFee] decimal(14,2) NOT NULL,
    [RoomDifference] decimal(14,2) NOT NULL,
    [Vat] decimal(14,2) NOT NULL,
    [PeriodStart] date NOT NULL,
    [PeriodEnd] date NOT NULL,
    [HoldUntil] datetime2(7) NOT NULL,
    [AcceptedBy] int NULL,
    [AcceptedAt] datetime2(7) NULL,
    CONSTRAINT [PK_TransferOffers] PRIMARY KEY CLUSTERED ([TransferID]),
    CONSTRAINT [CK_TransferOffers_1] CHECK ([RoomDifference]>=(0)),
    CONSTRAINT [CK_TransferOffers_2] CHECK ([Vat]>=(0)),
    CONSTRAINT [CK_TransferOffers_3] CHECK ([PeriodStart]<[PeriodEnd] AND [HoldUntil]<=[PeriodEnd]),
    CONSTRAINT [CK_TransferOffers_4] CHECK ([AcceptedBy] IS NULL AND [AcceptedAt] IS NULL OR [AcceptedBy] IS NOT NULL AND [AcceptedAt] IS NOT NULL AND [AcceptedAt]<[HoldUntil])
);

CREATE TABLE dbo.[StayAnnex] (
    [ChangeID] int NOT NULL,
    [ContractID] int NOT NULL,
    [Kind] varchar(12) NOT NULL,
    [EffectiveAt] datetime2(7) NOT NULL,
    [ApprovedBy] int NOT NULL,
    [OldLocation] nvarchar(400) NULL,
    [NewLocation] nvarchar(400) NULL,
    [OldFee] decimal(14,2) NULL,
    [NewFee] decimal(14,2) NULL,
    [OldEnd] date NULL,
    [NewEnd] date NULL,
    [InvoiceID] int NULL,
    CONSTRAINT [PK_StayAnnex] PRIMARY KEY CLUSTERED ([ChangeID])
);

CREATE TABLE dbo.[StayAudit] (
    [EventID] bigint IDENTITY(1,1) NOT NULL,
    [RequestID] int NOT NULL,
    [ActorID] int NULL,
    [ActionName] nvarchar(60) NOT NULL,
    [Detail] nvarchar(1000) NULL,
    [OccurredAt] datetime2(7) NOT NULL CONSTRAINT [DF_StayAudit_OccurredAt] DEFAULT (sysdatetime()),
    CONSTRAINT [PK_StayAudit] PRIMARY KEY CLUSTERED ([EventID])
);

CREATE TABLE dbo.[StayRefund] (
    [RefundID] int IDENTITY(1,1) NOT NULL,
    [InvoiceID] int NOT NULL,
    [Amount] decimal(14,2) NOT NULL,
    [Reason] nvarchar(500) NOT NULL,
    [ApprovedBy] int NOT NULL,
    [ApprovedAt] datetime2(7) NULL CONSTRAINT [DF_StayRefund_ApprovedAt] DEFAULT (sysdatetime()),
    [Reference] nvarchar(100) NULL,
    [PaidBy] int NULL,
    [PaidAt] datetime2(7) NULL,
    CONSTRAINT [PK_StayRefund] PRIMARY KEY CLUSTERED ([RefundID]),
    CONSTRAINT [CK_StayRefund_1] CHECK ([Amount]>(0))
);

CREATE TABLE dbo.[ShiftAssignments] (
    [AssignmentID] int IDENTITY(1,1) NOT NULL,
    [EmployeeID] int NOT NULL,
    [ShiftName] nvarchar(80) NOT NULL,
    [StartTime] time(7) NOT NULL,
    [EndTime] time(7) NOT NULL,
    [FloorID] int NULL,
    [AssignedBy] int NOT NULL,
    [WorkDate] date NOT NULL,
    [Status] nvarchar(30) NOT NULL CONSTRAINT [DF_ShiftAssignments_Status] DEFAULT ('SCHEDULED'),
    CONSTRAINT [PK_ShiftAssignments] PRIMARY KEY CLUSTERED ([AssignmentID]),
    CONSTRAINT [UQ_ShiftAssignments_EmployeeID_ShiftName_WorkDate] UNIQUE NONCLUSTERED ([EmployeeID], [ShiftName], [WorkDate])
);

CREATE TABLE dbo.[CarePlans] (
    [CarePlanID] int IDENTITY(1,1) NOT NULL,
    [ElderlyID] int NOT NULL,
    [CreatedBy] int NOT NULL,
    [PlanName] nvarchar(150) NOT NULL,
    [Description] nvarchar(max) NULL,
    [StartDate] date NOT NULL,
    [EndDate] date NULL,
    [Status] nvarchar(30) NOT NULL CONSTRAINT [DF_CarePlans_Status] DEFAULT ('DRAFT'),
    [ConfirmedBy] int NULL,
    [ConfirmedAt] datetime2(7) NULL,
    [PreviousPlanID] int NULL,
    [FeedbackBy] int NULL,
    [HasAdditionalFeedback] bit NULL,
    [FamilyFeedback] nvarchar(max) NULL,
    [FeedbackAt] datetime2(7) NULL,
    CONSTRAINT [PK_CarePlans] PRIMARY KEY CLUSTERED ([CarePlanID]),
    CONSTRAINT [CK_CarePlans_1] CHECK ([EndDate] IS NULL OR [EndDate]>=[StartDate]),
    CONSTRAINT [CK_CarePlans_2] CHECK ([HasAdditionalFeedback] IS NULL OR [HasAdditionalFeedback]=(0) OR [FamilyFeedback] IS NOT NULL)
);

CREATE TABLE dbo.[CareTasks] (
    [TaskID] int IDENTITY(1,1) NOT NULL,
    [CarePlanID] int NOT NULL,
    [AssignedEmployeeID] int NULL,
    [TaskName] nvarchar(150) NOT NULL,
    [TaskType] nvarchar(30) NOT NULL,
    [Description] nvarchar(max) NULL,
    [ScheduledTime] datetime NOT NULL,
    [Status] nvarchar(30) NOT NULL CONSTRAINT [DF_CareTasks_Status] DEFAULT ('PENDING'),
    [PerformedAt] datetime NULL,
    [ReportedAt] datetime NULL,
    [Result] nvarchar(max) NULL,
    [FailureReason] nvarchar(500) NULL,
    [AssignmentID] int NULL,
    [DiaryStatus] nvarchar(20) NOT NULL CONSTRAINT [DF_CareTasks_DiaryStatus] DEFAULT ('NOT_REPORTED'),
    [ReviewedBy] int NULL,
    [ReviewedAt] datetime2(7) NULL,
    [ReviewNotes] nvarchar(1000) NULL,
    [CareCategory] nvarchar(30) NOT NULL CONSTRAINT [DF_CareTasks_CareCategory] DEFAULT ('OTHER'),
    [StartedAt] datetime2(7) NULL,
    [Notes] nvarchar(1000) NULL,
    [IncidentOccurred] bit NOT NULL CONSTRAINT [DF_CareTasks_IncidentOccurred] DEFAULT ((0)),
    [ReminderSentAt] datetime2(7) NULL,
    CONSTRAINT [PK_CareTasks] PRIMARY KEY CLUSTERED ([TaskID]),
    CONSTRAINT [CK_CareTasks_1] CHECK ([Status]<>'NOT_COMPLETED' OR [FailureReason] IS NOT NULL),
    CONSTRAINT [CK_CareTasks_CareCategory] CHECK ([CareCategory]='OTHER' OR [CareCategory]='MENTAL' OR [CareCategory]='HEALTH' OR [CareCategory]='MEDICATION' OR [CareCategory]='REST' OR [CareCategory]='RECREATION' OR [CareCategory]='EXERCISE' OR [CareCategory]='MOBILITY' OR [CareCategory]='PERSONAL_CARE' OR [CareCategory]='MEAL'),
    CONSTRAINT [CK_CareTasks_DiaryStatus] CHECK ([DiaryStatus]='PUBLISHED' OR [DiaryStatus]='RETURNED' OR [DiaryStatus]='PENDING_REVIEW' OR [DiaryStatus]='NOT_REPORTED'),
    CONSTRAINT [CK_CareTasks_Status] CHECK (Status IN ('PENDING','IN_PROGRESS','COMPLETED','NOT_COMPLETED','DEFERRED','CANCELLED'))
);

CREATE TABLE dbo.[DailyResidentDiaries] (
    [DiaryID] int IDENTITY(1,1) NOT NULL,
    [ElderlyID] int NOT NULL,
    [DiaryDate] date NOT NULL,
    [Status] nvarchar(20) NOT NULL CONSTRAINT [DF_DailyResidentDiaries_Status] DEFAULT ('DRAFT'),
    [MealsSummary] nvarchar(max) NULL,
    [PersonalCareSummary] nvarchar(max) NULL,
    [MobilitySummary] nvarchar(max) NULL,
    [ExerciseSummary] nvarchar(max) NULL,
    [RecreationSummary] nvarchar(max) NULL,
    [RestSummary] nvarchar(max) NULL,
    [MedicationSummary] nvarchar(max) NULL,
    [HealthSummary] nvarchar(max) NULL,
    [MentalSummary] nvarchar(max) NULL,
    [OtherSummary] nvarchar(max) NULL,
    [IncompleteTasksSummary] nvarchar(max) NULL,
    [IncidentsSummary] nvarchar(max) NULL,
    [StaffNotesSummary] nvarchar(max) NULL,
    [FamilyFeedbackJson] nvarchar(max) NOT NULL CONSTRAINT [DF_DailyResidentDiaries_FamilyFeedbackJson] DEFAULT (N'[]'),
    [ManagerReviewNotes] nvarchar(1000) NULL,
    [CreatedAt] datetime2(7) NOT NULL CONSTRAINT [DF_DailyResidentDiaries_CreatedAt] DEFAULT (sysdatetime()),
    [SubmittedAt] datetime2(7) NULL,
    [RevisionRequestedAt] datetime2(7) NULL,
    [StaffEditedAt] datetime2(7) NULL,
    [ApprovedBy] int NULL,
    [ApprovedAt] datetime2(7) NULL,
    [PublishedAt] datetime2(7) NULL,
    CONSTRAINT [PK_DailyResidentDiaries] PRIMARY KEY CLUSTERED ([DiaryID]),
    CONSTRAINT [UQ_DailyResidentDiaries_ResidentDate] UNIQUE NONCLUSTERED ([ElderlyID], [DiaryDate]),
    CONSTRAINT [CK_DailyResidentDiaries_FamilyFeedbackJson] CHECK (isjson([FamilyFeedbackJson])=(1)),
    CONSTRAINT [CK_DailyResidentDiaries_Status] CHECK ([Status]='PUBLISHED' OR [Status]='APPROVED' OR [Status]='REVISION_REQUIRED' OR [Status]='PENDING_REVIEW' OR [Status]='DRAFT')
);

CREATE TABLE dbo.[HealthRecords] (
    [HealthRecordID] int IDENTITY(1,1) NOT NULL,
    [ElderlyID] int NOT NULL,
    [ImportedBy] int NOT NULL,
    [HeartRate] decimal(6,2) NULL,
    [SystolicBP] decimal(6,2) NULL,
    [DiastolicBP] decimal(6,2) NULL,
    [SpO2] decimal(5,2) NULL,
    [Temperature] decimal(5,2) NULL,
    [BloodGlucose] decimal(7,2) NULL,
    [MeasuredAt] datetime NOT NULL,
    [ImportedAt] datetime NOT NULL CONSTRAINT [DF_HealthRecords_ImportedAt] DEFAULT (getdate()),
    [SourceFileName] nvarchar(255) NOT NULL,
    CONSTRAINT [PK_HealthRecords] PRIMARY KEY CLUSTERED ([HealthRecordID]),
    CONSTRAINT [UQ_HealthRecords_ElderlyID_MeasuredAt] UNIQUE NONCLUSTERED ([ElderlyID], [MeasuredAt]),
    CONSTRAINT [CK_HealthRecords_1] CHECK ([SpO2]>=(0) AND [SpO2]<=(100)),
    CONSTRAINT [CK_HealthRecords_2] CHECK ([HeartRate]>=(0) AND [SystolicBP]>=(0) AND [DiastolicBP]>=(0) AND [BloodGlucose]>=(0))
);

CREATE TABLE dbo.[MedicalRecords] (
    [MedicalRecordID] int IDENTITY(1,1) NOT NULL,
    [ElderlyID] int NOT NULL,
    [DoctorID] int NULL,
    [ExaminationDate] datetime NULL,
    [Symptoms] nvarchar(max) NULL,
    [Diagnosis] nvarchar(max) NULL,
    [TreatmentPlan] nvarchar(max) NULL,
    [ScheduledAt] datetime NOT NULL,
    [ExaminationType] nvarchar(20) NOT NULL CONSTRAINT [DF_MedicalRecords_ExaminationType] DEFAULT ('PERIODIC'),
    [Status] nvarchar(30) NOT NULL CONSTRAINT [DF_MedicalRecords_Status] DEFAULT ('SCHEDULED'),
    [CareRecommendation] nvarchar(max) NULL,
    [StartedAt] datetime2(0) NULL,
    [FollowUpOfID] int NULL,
    CONSTRAINT [PK_MedicalRecords] PRIMARY KEY CLUSTERED ([MedicalRecordID]),
    CONSTRAINT [CK_MedicalRecords_ExaminationType] CHECK (ExaminationType IN ('INITIAL','PERIODIC','ADDITIONAL','FOLLOW_UP'))
);

CREATE TABLE dbo.[Prescriptions] (
    [PrescriptionID] int IDENTITY(1,1) NOT NULL,
    [MedicalRecordID] int NOT NULL,
    [MedicineName] nvarchar(150) NOT NULL,
    [Dosage] nvarchar(100) NOT NULL,
    [Frequency] nvarchar(100) NOT NULL,
    [Instructions] nvarchar(max) NULL,
    [StartDate] date NOT NULL,
    [EndDate] date NOT NULL,
    [Status] nvarchar(30) NOT NULL CONSTRAINT [DF_Prescriptions_Status] DEFAULT ('ACTIVE'),
    [AdministrationRoute] nvarchar(30) NOT NULL,
    [Strength] nvarchar(100) NULL,
    [StockUnit] nvarchar(30) NOT NULL,
    [FamilyConfirmedBy] int NULL,
    [FamilyConfirmedAt] datetime2(7) NULL,
    [ClarificationRequest] nvarchar(max) NULL,
    [ClarificationResponse] nvarchar(max) NULL,
    CONSTRAINT [PK_Prescriptions] PRIMARY KEY CLUSTERED ([PrescriptionID]),
    CONSTRAINT [CK_Prescriptions_1] CHECK ([EndDate]>=[StartDate])
);

CREATE TABLE dbo.[MedicineTransactions] (
    [ReceiptID] int IDENTITY(1,1) NOT NULL,
    [PrescriptionID] int NOT NULL,
    [SuppliedBy] int NULL,
    [ReceivedBy] int NOT NULL,
    [Quantity] decimal(12,3) NOT NULL,
    [ExpiryDate] date NULL,
    [ReceivedAt] datetime2(7) NOT NULL CONSTRAINT [DF_MedicineTransactions_ReceivedAt] DEFAULT (sysdatetime()),
    [VerificationStatus] nvarchar(20) NOT NULL,
    [Notes] nvarchar(500) NULL,
    [TransactionType] nvarchar(20) NOT NULL CONSTRAINT [DF_MedicineTransactions_TransactionType] DEFAULT ('RECEIPT'),
    CONSTRAINT [PK_MedicineTransactions] PRIMARY KEY CLUSTERED ([ReceiptID]),
    CONSTRAINT [CK_MedicineTransactions_1] CHECK ([Quantity]<>(0)),
    CONSTRAINT [CK_MedicineTransactions_2] CHECK ([VerificationStatus]='REJECTED' OR [VerificationStatus]='ACCEPTED'),
    CONSTRAINT [CK_MedicineTransactions_3] CHECK ([TransactionType]='RECEIPT' AND [Quantity]>(0) AND [SuppliedBy] IS NOT NULL AND [ExpiryDate] IS NOT NULL OR [TransactionType]='ADJUSTMENT' AND [Notes] IS NOT NULL AND [VerificationStatus]='ACCEPTED')
);

CREATE TABLE dbo.[MedicationSchedules] (
    [ScheduleID] int IDENTITY(1,1) NOT NULL,
    [PrescriptionID] int NOT NULL,
    [AdministeredBy] int NULL,
    [ScheduledTime] datetime NOT NULL,
    [AdministeredAt] datetime NULL,
    [ActualDosage] nvarchar(100) NULL,
    [Status] nvarchar(30) NOT NULL CONSTRAINT [DF_MedicationSchedules_Status] DEFAULT ('PENDING'),
    [Notes] nvarchar(max) NULL,
    [TaskID] int NULL,
    [QuantityUsed] decimal(12,3) NOT NULL CONSTRAINT [DF_MedicationSchedules_QuantityUsed] DEFAULT ((0)),
    CONSTRAINT [PK_MedicationSchedules] PRIMARY KEY CLUSTERED ([ScheduleID]),
    CONSTRAINT [UQ_MedicationSchedules_PrescriptionID_ScheduledTime] UNIQUE NONCLUSTERED ([PrescriptionID], [ScheduledTime]),
    CONSTRAINT [CK_MedicationSchedules_1] CHECK ([QuantityUsed]>=(0))
);

CREATE TABLE dbo.[Equipment] (
    [EquipmentID] int IDENTITY(1,1) NOT NULL,
    [RoomID] int NULL,
    [EquipmentName] nvarchar(150) NOT NULL,
    [Category] nvarchar(80) NULL,
    [Status] nvarchar(30) NOT NULL CONSTRAINT [DF_Equipment_Status] DEFAULT ('AVAILABLE'),
    [FloorID] int NULL,
    [Manufacturer] nvarchar(120) NULL,
    [Model] nvarchar(120) NULL,
    [SerialNumber] nvarchar(100) NULL,
    [PurchaseDate] date NULL,
    [WarrantyExpiry] date NULL,
    CONSTRAINT [PK_Equipment] PRIMARY KEY CLUSTERED ([EquipmentID]),
    CONSTRAINT [CK_Equipment_OneLocation] CHECK (RoomID IS NULL OR FloorID IS NULL)
);

CREATE TABLE dbo.[Incidents] (
    [IncidentID] int IDENTITY(1,1) NOT NULL,
    [ElderlyID] int NULL,
    [ReportedBy] int NOT NULL,
    [HandledBy] int NULL,
    [IncidentType] nvarchar(80) NOT NULL,
    [Severity] nvarchar(30) NULL,
    [Description] nvarchar(max) NOT NULL,
    [IncidentTime] datetime NOT NULL,
    [Resolution] nvarchar(max) NULL,
    [ResolvedAt] datetime NULL,
    [Status] nvarchar(30) NOT NULL CONSTRAINT [DF_Incidents_Status] DEFAULT ('OPEN'),
    [Category] nvarchar(20) NOT NULL CONSTRAINT [DF_Incidents_Category] DEFAULT ('HEALTH'),
    [EquipmentID] int NULL,
    [RoomID] int NULL,
    CONSTRAINT [PK_Incidents] PRIMARY KEY CLUSTERED ([IncidentID]),
    CONSTRAINT [CK_Incidents_1] CHECK ([Category]='HEALTH' AND [ElderlyID] IS NOT NULL OR [Category]='MAINTENANCE' AND ([EquipmentID] IS NOT NULL OR [RoomID] IS NOT NULL))
);

CREATE TABLE dbo.[FamilyAppointments] (
    [AppointmentID] int IDENTITY(1,1) NOT NULL,
    [FamilyUserID] int NOT NULL,
    [ElderlyID] int NOT NULL,
    [StaffID] int NULL,
    [RequestedAt] datetime NOT NULL CONSTRAINT [DF_FamilyAppointments_RequestedAt] DEFAULT (getdate()),
    [ScheduledAt] datetime NULL,
    [DurationMinutes] int NULL,
    [ConfirmedAt] datetime NULL,
    [SessionCode] nvarchar(100) NULL,
    [StartedAt] datetime NULL,
    [EndedAt] datetime NULL,
    [Status] nvarchar(30) NOT NULL CONSTRAINT [DF_FamilyAppointments_Status] DEFAULT ('PENDING'),
    [ElderlyConsent] bit NULL,
    [AppointmentType] nvarchar(20) NOT NULL CONSTRAINT [DF_FamilyAppointments_AppointmentType] DEFAULT ('VIDEO_CALL'),
    [ReviewedBy] int NULL,
    [ReviewedAt] datetime NULL,
    [ReviewNote] nvarchar(max) NULL,
    [VisitorCount] int NULL,
    [Purpose] nvarchar(255) NULL,
    CONSTRAINT [PK_FamilyAppointments] PRIMARY KEY CLUSTERED ([AppointmentID]),
    CONSTRAINT [CK_FamilyAppointments_1] CHECK ([AppointmentType]='VIDEO_CALL' OR [AppointmentType]='VISIT'),
    CONSTRAINT [CK_FamilyAppointments_2] CHECK ([DurationMinutes] IS NULL OR [DurationMinutes]>(0)),
    CONSTRAINT [CK_FamilyAppointments_3] CHECK ([VisitorCount]>(0))
);

CREATE TABLE dbo.[Notifications] (
    [NotificationID] int IDENTITY(1,1) NOT NULL,
    [UserID] int NOT NULL,
    [Title] nvarchar(200) NOT NULL,
    [Content] nvarchar(max) NOT NULL,
    [NotificationType] nvarchar(50) NOT NULL,
    [IsRead] bit NOT NULL CONSTRAINT [DF_Notifications_IsRead] DEFAULT ((0)),
    [CreatedAt] datetime NOT NULL CONSTRAINT [DF_Notifications_CreatedAt] DEFAULT (getdate()),
    CONSTRAINT [PK_Notifications] PRIMARY KEY CLUSTERED ([NotificationID])
);

CREATE TABLE dbo.[PasswordResetTokens] (
    [UserID] int NOT NULL,
    [TokenHash] char(64) NOT NULL,
    [CredentialStamp] char(64) NOT NULL,
    [RequestedAt] datetime2(7) NOT NULL CONSTRAINT [DF_PasswordResetTokens_RequestedAt] DEFAULT (sysutcdatetime()),
    [ExpiresAt] datetime2(7) NOT NULL,
    [Attempts] int NOT NULL CONSTRAINT [DF_PasswordResetTokens_Attempts] DEFAULT ((0)),
    [ChallengeHash] char(64) NULL,
    CONSTRAINT [PK_PasswordResetTokens] PRIMARY KEY CLUSTERED ([UserID]),
    CONSTRAINT [UQ_PasswordResetTokens_TokenHash] UNIQUE NONCLUSTERED ([TokenHash])
);

-- 2. Chỉ mục và khóa ngoại. Các ràng buộc luôn được bật khi nạp dữ liệu.
CREATE UNIQUE NONCLUSTERED INDEX [UQ_Beds_BedCode] ON dbo.[Beds] ([BedCode]) WHERE ([BedCode] IS NOT NULL AND [Status]<>N'INACTIVE');
CREATE NONCLUSTERED INDEX [IX_CareTasks_DiaryStatus_ReportedAt] ON dbo.[CareTasks] ([DiaryStatus], [ReportedAt]) INCLUDE ([CarePlanID], [AssignedEmployeeID], [TaskName], [TaskType], [ScheduledTime], [Status]);
CREATE NONCLUSTERED INDEX [IX_DailyResidentDiaries_Status_Date] ON dbo.[DailyResidentDiaries] ([Status], [DiaryDate] DESC) INCLUDE ([ElderlyID], [SubmittedAt], [PublishedAt]);
CREATE UNIQUE NONCLUSTERED INDEX [UX_Equipment_SerialNumber] ON dbo.[Equipment] ([SerialNumber]) WHERE SerialNumber IS NOT NULL;
CREATE UNIQUE NONCLUSTERED INDEX [UX_StayCycle] ON dbo.[Invoices] ([ContractID], [PeriodStart]) WHERE ([InvoiceKind]='MONTHLY');
CREATE UNIQUE NONCLUSTERED INDEX [UX_StayTransfer] ON dbo.[Invoices] ([TransferRequestID]) WHERE ([TransferRequestID] IS NOT NULL);
CREATE UNIQUE NONCLUSTERED INDEX [UX_StayInitial] ON dbo.[Invoices] ([ContractID]) WHERE ([InvoiceKind]='INITIAL' AND [Status]<>'CANCELLED');
CREATE NONCLUSTERED INDEX [IX_StayAudit] ON dbo.[StayAudit] ([RequestID], [EventID] DESC);
CREATE UNIQUE NONCLUSTERED INDEX [UX_StayRefundReference] ON dbo.[StayRefund] ([Reference]) WHERE ([Reference] IS NOT NULL);
CREATE UNIQUE NONCLUSTERED INDEX [UX_StayRefundOpen] ON dbo.[StayRefund] ([InvoiceID]) WHERE ([PaidAt] IS NULL);

ALTER TABLE dbo.[AdmissionRequests] ADD CONSTRAINT [FK_AdmissionRequests_CompanionRequestID] FOREIGN KEY ([CompanionRequestID])
    REFERENCES dbo.[AdmissionRequests] ([RequestID]);
ALTER TABLE dbo.[AdmissionRequests] ADD CONSTRAINT [FK_AdmissionRequests_ElderlyID] FOREIGN KEY ([ElderlyID])
    REFERENCES dbo.[ElderlyProfiles] ([ElderlyID]);
ALTER TABLE dbo.[AdmissionRequests] ADD CONSTRAINT [FK_AdmissionRequests_FamilyUserID] FOREIGN KEY ([FamilyUserID])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[AdmissionRequests] ADD CONSTRAINT [FK_AdmissionRequests_OriginalRequestID] FOREIGN KEY ([OriginalRequestID])
    REFERENCES dbo.[AdmissionRequests] ([RequestID]);
ALTER TABLE dbo.[AdmissionRequests] ADD CONSTRAINT [FK_AdmissionRequests_ProcessedBy] FOREIGN KEY ([ProcessedBy])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[AdmissionRequests] ADD CONSTRAINT [FK_AdmissionRequests_RegisteredBy] FOREIGN KEY ([RegisteredBy])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[AdmissionRequests] ADD CONSTRAINT [FK_AdmissionRequests_RequestedBedID] FOREIGN KEY ([RequestedBedID])
    REFERENCES dbo.[Beds] ([BedID]);
ALTER TABLE dbo.[AdmissionRequests] ADD CONSTRAINT [FK_AdmissionRequests_ReviewedBy] FOREIGN KEY ([ReviewedBy])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[AdmissionRequests] ADD CONSTRAINT [FK_AdmissionRequests_RoomTypeID] FOREIGN KEY ([RoomTypeID])
    REFERENCES dbo.[RoomTypes] ([RoomTypeID]);
ALTER TABLE dbo.[AdmissionRequests] ADD CONSTRAINT [FK_AdmissionRequests_TransferApprover] FOREIGN KEY ([TransferApprover])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[AdmissionRequests] ADD CONSTRAINT [FK_AdmissionRequests_FamilyUserID_ElderlyID] FOREIGN KEY ([FamilyUserID], [ElderlyID])
    REFERENCES dbo.[FamilyRelationships] ([FamilyUserID], [ElderlyID]);
ALTER TABLE dbo.[Beds] ADD CONSTRAINT [FK_Beds_RoomID] FOREIGN KEY ([RoomID])
    REFERENCES dbo.[Rooms] ([RoomID]);
ALTER TABLE dbo.[CarePlans] ADD CONSTRAINT [FK_CarePlans_ConfirmedBy] FOREIGN KEY ([ConfirmedBy])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[CarePlans] ADD CONSTRAINT [FK_CarePlans_CreatedBy] FOREIGN KEY ([CreatedBy])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[CarePlans] ADD CONSTRAINT [FK_CarePlans_ElderlyID] FOREIGN KEY ([ElderlyID])
    REFERENCES dbo.[ElderlyProfiles] ([ElderlyID]);
ALTER TABLE dbo.[CarePlans] ADD CONSTRAINT [FK_CarePlans_FeedbackBy] FOREIGN KEY ([FeedbackBy])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[CarePlans] ADD CONSTRAINT [FK_CarePlans_PreviousPlanID] FOREIGN KEY ([PreviousPlanID])
    REFERENCES dbo.[CarePlans] ([CarePlanID]);
ALTER TABLE dbo.[CareTasks] ADD CONSTRAINT [FK_CareTasks_AssignmentID] FOREIGN KEY ([AssignmentID])
    REFERENCES dbo.[ShiftAssignments] ([AssignmentID]);
ALTER TABLE dbo.[CareTasks] ADD CONSTRAINT [FK_CareTasks_AssignedEmployeeID] FOREIGN KEY ([AssignedEmployeeID])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[CareTasks] ADD CONSTRAINT [FK_CareTasks_CarePlanID] FOREIGN KEY ([CarePlanID])
    REFERENCES dbo.[CarePlans] ([CarePlanID]);
ALTER TABLE dbo.[CareTasks] ADD CONSTRAINT [FK_CareTasks_DiaryReviewedBy] FOREIGN KEY ([ReviewedBy])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[Contracts] ADD CONSTRAINT [FK_Contracts_ApprovedBy] FOREIGN KEY ([ApprovedBy])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[Contracts] ADD CONSTRAINT [FK_Contracts_CreatedBy] FOREIGN KEY ([CreatedBy])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[Contracts] ADD CONSTRAINT [FK_Contracts_RequestID] FOREIGN KEY ([RequestID])
    REFERENCES dbo.[AdmissionRequests] ([RequestID]);
ALTER TABLE dbo.[Contracts] ADD CONSTRAINT [FK_Contracts_ResidencyID] FOREIGN KEY ([ResidencyID])
    REFERENCES dbo.[ResidencyRecords] ([ResidencyID]);
ALTER TABLE dbo.[DailyResidentDiaries] ADD CONSTRAINT [FK_DailyResidentDiaries_ApprovedBy] FOREIGN KEY ([ApprovedBy])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[DailyResidentDiaries] ADD CONSTRAINT [FK_DailyResidentDiaries_Elderly] FOREIGN KEY ([ElderlyID])
    REFERENCES dbo.[ElderlyProfiles] ([ElderlyID]);
ALTER TABLE dbo.[ElderlyProfiles] ADD CONSTRAINT [FK_ElderlyProfiles_UserID] FOREIGN KEY ([UserID])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[Equipment] ADD CONSTRAINT [FK_Equipment_RoomID] FOREIGN KEY ([RoomID])
    REFERENCES dbo.[Rooms] ([RoomID]);
ALTER TABLE dbo.[Equipment] ADD CONSTRAINT [FK_Equipment_FacilityLocations] FOREIGN KEY ([FloorID])
    REFERENCES dbo.[FacilityLocations] ([FloorID]);
ALTER TABLE dbo.[FamilyAppointments] ADD CONSTRAINT [FK_FamilyAppointments_ElderlyID] FOREIGN KEY ([ElderlyID])
    REFERENCES dbo.[ElderlyProfiles] ([ElderlyID]);
ALTER TABLE dbo.[FamilyAppointments] ADD CONSTRAINT [FK_FamilyAppointments_FamilyUserID] FOREIGN KEY ([FamilyUserID])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[FamilyAppointments] ADD CONSTRAINT [FK_FamilyAppointments_ReviewedBy] FOREIGN KEY ([ReviewedBy])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[FamilyAppointments] ADD CONSTRAINT [FK_FamilyAppointments_StaffID] FOREIGN KEY ([StaffID])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[FamilyAppointments] ADD CONSTRAINT [FK_FamilyAppointments_FamilyUserID_ElderlyID] FOREIGN KEY ([FamilyUserID], [ElderlyID])
    REFERENCES dbo.[FamilyRelationships] ([FamilyUserID], [ElderlyID]);
ALTER TABLE dbo.[FamilyRelationships] ADD CONSTRAINT [FK_FamilyRelationships_ElderlyID] FOREIGN KEY ([ElderlyID])
    REFERENCES dbo.[ElderlyProfiles] ([ElderlyID]);
ALTER TABLE dbo.[FamilyRelationships] ADD CONSTRAINT [FK_FamilyRelationships_FamilyUserID] FOREIGN KEY ([FamilyUserID])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[FamilyRelationships] ADD CONSTRAINT [FK_FamilyRelationships_VerifiedBy] FOREIGN KEY ([VerifiedBy])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[HealthRecords] ADD CONSTRAINT [FK_HealthRecords_ElderlyID] FOREIGN KEY ([ElderlyID])
    REFERENCES dbo.[ElderlyProfiles] ([ElderlyID]);
ALTER TABLE dbo.[HealthRecords] ADD CONSTRAINT [FK_HealthRecords_ImportedBy] FOREIGN KEY ([ImportedBy])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[Incidents] ADD CONSTRAINT [FK_Incidents_ElderlyID] FOREIGN KEY ([ElderlyID])
    REFERENCES dbo.[ElderlyProfiles] ([ElderlyID]);
ALTER TABLE dbo.[Incidents] ADD CONSTRAINT [FK_Incidents_EquipmentID] FOREIGN KEY ([EquipmentID])
    REFERENCES dbo.[Equipment] ([EquipmentID]);
ALTER TABLE dbo.[Incidents] ADD CONSTRAINT [FK_Incidents_HandledBy] FOREIGN KEY ([HandledBy])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[Incidents] ADD CONSTRAINT [FK_Incidents_ReportedBy] FOREIGN KEY ([ReportedBy])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[Incidents] ADD CONSTRAINT [FK_Incidents_RoomID] FOREIGN KEY ([RoomID])
    REFERENCES dbo.[Rooms] ([RoomID]);
ALTER TABLE dbo.[Invoices] ADD CONSTRAINT [FK_Invoices_ContractID] FOREIGN KEY ([ContractID])
    REFERENCES dbo.[Contracts] ([ContractID]);
ALTER TABLE dbo.[Invoices] ADD CONSTRAINT [FK_Invoices_CreatedBy] FOREIGN KEY ([CreatedBy])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[Invoices] ADD CONSTRAINT [FK_Invoices_TransferRequestID] FOREIGN KEY ([TransferRequestID])
    REFERENCES dbo.[AdmissionRequests] ([RequestID]);
ALTER TABLE dbo.[MedicalRecords] ADD CONSTRAINT [FK_MedicalRecords_DoctorID] FOREIGN KEY ([DoctorID])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[MedicalRecords] ADD CONSTRAINT [FK_MedicalRecords_ElderlyID] FOREIGN KEY ([ElderlyID])
    REFERENCES dbo.[ElderlyProfiles] ([ElderlyID]);
ALTER TABLE dbo.[MedicalRecords] ADD CONSTRAINT [FK_MedicalRecords_FollowUpOf] FOREIGN KEY ([FollowUpOfID])
    REFERENCES dbo.[MedicalRecords] ([MedicalRecordID]);
ALTER TABLE dbo.[MedicationSchedules] ADD CONSTRAINT [FK_MedicationSchedules_AdministeredBy] FOREIGN KEY ([AdministeredBy])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[MedicationSchedules] ADD CONSTRAINT [FK_MedicationSchedules_PrescriptionID] FOREIGN KEY ([PrescriptionID])
    REFERENCES dbo.[Prescriptions] ([PrescriptionID]);
ALTER TABLE dbo.[MedicationSchedules] ADD CONSTRAINT [FK_MedicationSchedules_TaskID] FOREIGN KEY ([TaskID])
    REFERENCES dbo.[CareTasks] ([TaskID]);
ALTER TABLE dbo.[MedicineTransactions] ADD CONSTRAINT [FK_MedicineTransactions_PrescriptionID] FOREIGN KEY ([PrescriptionID])
    REFERENCES dbo.[Prescriptions] ([PrescriptionID]);
ALTER TABLE dbo.[MedicineTransactions] ADD CONSTRAINT [FK_MedicineTransactions_ReceivedBy] FOREIGN KEY ([ReceivedBy])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[MedicineTransactions] ADD CONSTRAINT [FK_MedicineTransactions_SuppliedBy] FOREIGN KEY ([SuppliedBy])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[Notifications] ADD CONSTRAINT [FK_Notifications_UserID] FOREIGN KEY ([UserID])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[PasswordResetTokens] ADD CONSTRAINT [FK_PasswordResetTokens_UserID] FOREIGN KEY ([UserID])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[Payments] ADD CONSTRAINT [FK_Payments_InvoiceID] FOREIGN KEY ([InvoiceID])
    REFERENCES dbo.[Invoices] ([InvoiceID]);
ALTER TABLE dbo.[Payments] ADD CONSTRAINT [FK_Payments_PaidBy] FOREIGN KEY ([PaidBy])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[Prescriptions] ADD CONSTRAINT [FK_Prescriptions_FamilyConfirmedBy] FOREIGN KEY ([FamilyConfirmedBy])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[Prescriptions] ADD CONSTRAINT [FK_Prescriptions_MedicalRecordID] FOREIGN KEY ([MedicalRecordID])
    REFERENCES dbo.[MedicalRecords] ([MedicalRecordID]);
ALTER TABLE dbo.[RequestServices] ADD CONSTRAINT [FK_RequestServices_RequestID] FOREIGN KEY ([RequestID])
    REFERENCES dbo.[AdmissionRequests] ([RequestID]);
ALTER TABLE dbo.[RequestServices] ADD CONSTRAINT [FK_RequestServices_ServiceID] FOREIGN KEY ([ServiceID])
    REFERENCES dbo.[Services] ([ServiceID]);
ALTER TABLE dbo.[ResidencyRecords] ADD CONSTRAINT [FK_ResidencyRecords_AssignedBy] FOREIGN KEY ([AssignedBy])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[ResidencyRecords] ADD CONSTRAINT [FK_ResidencyRecords_BedID] FOREIGN KEY ([BedID])
    REFERENCES dbo.[Beds] ([BedID]);
ALTER TABLE dbo.[ResidencyRecords] ADD CONSTRAINT [FK_ResidencyRecords_ElderlyID] FOREIGN KEY ([ElderlyID])
    REFERENCES dbo.[ElderlyProfiles] ([ElderlyID]);
ALTER TABLE dbo.[ResidencyRecords] ADD CONSTRAINT [FK_ResidencyRecords_RequestID_ElderlyID] FOREIGN KEY ([RequestID], [ElderlyID])
    REFERENCES dbo.[AdmissionRequests] ([RequestID], [ElderlyID]);
ALTER TABLE dbo.[Rooms] ADD CONSTRAINT [FK_Rooms_FloorID] FOREIGN KEY ([FloorID])
    REFERENCES dbo.[FacilityLocations] ([FloorID]);
ALTER TABLE dbo.[Rooms] ADD CONSTRAINT [FK_Rooms_RoomTypeID] FOREIGN KEY ([RoomTypeID])
    REFERENCES dbo.[RoomTypes] ([RoomTypeID]);
ALTER TABLE dbo.[ShiftAssignments] ADD CONSTRAINT [FK_ShiftAssignments_AssignedBy] FOREIGN KEY ([AssignedBy])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[ShiftAssignments] ADD CONSTRAINT [FK_ShiftAssignments_EmployeeID] FOREIGN KEY ([EmployeeID])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[ShiftAssignments] ADD CONSTRAINT [FK_ShiftAssignments_FloorID] FOREIGN KEY ([FloorID])
    REFERENCES dbo.[FacilityLocations] ([FloorID]);
ALTER TABLE dbo.[StayAnnex] ADD CONSTRAINT [FK_StayAnnex_ApprovedBy] FOREIGN KEY ([ApprovedBy])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[StayAnnex] ADD CONSTRAINT [FK_StayAnnex_ChangeID] FOREIGN KEY ([ChangeID])
    REFERENCES dbo.[AdmissionRequests] ([RequestID]);
ALTER TABLE dbo.[StayAnnex] ADD CONSTRAINT [FK_StayAnnex_ContractID] FOREIGN KEY ([ContractID])
    REFERENCES dbo.[Contracts] ([ContractID]);
ALTER TABLE dbo.[StayAnnex] ADD CONSTRAINT [FK_StayAnnex_InvoiceID] FOREIGN KEY ([InvoiceID])
    REFERENCES dbo.[Invoices] ([InvoiceID]);
ALTER TABLE dbo.[StayAudit] ADD CONSTRAINT [FK_StayAudit_ActorID] FOREIGN KEY ([ActorID])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[StayAudit] ADD CONSTRAINT [FK_StayAudit_RequestID] FOREIGN KEY ([RequestID])
    REFERENCES dbo.[AdmissionRequests] ([RequestID]);
ALTER TABLE dbo.[StayRefund] ADD CONSTRAINT [FK_StayRefund_ApprovedBy] FOREIGN KEY ([ApprovedBy])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[StayRefund] ADD CONSTRAINT [FK_StayRefund_InvoiceID] FOREIGN KEY ([InvoiceID])
    REFERENCES dbo.[Invoices] ([InvoiceID]);
ALTER TABLE dbo.[StayRefund] ADD CONSTRAINT [FK_StayRefund_PaidBy] FOREIGN KEY ([PaidBy])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[TransferOffers] ADD CONSTRAINT [FK_TransferOffers_AcceptedBy] FOREIGN KEY ([AcceptedBy])
    REFERENCES dbo.[Users] ([UserID]);
ALTER TABLE dbo.[TransferOffers] ADD CONSTRAINT [FK_TransferOffers_ContractID] FOREIGN KEY ([ContractID])
    REFERENCES dbo.[Contracts] ([ContractID]);
ALTER TABLE dbo.[TransferOffers] ADD CONSTRAINT [FK_TransferOffers_ResidencyID] FOREIGN KEY ([ResidencyID])
    REFERENCES dbo.[ResidencyRecords] ([ResidencyID]);
ALTER TABLE dbo.[TransferOffers] ADD CONSTRAINT [FK_TransferOffers_TargetBedID] FOREIGN KEY ([TargetBedID])
    REFERENCES dbo.[Beds] ([BedID]);
ALTER TABLE dbo.[TransferOffers] ADD CONSTRAINT [FK_TransferOffers_TransferID] FOREIGN KEY ([TransferID])
    REFERENCES dbo.[AdmissionRequests] ([RequestID]);
ALTER TABLE dbo.[Users] ADD CONSTRAINT [FK_Users_RoleID] FOREIGN KEY ([RoleID])
    REFERENCES dbo.[Roles] ([RoleID]);

-- 3. Danh mục và 12 tài khoản thử nghiệm dùng chung của nhóm.
DECLARE @Now datetime = DATEADD(hour,7,GETUTCDATE());
DECLARE @Today date = CONVERT(date,@Now);
DECLARE @Midnight datetime = CONVERT(datetime,@Today);
DECLARE @Yesterday datetime = DATEADD(day,-1,@Midnight);
DECLARE @Tomorrow datetime = DATEADD(day,1,@Midnight);
DECLARE @Hold datetime = DATEADD(hour,72,@Now);
DECLARE @Hash nvarchar(200) = N'pbkdf2-sha256$XYl8boleypN+DwYFZM6K3g==$z2jnyjbpbwIFA9l+VU7QAUZ9kh4H+pZkmyWg0/bbn34=';
SET IDENTITY_INSERT dbo.[Roles] ON;
INSERT INTO dbo.[Roles] ([RoleID],[RoleName]) VALUES
    (N'1',N'Administrator'),
    (N'2',N'Manager'),
    (N'3',N'Staff'),
    (N'4',N'Family'),
    (N'5',N'Doctor'),
    (N'6',N'Elderly');
SET IDENTITY_INSERT dbo.[Roles] OFF;

SET IDENTITY_INSERT dbo.[RoomTypes] ON;
INSERT INTO dbo.[RoomTypes] ([RoomTypeID],[RoomType],[Quality],[Capacity],[MonthlyPrice],[DisplayName],[SuggestedBeds],[Description]) VALUES
    (N'1',N'SINGLE',N'STANDARD',N'1',N'8000000.00',N'Phòng tiêu chuẩn · Đơn (1 giường)',N'1',N'Phòng 1 giường riêng tư, tiện nghi cơ bản đầy đủ'),
    (N'2',N'SINGLE',N'DELUXE',N'1',N'12000000.00',N'Phòng cao cấp · Đơn (1 giường)',N'1',N'Phòng đơn không gian rộng, nội thất và tiện nghi nâng cao'),
    (N'3',N'DOUBLE',N'STANDARD',N'2',N'6500000.00',N'Phòng tiêu chuẩn · Đôi (2 giường)',N'2',N'Phòng 2 giường thoáng mát, phù hợp 2 người hoặc vợ chồng'),
    (N'4',N'DOUBLE',N'DELUXE',N'2',N'9000000.00',N'Phòng cao cấp · Đôi (2 giường)',N'2',N'Phòng đôi rộng rãi, tiện nghi tốt, phù hợp ở ghép 2 người'),
    (N'5',N'TRIPLE',N'STANDARD',N'3',N'5500000.00',N'Phòng tiêu chuẩn · Phòng 3 giường',N'3',N'Phòng 3 giường gọn gàng, tiện nghi cơ bản, chi phí cân đối'),
    (N'6',N'QUAD',N'STANDARD',N'4',N'4500000.00',N'Phòng tiêu chuẩn · Phòng 4 giường',N'4',N'Phòng ghép 4 giường, tiện nghi cơ bản, chi phí tiết kiệm nhất'),
    (N'7',N'TRIPLE',N'DELUXE',N'3',N'7500000.00',N'Phòng cao cấp · Phòng 3 giường',N'3',N'Phòng 3 giường rộng rãi, thoáng khí, tiện nghi nâng cao'),
    (N'8',N'SINGLE',N'LUXURY',N'1',N'18000000.00',N'Phòng hạng sang · Đơn (1 giường)',N'1',N'Phòng đơn biệt lập, không gian sang trọng và tiện nghi cao cấp nhất'),
    (N'9',N'DOUBLE',N'LUXURY',N'2',N'14000000.00',N'Phòng hạng sang · Đôi (2 giường)',N'2',N'Phòng đôi riêng tư cao cấp, lý tưởng cho vợ chồng hoặc người thân ở cùng');
SET IDENTITY_INSERT dbo.[RoomTypes] OFF;

SET IDENTITY_INSERT dbo.[Services] ON;
INSERT INTO dbo.[Services] ([ServiceID],[ServiceName],[MonthlyPrice],[Description],[IsActive]) VALUES
    (N'1',N'Hỗ trợ sinh hoạt hằng ngày',N'2000000.00',N'Hỗ trợ vệ sinh cá nhân, ăn uống, đi lại và nhắc giờ sinh hoạt mỗi ngày.',N'1'),
    (N'2',N'Chăm sóc điều dưỡng',N'3000000.00',N'Điều dưỡng theo dõi chỉ số sức khỏe, cho uống thuốc đúng giờ theo đơn bác sĩ.',N'1'),
    (N'3',N'Hỗ trợ phục hồi thể chất',N'1500000.00',N'Bài tập vận động nhẹ theo kế hoạch để duy trì sức khỏe và khả năng đi lại.',N'1'),
    (N'4',N'Dinh dưỡng theo nhu cầu',N'1000000.00',N'Thực đơn riêng theo bệnh lý như ăn nhạt, ăn mềm hoặc ít đường.',N'1'),
    (N'5',N'Guided Excursions & Travel',N'1200000.00',N'Tham quan ngoại khóa, du lịch nhẹ có điều dưỡng và xe đưa đón đi cùng',N'1'),
    (N'6',N'Wellness & Therapeutic Spa',N'900000.00',N'Ngâm chân thảo dược, massage bấm huyệt và chăm sóc thư giãn hằng tuần',N'1'),
    (N'7',N'Hospital Escort & Transport',N'800000.00',N'Đưa đón khám chuyên khoa tuyến trên có nhân viên đi kèm',N'1'),
    (N'8',N'Social Clubs & Recreation',N'500000.00',N'Dưỡng sinh, cờ tướng, âm nhạc, đọc sách và giao lưu văn nghệ',N'1');
SET IDENTITY_INSERT dbo.[Services] OFF;

INSERT INTO dbo.[CenterSettings] ([SettingKey],[SettingValue]) VALUES
    (N'AfternoonShift',N'14:00-22:00'),
    (N'CenterName',N'ElderCare Center'),
    (N'ExaminationCycle',N'MONTHLY'),
    (N'MorningShift',N'06:00-14:00'),
    (N'NightShift',N'22:00-06:00'),
    (N'VideoCallHours',N'08:00-20:00'),
    (N'VisitingHours',N'08:00-17:00');

SET IDENTITY_INSERT dbo.[Users] ON;
INSERT INTO dbo.[Users] ([UserID],[RoleID],[FullName],[Email],[PasswordHash],[Phone],[Status],[CreatedAt],[Position],[Specialization],[CitizenId]) VALUES
    (N'1',N'1',N'Quản trị viên Phan Anh Tú',N'admin@eldercare.demo',@Hash,NULL,N'ACTIVE',DATEADD(day,-90,@Now),NULL,NULL,NULL),
    (N'2',N'2',N'Quản lý Trần Quốc Bảo',N'manager@eldercare.demo',@Hash,NULL,N'ACTIVE',DATEADD(day,-90,@Now),NULL,NULL,NULL),
    (N'3',N'5',N'BS. Trần Minh Đức',N'doctor1@eldercare.demo',@Hash,NULL,N'ACTIVE',DATEADD(day,-90,@Now),NULL,N'Nội tổng quát',NULL),
    (N'4',N'5',N'BS. Phạm Thu Hà',N'doctor2@eldercare.demo',@Hash,NULL,N'ACTIVE',DATEADD(day,-90,@Now),NULL,N'Lão khoa',NULL),
    (N'5',N'3',N'Điều dưỡng Ngô Thị Mai',N'nurse@eldercare.demo',@Hash,NULL,N'ACTIVE',DATEADD(day,-90,@Now),N'Nurse',NULL,NULL),
    (N'6',N'3',N'Chăm sóc Đỗ Văn Hùng',N'caregiver@eldercare.demo',@Hash,NULL,N'ACTIVE',DATEADD(day,-90,@Now),N'Caregiver',NULL,NULL),
    (N'7',N'3',N'Tiếp nhận Lý Thu Trang',N'reception@eldercare.demo',@Hash,NULL,N'ACTIVE',DATEADD(day,-90,@Now),N'Receptionist',NULL,NULL),
    (N'8',N'3',N'Thu ngân Hoàng Mỹ Linh',N'cashier@eldercare.demo',@Hash,NULL,N'ACTIVE',DATEADD(day,-90,@Now),N'Cashier',NULL,NULL),
    (N'9',N'4',N'Nguyễn Thị Lan (Người thân)',N'family@eldercare.demo',@Hash,NULL,N'ACTIVE',DATEADD(day,-90,@Now),NULL,NULL,NULL),
    (N'10',N'4',N'Lê Văn Tuấn (Người thân)',N'family2@eldercare.demo',@Hash,NULL,N'ACTIVE',DATEADD(day,-90,@Now),NULL,NULL,NULL),
    (N'11',N'4',N'Lê Thị Hoa (Người thân)',N'family3@eldercare.demo',@Hash,NULL,N'ACTIVE',DATEADD(day,-90,@Now),NULL,NULL,N'079080005678'),
    (N'13',N'6',N'Trần Văn Phúc',N'elderly@eldercare.demo',@Hash,NULL,N'ACTIVE',DATEADD(day,-90,@Now),NULL,NULL,N'079046001234');
SET IDENTITY_INSERT dbo.[Users] OFF;

-- 4. Tòa A và B, mỗi tòa ba tầng. Sinh đủ giường theo sức chứa từng hạng phòng.
INSERT dbo.FacilityLocations(BuildingName,FloorNumber)
VALUES (N'Tòa A',1),(N'Tòa A',2),(N'Tòa A',3),(N'Tòa B',1),(N'Tòa B',2),(N'Tòa B',3);

INSERT dbo.Rooms(FloorID,RoomNumber,RoomTypeID)
SELECT f.FloorID,CONCAT(RIGHT(f.BuildingName,1),v.num),v.typeID
FROM dbo.FacilityLocations f
JOIN (VALUES (101,6),(102,6),(103,5),(104,5),(105,3),(106,3),(107,3),(108,1),(109,1),(110,1),(111,1),
             (201,7),(202,7),(203,4),(204,4),(205,4),(206,2),(207,2),
             (301,9),(302,9),(303,8),(304,8)) v(num,typeID) ON f.FloorNumber=v.num/100;

INSERT dbo.Beds(RoomID,BedNumber,BedCode)
SELECT r.RoomID,CONCAT('G',v.n),CONCAT(LEFT(r.RoomNumber,1),'-',r.RoomNumber,'-G',v.n)
FROM dbo.Rooms r JOIN dbo.RoomTypes rt ON rt.RoomTypeID=r.RoomTypeID
JOIN (VALUES (1),(2),(3),(4)) v(n) ON v.n<=rt.Capacity;

-- 5. Mỗi mã thử nghiệm là một cư dân, một hồ sơ và (nếu đã giữ giường) một kỳ lưu trú.
-- Mã 1..12 đang ở, 13..19 là các bước khác nhau của quy trình tiếp nhận.
DECLARE @People TABLE (
    ID int PRIMARY KEY, FullName nvarchar(100), Birth date, Gender nvarchar(10), FamilyID int,
    History nvarchar(250), Allergy nvarchar(100), Room nvarchar(10), Bed nvarchar(10),
    StateCode nvarchar(30), StartDay date, EndDay date, RoomTypeID int, BedID int, Fee decimal(14,2)
);
INSERT @People(ID,FullName,Birth,Gender,FamilyID,History,Allergy,Room,Bed,StateCode) VALUES
 (1,N'Trần Văn Phúc','19460315',N'Nam',11,N'Tăng huyết áp',N'Không','A108','G1','ADMITTED'),
 (2,N'Trần Thị Mai','19470412',N'Nữ',9,N'Thoái hóa khớp gối',N'Phấn hoa','B101','G1','ADMITTED'),
 (3,N'Nguyễn Văn Hùng','19440825',N'Nam',10,N'Đái tháo đường',N'Không','B105','G1','ADMITTED'),
 (4,N'Phạm Thị Hòa','19500118',N'Nữ',9,N'Mất ngủ',N'Khói bụi','B201','G1','ADMITTED'),
 (5,N'Đỗ Thị Kim Chi','19421103',N'Nữ',10,N'Loãng xương',N'Hải sản','B203','G1','ADMITTED'),
 (6,N'Lê Minh Tuấn','19460615',N'Nam',11,N'Đang tập phục hồi vận động',N'Không','B204','G1','ADMITTED'),
 (7,N'Vũ Thị Thu','19491212',N'Nữ',9,N'Theo dõi huyết áp',N'Không','A105','G1','ADMITTED'),
 (8,N'Hoàng Văn Nam','19480721',N'Nam',10,N'Cần hỗ trợ đi lại',N'Không','A103','G1','ADMITTED'),
 (9,N'Phan Thị Ngọc','19520129',N'Nữ',11,N'Khó ngủ',N'Không','A301','G1','ADMITTED'),
 (10,N'Bùi Văn Sơn','19450627',N'Nam',9,N'Đau khớp vai',N'Không','A206','G1','ADMITTED'),
 (11,N'Lý Thị Thu Hà','19510316',N'Nữ',10,N'Theo dõi đường huyết',N'Không','A201','G1','ADMITTED'),
 (12,N'Đặng Văn Thanh','19431122',N'Nam',11,N'Khám đầu vào',N'Không','B108','G1','ADMITTED'),
 (13,N'Đinh Thu Hương','19550516',N'Nữ',9,N'Đăng ký lưu trú',N'Không','A101',NULL,'PENDING'),
 (14,N'Nguyễn Văn Lộc','19481022',N'Nam',10,N'Chờ bổ sung hồ sơ',N'Không','B106',NULL,'NEEDS_DOCUMENTS'),
 (15,N'Lê Thị Thanh','19531003',N'Nữ',11,N'Ưu tiên phòng yên tĩnh',N'Không','B110',NULL,'APPROVED'),
 (16,N'Tạ Minh Quân','19450926',N'Nam',9,N'Hỗ trợ đi lại','-','A109','G1','ROOM_SELECTED'),
 (17,N'Phạm Kim Anh','19440719',N'Nữ',10,N'Hỗ trợ sinh hoạt','-','A110','G1','WAITING_CONTRACT_APPROVAL'),
 (18,N'Võ Quốc Dũng','19500326',N'Nam',9,N'Sinh hoạt độc lập','-','A111','G1','WAITING_CONFIRMATION'),
 (19,N'Đỗ Xuân Lan','19490420',N'Nữ',11,N'Hỗ trợ sinh hoạt','-','B109','G1','CONFIRMED');

UPDATE p SET StartDay=DATEADD(day,CASE WHEN ID=9 THEN -38 WHEN ID=12 OR ID>=16 THEN 0
                                        WHEN ID BETWEEN 13 AND 15 THEN 3 ELSE -7 END,@Today),
             RoomTypeID=r.RoomTypeID,BedID=b.BedID,Fee=rt.MonthlyPrice
FROM @People p JOIN dbo.Rooms r ON p.Room=r.RoomNumber
JOIN dbo.RoomTypes rt ON r.RoomTypeID=rt.RoomTypeID
LEFT JOIN dbo.Beds b ON b.RoomID=r.RoomID AND b.BedNumber=p.Bed;
UPDATE @People SET EndDay=DATEADD(month,6,StartDay);

SET IDENTITY_INSERT dbo.ElderlyProfiles ON;
INSERT dbo.ElderlyProfiles(ElderlyID,UserID,FullName,DateOfBirth,Gender,Address,MedicalHistory,Allergies,Status,CitizenId)
SELECT ID,CASE WHEN ID=1 THEN 13 END,FullName,Birth,Gender,N'Địa chỉ minh họa, Hà Nội',History,Allergy,
       CASE WHEN ID<=12 THEN 'ACTIVE' ELSE 'PENDING' END,
       CASE WHEN ID=1 THEN '079046001234' ELSE CONCAT('000000000',100+ID) END
FROM @People;
SET IDENTITY_INSERT dbo.ElderlyProfiles OFF;

INSERT dbo.FamilyRelationships(FamilyUserID,ElderlyID,RelationshipType,IsPrimaryContact,VerificationStatus,
                               VerifiedBy,VerifiedAt,FamilyCitizenId)
SELECT FamilyID,ID,N'Con',1,CASE ID WHEN 13 THEN 'PENDING' WHEN 14 THEN 'REJECTED' ELSE 'VERIFIED' END,
       CASE WHEN ID<>13 THEN 7 END,
       CASE WHEN ID IN (14,15) THEN DATEADD(hour,-2,@Now) WHEN ID<>13 THEN DATEADD(day,-2,StartDay) END,
       CASE WHEN FamilyID=11 THEN '079080005678' ELSE CONCAT('000000000',200+FamilyID) END
FROM @People;
UPDATE dbo.Users SET CitizenId=CONCAT('000000000',200+UserID) WHERE UserID IN (9,10);

SET IDENTITY_INSERT dbo.AdmissionRequests ON;
INSERT dbo.AdmissionRequests(RequestID,ElderlyID,FamilyUserID,ReviewedBy,RequestDate,ExpectedAdmissionDate,
    CareRequirements,Status,ReviewNote,ReviewedAt,RoomTypeID,ExpectedEndDate,RegisteredBy,RequestedBedID)
SELECT ID,ID,FamilyID,CASE WHEN ID<>13 THEN 7 END,
       CASE WHEN ID BETWEEN 13 AND 15 THEN DATEADD(hour,-4,@Now) ELSE DATEADD(day,-3,StartDay) END,
       StartDay,History,StateCode,CASE WHEN ID=14 THEN N'Vui lòng bổ sung giấy tờ chứng minh quan hệ.' END,
       CASE WHEN ID IN (14,15) THEN DATEADD(hour,-2,@Now) WHEN ID<>13 THEN DATEADD(day,-2,StartDay) END,
       RoomTypeID,EndDay,FamilyID,BedID
FROM @People;
SET IDENTITY_INSERT dbo.AdmissionRequests OFF;
INSERT dbo.RequestServices(RequestID,ServiceID,AgreedMonthlyPrice)
SELECT p.ID,s.ServiceID,s.MonthlyPrice FROM @People p JOIN dbo.Services s ON s.ServiceID=1
 OR (p.ID IN (1,3,9) AND s.ServiceID=2) OR (p.ID IN (2,6) AND s.ServiceID=3);

SET IDENTITY_INSERT dbo.ResidencyRecords ON;
INSERT dbo.ResidencyRecords(ResidencyID,ElderlyID,RequestID,BedID,AssignedBy,StartDate,Status,ReservedUntil,PlannedEndDate,CheckedInAt)
SELECT ID,ID,ID,BedID,7,CASE WHEN ID=6 THEN DATEADD(day,-2,@Today) ELSE StartDay END,
       CASE WHEN ID<=12 THEN 'ACTIVE' ELSE 'RESERVED' END,
       CASE WHEN ID>=16 THEN @Hold END,EndDay,CASE WHEN ID<=12 THEN StartDay END
FROM @People WHERE BedID IS NOT NULL;
-- Kỳ lưu trú cũ trước khi hồ sơ 6 chuyển sang phòng đồng giá.
INSERT dbo.ResidencyRecords(ResidencyID,ElderlyID,RequestID,BedID,AssignedBy,StartDate,EndDate,Status,
    EndReason,PlannedEndDate,CheckedInAt,CheckedOutAt)
SELECT 20,6,6,b.BedID,7,p.StartDay,DATEADD(day,-2,@Today),'COMPLETED',N'Chuyển sang phòng B204',
       p.EndDay,p.StartDay,DATEADD(day,-2,@Today)
FROM @People p CROSS JOIN dbo.Beds b WHERE p.ID=6 AND b.BedCode='B-B205-G1';
SET IDENTITY_INSERT dbo.ResidencyRecords OFF;
UPDATE b SET Status=CASE WHEN p.ID<=12 THEN 'OCCUPIED' ELSE 'RESERVED' END
FROM dbo.Beds b JOIN @People p ON p.BedID=b.BedID;

-- 6. Hợp đồng, hóa đơn đầu kỳ, phí định kỳ và các khoản thu tiền mặt đã xác nhận.
SET IDENTITY_INSERT dbo.Contracts ON;
INSERT dbo.Contracts(ContractID,RequestID,CreatedBy,ContractCode,StartDate,EndDate,RoomFee,CareFee,Terms,
                     Status,ResidencyID,ConfirmedAt,ApprovedBy,ApprovedAt)
SELECT p.ID,p.ID,7,CONCAT('EC-DEMO-',p.ID),p.StartDay,p.EndDay,p.Fee,
       (SELECT SUM(AgreedMonthlyPrice) FROM dbo.RequestServices WHERE RequestID=p.ID),
       N'Hợp đồng lưu trú mẫu 6 tháng. Phí được tính theo kỳ tháng.',
       CASE p.ID WHEN 17 THEN 'PENDING_APPROVAL' WHEN 18 THEN 'APPROVED' ELSE 'CONFIRMED' END,p.ID,
       CASE WHEN p.ID NOT IN (17,18) THEN DATEADD(hour,-12,CONVERT(datetime,p.StartDay)) END,
       CASE WHEN p.ID<>17 THEN 2 END,CASE WHEN p.ID<>17 THEN DATEADD(day,-1,p.StartDay) END
FROM @People p WHERE p.ID<=12 OR p.ID>=17;
SET IDENTITY_INSERT dbo.Contracts OFF;

INSERT dbo.Invoices(ContractID,InvoiceCode,BillingMonth,RoomFee,CareFee,AdditionalFee,DueDate,CreatedAt,
                    Status,CreatedBy,InvoiceKind,PeriodStart,PeriodEnd)
SELECT ContractID,CONCAT('IN-DEMO-',ContractID),DATEFROMPARTS(YEAR(StartDate),MONTH(StartDate),1),
       RoomFee,CareFee,ROUND((RoomFee+CareFee)*0.10,0),StartDate,ConfirmedAt,
       CASE WHEN ContractID=19 THEN 'UNPAID' ELSE 'PAID' END,7,'INITIAL',StartDate,DATEADD(month,1,StartDate)
FROM dbo.Contracts WHERE Status='CONFIRMED';
INSERT dbo.Payments(InvoiceID,PaidBy,TransactionCode,Amount,PaymentMethod,PaymentDate,Status,VerifiedAt)
SELECT i.InvoiceID,p.FamilyID,CONCAT('CASH-DEMO-',p.ID),i.TotalAmount,'CASH',DATEADD(minute,5,i.CreatedAt),
       'SUCCESS',DATEADD(minute,5,i.CreatedAt)
FROM dbo.Invoices i JOIN @People p ON p.ID=i.ContractID WHERE i.Status='PAID';

INSERT dbo.Invoices(ContractID,InvoiceCode,BillingMonth,RoomFee,CareFee,AdditionalFee,DueDate,CreatedAt,
                    Status,CreatedBy,InvoiceKind,PeriodStart,PeriodEnd)
SELECT ContractID,'MONTH-DEMO-9',DATEFROMPARTS(YEAR(d.StartOn),MONTH(d.StartOn),1),
       RoomFee,CareFee,ROUND((RoomFee+CareFee)*0.10,0),DATEADD(day,10,d.StartOn),d.StartOn,
       'UNPAID',7,'MONTHLY',d.StartOn,DATEADD(month,2,StartDate)
FROM dbo.Contracts CROSS APPLY (VALUES (DATEADD(month,1,StartDate))) d(StartOn) WHERE ContractID=9;

-- Một khoản thu dư đã được duyệt và hoàn, không tạo dư nợ giả.
INSERT dbo.Payments(InvoiceID,PaidBy,TransactionCode,Amount,PaymentMethod,PaymentDate,Status,VerifiedAt)
SELECT InvoiceID,9,'CASH-DEMO-EXCESS',50000,'CASH',DATEADD(day,-5,@Now),'SUCCESS',DATEADD(day,-5,@Now)
FROM dbo.Invoices WHERE ContractID=10;
INSERT dbo.StayRefund(InvoiceID,Amount,Reason,ApprovedBy,ApprovedAt,Reference,PaidBy,PaidAt)
SELECT InvoiceID,50000,N'Hoàn khoản thu dư minh họa',2,DATEADD(day,-4,@Now),'DEMO-REFUND-10',8,DATEADD(day,-3,@Now)
FROM dbo.Invoices WHERE ContractID=10;

-- 7. Chuyển phòng từ lúc gửi yêu cầu tới khi ký phụ lục.
-- Mã 24 chuyển đồng giá. Mã 25 nâng hạng và đã được gia đình chấp thuận.
DECLARE @Moves TABLE (MoveID int PRIMARY KEY, RootID int, TargetCode nvarchar(40), Stage nvarchar(30), ChangeDay date);
INSERT @Moves VALUES
 (22,2,NULL,'PENDING',@Today),
 (23,3,'B-B206-G1','UNDER_REVIEW',@Today),
 (24,4,'B-B202-G1','AWAITING_FAMILY',@Today),
 (25,5,'B-B207-G1','AWAITING_PAYMENT',@Today),
 (26,6,'B-B204-G1','APPROVED',DATEADD(day,-2,@Today));
SET IDENTITY_INSERT dbo.AdmissionRequests ON;
INSERT dbo.AdmissionRequests(RequestID,ElderlyID,FamilyUserID,RegisteredBy,RequestType,OriginalRequestID,
       ExpectedAdmissionDate,ExpectedEndDate,RoomTypeID,RequestedBedID,Status,RequestDate,CareRequirements,
       ReviewedBy,ReviewedAt,TransferApprover,ApprovedRoomFee)
SELECT m.MoveID,p.ID,p.FamilyID,p.FamilyID,'TRANSFER',p.ID,m.ChangeDay,p.EndDay,COALESCE(r.RoomTypeID,3),b.BedID,
       m.Stage,DATEADD(hour,-2,CONVERT(datetime,m.ChangeDay)),N'Gia đình đề nghị chuyển sang phòng yên tĩnh hơn.',
       CASE WHEN m.MoveID>=24 THEN 2 WHEN m.MoveID=23 THEN 7 END,
       CASE WHEN m.MoveID>=23 THEN m.ChangeDay END,
       CASE WHEN m.MoveID>=24 THEN 2 END,CASE WHEN m.MoveID>=24 THEN t.MonthlyPrice END
FROM @Moves m JOIN @People p ON p.ID=m.RootID
LEFT JOIN dbo.Beds b ON b.BedCode=m.TargetCode LEFT JOIN dbo.Rooms r ON b.RoomID=r.RoomID
LEFT JOIN dbo.RoomTypes t ON t.RoomTypeID=r.RoomTypeID;
SET IDENTITY_INSERT dbo.AdmissionRequests OFF;
UPDATE b SET Status='RESERVED' FROM dbo.Beds b JOIN dbo.AdmissionRequests a ON b.BedID=a.RequestedBedID
WHERE a.Status IN ('AWAITING_FAMILY','AWAITING_PAYMENT');

INSERT dbo.TransferOffers(TransferID,ContractID,ResidencyID,TargetBedID,PreviousFee,RoomDifference,Vat,
                          PeriodStart,PeriodEnd,HoldUntil,AcceptedBy,AcceptedAt)
SELECT a.RequestID,c.ContractID,CASE WHEN a.RequestID=26 THEN 20 ELSE c.ResidencyID END,
       a.RequestedBedID,c.RoomFee,d.Fee,ROUND(d.Fee*0.1,0),m.ChangeDay,cycle.EndDay,
       DATEADD(hour,72,CONVERT(datetime,m.ChangeDay)),
       CASE WHEN m.MoveID>=25 THEN a.FamilyUserID END,CASE WHEN m.MoveID>=25 THEN m.ChangeDay END
FROM @Moves m JOIN dbo.AdmissionRequests a ON a.RequestID=m.MoveID
JOIN dbo.Contracts c ON c.RequestID=m.RootID
CROSS APPLY (VALUES(DATEADD(month,1,c.StartDate))) cycle(EndDay)
CROSS APPLY (VALUES(ROUND((a.ApprovedRoomFee-c.RoomFee)*DATEDIFF(day,m.ChangeDay,cycle.EndDay)
                   /DATEDIFF(day,c.StartDate,cycle.EndDay),0))) d(Fee)
WHERE m.MoveID IN (24,25,26);

INSERT dbo.Invoices(ContractID,InvoiceCode,BillingMonth,InvoiceKind,TransferRequestID,PeriodStart,PeriodEnd,
                    RoomFee,AdditionalFee,DueDate,HoldUntil,CreatedBy,Status)
SELECT ContractID,'TRF-25-DEMO',DATEFROMPARTS(YEAR(@Today),MONTH(@Today),1),'TRANSFER',TransferID,
       PeriodStart,PeriodEnd,RoomDifference,Vat,CONVERT(date,HoldUntil),HoldUntil,2,'UNPAID'
FROM dbo.TransferOffers WHERE TransferID=25;
INSERT dbo.StayAnnex(ChangeID,ContractID,Kind,EffectiveAt,ApprovedBy,OldLocation,NewLocation,OldFee,NewFee)
SELECT 26,6,'TRANSFER',DATEADD(day,-2,@Today),2,N'Tòa B · Tầng 2 · P.B205 · G1',
       N'Tòa B · Tầng 2 · P.B204 · G1',Fee,Fee FROM @People WHERE ID=6;

INSERT dbo.AdmissionRequests(ElderlyID,FamilyUserID,RegisteredBy,RequestType,OriginalRequestID,RoomTypeID,
       ExpectedAdmissionDate,ExpectedEndDate,PriorEndDate,CareRequirements)
SELECT ID,FamilyID,FamilyID,CASE ID WHEN 7 THEN 'EXTENSION' ELSE 'DISCHARGE' END,ID,RoomTypeID,@Today,
       CASE ID WHEN 7 THEN DATEADD(month,1,EndDay) ELSE DATEADD(day,1,@Today) END,EndDay,
       CASE ID WHEN 7 THEN N'Xin gia hạn thêm một tháng.' ELSE N'Gia đình đón về chăm sóc.' END
FROM @People WHERE ID IN (7,8);
INSERT dbo.StayAudit(RequestID,ActorID,ActionName,Detail,OccurredAt)
SELECT ID,7,'CHECK_IN',CONCAT(N'Nhận giường ',Room,N' · ',Bed),StartDay FROM @People WHERE ID<=12;
INSERT dbo.StayAudit(RequestID,ActorID,ActionName,Detail,OccurredAt)
VALUES (6,11,'TRANSFERRED',N'B205 → B204',DATEADD(day,-2,@Today)),
       (5,10,'FAMILY_ACCEPTED',N'Đã đồng ý nâng hạng, chờ thanh toán.',@Today);

-- 8. Khám đầu vào, khám định kỳ, tái khám và chỉ số sức khỏe giả lập.
SET IDENTITY_INSERT dbo.MedicalRecords ON;
INSERT dbo.MedicalRecords(MedicalRecordID,ElderlyID,DoctorID,ScheduledAt,ExaminationDate,ExaminationType,
                          Status,Symptoms,Diagnosis,TreatmentPlan,CareRecommendation)
SELECT ID,ID,CASE WHEN ID%2=1 THEN 3 ELSE 4 END,DATEADD(hour,9,CONVERT(datetime,StartDay)),
       DATEADD(hour,9,CONVERT(datetime,StartDay)),'INITIAL','COMPLETED',History,N'Đã khám đầu vào',
       N'Theo dõi theo hồ sơ chăm sóc',N'Hỗ trợ sinh hoạt, ghi nhận sức khỏe mỗi ngày.'
FROM @People WHERE ID<=11;
INSERT dbo.MedicalRecords(MedicalRecordID,ElderlyID,DoctorID,ScheduledAt,ExaminationType,Status,FollowUpOfID,Symptoms)
VALUES (12,12,3,DATEADD(minute,30,@Now),'INITIAL','SCHEDULED',NULL,N'Khám đầu vào'),
       (13,9,4,DATEADD(hour,2,@Now),'PERIODIC','SCHEDULED',NULL,N'Khám định kỳ'),
       (14,1,3,DATEADD(hour,10,@Tomorrow),'FOLLOW_UP','SCHEDULED',1,N'Tái khám theo hẹn'),
       (15,3,4,DATEADD(hour,9,@Yesterday),'ADDITIONAL','MISSED',NULL,N'Cần xếp lịch lại');
SET IDENTITY_INSERT dbo.MedicalRecords OFF;
INSERT dbo.HealthRecords(ElderlyID,ImportedBy,HeartRate,SystolicBP,DiastolicBP,SpO2,Temperature,
                         BloodGlucose,MeasuredAt,ImportedAt,SourceFileName)
SELECT ID,5,70+ID,118+ID,73+ID,98,36.6,100+ID,DATEADD(minute,-10,@Now),@Now,N'demo.csv'
FROM @People WHERE ID<=12;
INSERT dbo.HealthRecords(ElderlyID,ImportedBy,HeartRate,SystolicBP,DiastolicBP,SpO2,Temperature,
                         BloodGlucose,MeasuredAt,ImportedAt,SourceFileName)
VALUES (1,5,76,130,80,97,36.7,109,DATEADD(hour,9,@Yesterday),DATEADD(hour,9,@Yesterday),N'demo.csv');

-- 9. Kế hoạch, ca trực, công việc và nhật ký một bản ghi cho mỗi cư dân/ngày.
SET IDENTITY_INSERT dbo.CarePlans ON;
INSERT dbo.CarePlans(CarePlanID,ElderlyID,CreatedBy,PlanName,Description,StartDate,EndDate,
                     Status,ConfirmedBy,ConfirmedAt,FeedbackBy,FeedbackAt,HasAdditionalFeedback)
SELECT ID,ID,2,CONCAT(N'Chăm sóc hằng ngày · ',FullName),N'Hỗ trợ bữa ăn, vận động và ghi nhận sức khỏe.',
       DATEADD(day,1,StartDay),EndDay,CASE ID WHEN 2 THEN 'WAITING_FEEDBACK' WHEN 3 THEN 'DRAFT' ELSE 'ACTIVE' END,
       CASE WHEN ID=1 THEN 2 END,CASE WHEN ID=1 THEN DATEADD(day,-6,@Today) END,
       CASE WHEN ID=1 THEN FamilyID END,CASE WHEN ID=1 THEN DATEADD(day,-6,@Today) END,0
FROM @People WHERE ID IN (1,2,3);
SET IDENTITY_INSERT dbo.CarePlans OFF;
DECLARE @Floor int=(SELECT FloorID FROM dbo.Rooms WHERE RoomNumber='A108');
INSERT dbo.ShiftAssignments(EmployeeID,ShiftName,StartTime,EndTime,FloorID,AssignedBy,WorkDate,Status)
SELECT staff.ID,sh.Name,sh.StartAt,sh.EndAt,@Floor,2,DATEADD(day,days.n,@Today),'SCHEDULED'
FROM (VALUES (5),(6)) staff(ID) CROSS JOIN (VALUES (-1),(0),(1)) days(n)
CROSS JOIN (VALUES ('Morning','06:00','14:00'),('Afternoon','14:00','22:00')) sh(Name,StartAt,EndAt)
WHERE (days.n=0 AND sh.Name=CASE WHEN DATEPART(hour,@Now) BETWEEN 14 AND 21 THEN 'Afternoon' ELSE 'Morning' END)
   OR (days.n<>0 AND sh.Name='Morning');

INSERT dbo.CareTasks(CarePlanID,AssignedEmployeeID,TaskName,TaskType,CareCategory,Description,
                     ScheduledTime,AssignmentID,Status,PerformedAt,ReportedAt,Result,DiaryStatus,ReviewedBy,ReviewedAt)
SELECT 1,s.EmployeeID,v.Title,CASE WHEN s.EmployeeID=5 THEN 'NURSING' ELSE 'DAILY_CARE' END,v.Category,
       v.Title,slot.TaskTime,s.AssignmentID,CASE WHEN s.WorkDate<@Today THEN 'COMPLETED' ELSE 'PENDING' END,
       CASE WHEN s.WorkDate<@Today THEN slot.TaskTime END,
       CASE WHEN s.WorkDate<@Today THEN DATEADD(minute,5,slot.TaskTime) END,
       CASE WHEN s.WorkDate<@Today THEN N'Đã hoàn thành theo kế hoạch.' END,
       CASE WHEN s.WorkDate<@Today THEN 'PUBLISHED' ELSE 'NOT_REPORTED' END,
       CASE WHEN s.WorkDate<@Today THEN 2 END,CASE WHEN s.WorkDate<@Today THEN DATEADD(hour,13,@Yesterday) END
FROM dbo.ShiftAssignments s JOIN (VALUES (6,N'Hỗ trợ bữa ăn','MEAL',1),(6,N'Hỗ trợ đi bộ','EXERCISE',3),
                                          (5,N'Ghi nhận chỉ số sức khỏe','HEALTH',2)) v(Worker,Title,Category,OffsetHours)
ON s.EmployeeID=v.Worker
CROSS APPLY (VALUES (DATEADD(hour,DATEPART(hour,s.StartTime)+v.OffsetHours,CONVERT(datetime,s.WorkDate)))) slot(TaskTime);
INSERT dbo.DailyResidentDiaries(ElderlyID,DiaryDate,Status,MealsSummary,ExerciseSummary,HealthSummary,
                                CreatedAt,SubmittedAt,ApprovedBy,ApprovedAt,PublishedAt)
VALUES (1,@Yesterday,'PUBLISHED',N'Đã dùng bữa.',N'Đã đi bộ cùng nhân viên.',N'Đã ghi nhận chỉ số.',
        DATEADD(hour,6,@Yesterday),DATEADD(hour,12,@Yesterday),2,DATEADD(hour,13,@Yesterday),DATEADD(hour,14,@Yesterday));
INSERT dbo.DailyResidentDiaries(ElderlyID,DiaryDate,Status) VALUES (1,@Today,'DRAFT');

-- 10. Đơn thuốc minh họa, tiếp nhận thuốc và các lượt dùng thuốc.
SET IDENTITY_INSERT dbo.Prescriptions ON;
INSERT dbo.Prescriptions(PrescriptionID,MedicalRecordID,MedicineName,Dosage,Frequency,Instructions,
                         StartDate,EndDate,Status,AdministrationRoute,Strength,StockUnit)
VALUES (1,1,N'Thuốc mẫu A','1','08:00',N'Dữ liệu mô phỏng',@Yesterday,DATEADD(day,5,@Today),'ACTIVE','ORAL',N'Mẫu A',N'viên'),
       (2,3,N'Thuốc mẫu B','1','09:00',N'Chờ tiếp nhận',@Tomorrow,DATEADD(day,7,@Today),'CONFIRMED','ORAL',N'Mẫu B',N'viên');
SET IDENTITY_INSERT dbo.Prescriptions OFF;
INSERT dbo.MedicineTransactions(PrescriptionID,SuppliedBy,ReceivedBy,Quantity,ExpiryDate,ReceivedAt,VerificationStatus)
VALUES (1,11,5,7,DATEADD(month,6,@Today),DATEADD(hour,7,@Yesterday),'ACCEPTED');
INSERT dbo.MedicationSchedules(PrescriptionID,ScheduledTime,Status,AdministeredBy,AdministeredAt,ActualDosage,QuantityUsed)
SELECT 1,d.Slot,CASE WHEN n<0 OR d.Slot<=@Now THEN 'GIVEN' ELSE 'PENDING' END,
       CASE WHEN d.Slot<=@Now THEN 5 END,CASE WHEN d.Slot<=@Now THEN d.Slot END,
       CASE WHEN d.Slot<=@Now THEN '1' END,CASE WHEN d.Slot<=@Now THEN 1 ELSE 0 END
FROM (VALUES(-1),(0),(1),(2),(3),(4),(5)) v(n)
CROSS APPLY (VALUES (DATEADD(hour,8,DATEADD(day,n,@Midnight)))) d(Slot);

-- 11. Thiết bị, sự cố, lịch thăm/gọi video và thông báo.
INSERT dbo.Equipment(RoomID,EquipmentName,Category,Status,Manufacturer,Model,SerialNumber,PurchaseDate,WarrantyExpiry)
SELECT RoomID,N'Chuông gọi nhân viên',N'An toàn','AVAILABLE',N'Demo','C01',CONCAT('DEMO-',RoomNumber),
       DATEADD(month,-6,@Today),DATEADD(month,18,@Today) FROM dbo.Rooms;
INSERT dbo.Equipment(FloorID,EquipmentName,Category,Status,Manufacturer,Model,SerialNumber,PurchaseDate,WarrantyExpiry)
SELECT FloorID,N'Xe lăn',N'Hỗ trợ di chuyển','AVAILABLE',N'Demo','W01',CONCAT('DEMO-F-',FloorID),
       DATEADD(month,-5,@Today),DATEADD(month,19,@Today) FROM dbo.FacilityLocations;
INSERT dbo.Incidents(ElderlyID,ReportedBy,HandledBy,IncidentType,Severity,Description,IncidentTime,
                     Resolution,ResolvedAt,Status,Category)
VALUES (1,6,5,N'Cần hỗ trợ','LOW',N'Cư dân yêu cầu hỗ trợ di chuyển.',DATEADD(hour,10,@Yesterday),
        N'Đã hỗ trợ cư dân.',DATEADD(hour,11,@Yesterday),'RESOLVED','HEALTH');
INSERT dbo.FamilyAppointments(FamilyUserID,ElderlyID,AppointmentType,Status,ScheduledAt,DurationMinutes,
                              VisitorCount,Purpose,RequestedAt)
VALUES (11,1,'VISIT','PENDING',DATEADD(hour,10,@Tomorrow),30,2,N'Gia đình đến thăm',@Now),
       (9,2,'VIDEO_CALL','PENDING',DATEADD(hour,15,@Tomorrow),20,NULL,N'Gọi video cho mẹ',@Now);
INSERT dbo.Notifications(UserID,Title,Content,NotificationType,CreatedAt) VALUES
 (7,N'Hồ sơ mới',N'Có hồ sơ đang chờ tiếp nhận.','ADMISSION',@Now),
 (2,N'Đề xuất đổi phòng',N'Có đề xuất chuyển giường chờ quản lý duyệt.','TRANSFER',@Now),
 (9,N'Xác nhận chuyển phòng',N'Vui lòng xem phòng đề xuất và phí chuyển phòng.','TRANSFER',@Now),
 (10,N'Hóa đơn chuyển phòng',N'Có khoản chênh lệch cần thanh toán.','PAYMENT',@Now),
 (11,N'Nhật ký chăm sóc',N'Đã công bố nhật ký chăm sóc hôm qua.','CARE_DIARY',@Now),
 (3,N'Khám đầu vào',N'Có lịch khám đầu vào mới.','EXAM',@Now);

-- 12. Kiểm tra tính nhất quán trước khi lưu.
IF (SELECT COUNT(*) FROM dbo.Users)<>12 OR (SELECT COUNT(*) FROM dbo.RoomTypes)<>9
   OR (SELECT COUNT(*) FROM dbo.Services)<>8 OR (SELECT COUNT(*) FROM dbo.FacilityLocations)<>6
   OR (SELECT COUNT(*) FROM dbo.Rooms)<>44 OR (SELECT COUNT(*) FROM dbo.ResidencyRecords WHERE Status='ACTIVE')<>12
   OR (SELECT COUNT(*) FROM dbo.TransferOffers)<>3 OR (SELECT COUNT(*) FROM dbo.Invoices)<>15
   OR (SELECT COUNT(*) FROM dbo.StayAnnex)<>1
    THROW 51003, N'Thiếu dữ liệu mẫu. Đã hủy giao dịch.', 1;
IF EXISTS (SELECT 1 FROM dbo.Rooms r JOIN dbo.RoomTypes t ON t.RoomTypeID=r.RoomTypeID
           WHERE t.Capacity<>(SELECT COUNT(*) FROM dbo.Beds b WHERE b.RoomID=r.RoomID))
    THROW 51004, N'Số giường không đúng sức chứa của phòng.', 1;
IF EXISTS (SELECT BedID FROM (
      SELECT BedID FROM dbo.ResidencyRecords WHERE Status IN ('ACTIVE','RESERVED')
      UNION ALL SELECT RequestedBedID FROM dbo.AdmissionRequests
                WHERE RequestType='TRANSFER' AND Status IN ('AWAITING_FAMILY','AWAITING_PAYMENT')
    ) held GROUP BY BedID HAVING COUNT(*)>1)
    THROW 51005, N'Có giường được phân trùng.', 1;
IF EXISTS (SELECT 1 FROM dbo.Beds b WHERE b.Status <>
    CASE WHEN EXISTS(SELECT 1 FROM dbo.ResidencyRecords rr WHERE rr.BedID=b.BedID AND rr.Status='ACTIVE') THEN 'OCCUPIED'
         WHEN EXISTS(SELECT 1 FROM dbo.ResidencyRecords rr WHERE rr.BedID=b.BedID AND rr.Status='RESERVED')
           OR EXISTS(SELECT 1 FROM dbo.AdmissionRequests a WHERE a.RequestedBedID=b.BedID
                        AND a.Status IN ('AWAITING_FAMILY','AWAITING_PAYMENT')) THEN 'RESERVED'
         ELSE 'AVAILABLE' END)
    THROW 51006, N'Trạng thái giường chưa khớp hồ sơ.', 1;
IF EXISTS (SELECT 1 FROM dbo.Invoices i WHERE i.Status='PAID' AND i.TotalAmount <>
     COALESCE((SELECT SUM(p.Amount) FROM dbo.Payments p WHERE p.InvoiceID=i.InvoiceID AND p.Status='SUCCESS'),0)
     - COALESCE((SELECT SUM(r.Amount) FROM dbo.StayRefund r WHERE r.InvoiceID=i.InvoiceID AND r.PaidAt IS NOT NULL),0))
    THROW 51007, N'Hóa đơn và số tiền thực thu không khớp.', 1;
IF EXISTS (SELECT 1 FROM dbo.TransferOffers o JOIN dbo.AdmissionRequests a ON a.RequestID=o.TransferID
           WHERE a.ApprovedRoomFee<o.PreviousFee OR a.ApprovedRoomFee IS NULL)
    THROW 51008, N'Giá phòng chuyển đến không hợp lệ.', 1;

COMMIT TRANSACTION;
END TRY
BEGIN CATCH
    IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;

PRINT N'Đã tạo cấu trúc và nạp dữ liệu demo thành công.';
SELECT DB_NAME() AS DatabaseName,@Today AS DemoDate,
       (SELECT COUNT(*) FROM sys.tables WHERE is_ms_shipped=0) AS TablesCreated,
       (SELECT COUNT(*) FROM dbo.Users) AS Accounts,(SELECT COUNT(*) FROM dbo.Rooms) AS Rooms,
       (SELECT COUNT(*) FROM dbo.Beds) AS Beds,(SELECT COUNT(*) FROM dbo.ElderlyProfiles) AS Residents,
       (SELECT COUNT(*) FROM dbo.ResidencyRecords WHERE Status='ACTIVE') AS ActiveStays,
       (SELECT COUNT(*) FROM dbo.Invoices) AS Invoices;
SELECT u.Email,r.RoleName,u.Position FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID=u.RoleID ORDER BY u.UserID;
GO


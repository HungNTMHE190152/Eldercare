-- Run after admission-setup.sql and resident-management.sql, before deploying the WAR.
-- Use sqlcmd -I -b -f 65001. Stop on the first error and roll back the session.
-- Existing contractual amounts and successful payments are preserved.
SET QUOTED_IDENTIFIER ON;
SET XACT_ABORT ON;
BEGIN TRANSACTION;
IF COL_LENGTH('dbo.Invoices','InvoiceKind') IS NULL
    ALTER TABLE dbo.Invoices ADD InvoiceKind varchar(12) NULL, TransferRequestID int NULL REFERENCES dbo.AdmissionRequests(RequestID),
        PeriodStart date NULL, PeriodEnd date NULL, HoldUntil datetime2 NULL;
IF COL_LENGTH('dbo.Contracts','SignedPdf') IS NULL
    ALTER TABLE dbo.Contracts ADD SignedPdf varbinary(max) NULL;
IF COL_LENGTH('dbo.AdmissionRequests','ApprovedRoomFee') IS NULL
    ALTER TABLE dbo.AdmissionRequests ADD ApprovedRoomFee decimal(14,2) NULL, TransferApprover int NULL REFERENCES dbo.Users(UserID);
GO
-- Replace only the legacy unique key on (ContractID, BillingMonth).
DECLARE @key sysname;
SELECT @key=k.name FROM sys.key_constraints k
WHERE k.parent_object_id=OBJECT_ID('dbo.Invoices') AND k.type='UQ'
AND INDEX_COL('dbo.Invoices',k.unique_index_id,1)='ContractID'
AND INDEX_COL('dbo.Invoices',k.unique_index_id,2)='BillingMonth'
AND INDEX_COL('dbo.Invoices',k.unique_index_id,3) IS NULL;
DECLARE @ddl nvarchar(500)=N'ALTER TABLE dbo.Invoices DROP CONSTRAINT '+QUOTENAME(@key);
IF @key IS NOT NULL EXEC sp_executesql @ddl;

UPDATE i SET InvoiceKind=CASE WHEN i.InvoiceCode LIKE 'TRF-%' THEN 'TRANSFER'
    WHEN i.InvoiceCode LIKE 'IN-%' OR DATEDIFF(month,c.StartDate,i.BillingMonth)=0 THEN 'INITIAL' ELSE 'MONTHLY' END,
    TransferRequestID=tr.RequestID,
    HoldUntil=CASE WHEN tr.RequestID IS NOT NULL THEN DATEADD(day,1,CONVERT(datetime2,i.DueDate)) END,
    PeriodStart=CASE WHEN tr.RequestID IS NOT NULL THEN CONVERT(date,i.CreatedAt)
        WHEN DATEDIFF(month,c.StartDate,i.BillingMonth)=0 THEN c.StartDate ELSE i.BillingMonth END,
    BillingMonth=CASE WHEN i.InvoiceCode LIKE 'TRF-%' THEN DATEFROMPARTS(YEAR(i.CreatedAt),MONTH(i.CreatedAt),1) ELSE i.BillingMonth END
FROM dbo.Invoices i JOIN dbo.Contracts c ON i.ContractID=c.ContractID
LEFT JOIN dbo.AdmissionRequests tr ON tr.OriginalRequestID=c.RequestID AND tr.RequestType='TRANSFER'
 AND i.InvoiceCode LIKE CONCAT('TRF-',tr.RequestID,'-%')
WHERE i.InvoiceKind IS NULL;
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE object_id=OBJECT_ID('dbo.Invoices') AND name='UX_StayCycle')
    CREATE UNIQUE INDEX UX_StayCycle ON dbo.Invoices(ContractID,PeriodStart) WHERE InvoiceKind='MONTHLY';
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE object_id=OBJECT_ID('dbo.Invoices') AND name='UX_StayTransfer')
    CREATE UNIQUE INDEX UX_StayTransfer ON dbo.Invoices(TransferRequestID) WHERE TransferRequestID IS NOT NULL;
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE object_id=OBJECT_ID('dbo.Invoices') AND name='UX_StayInitial')
    CREATE UNIQUE INDEX UX_StayInitial ON dbo.Invoices(ContractID) WHERE InvoiceKind='INITIAL' AND Status<>'CANCELLED';

IF OBJECT_ID('dbo.StayAudit') IS NULL BEGIN
    CREATE TABLE dbo.StayAudit (
        EventID bigint IDENTITY PRIMARY KEY, RequestID int NOT NULL REFERENCES dbo.AdmissionRequests(RequestID),
        ActorID int NULL REFERENCES dbo.Users(UserID), ActionName nvarchar(60) NOT NULL, Detail nvarchar(1000) NULL,
        OccurredAt datetime2 NOT NULL DEFAULT SYSDATETIME());
    CREATE INDEX IX_StayAudit ON dbo.StayAudit(RequestID,EventID DESC);
END;
IF OBJECT_ID('dbo.StayAnnex') IS NULL
    CREATE TABLE dbo.StayAnnex (
        ChangeID int PRIMARY KEY REFERENCES dbo.AdmissionRequests(RequestID),
        ContractID int NOT NULL REFERENCES dbo.Contracts(ContractID), Kind varchar(12) NOT NULL,
        EffectiveAt datetime2 NOT NULL, ApprovedBy int NOT NULL REFERENCES dbo.Users(UserID),
        OldLocation nvarchar(400), NewLocation nvarchar(400), OldFee decimal(14,2), NewFee decimal(14,2),
        OldEnd date, NewEnd date, InvoiceID int NULL REFERENCES dbo.Invoices(InvoiceID));
IF OBJECT_ID('dbo.StayRefund') IS NULL
    CREATE TABLE dbo.StayRefund (
        RefundID int IDENTITY PRIMARY KEY, InvoiceID int NOT NULL REFERENCES dbo.Invoices(InvoiceID),
        Amount decimal(14,2) NOT NULL CHECK(Amount>0), Reason nvarchar(500) NOT NULL,
        ApprovedBy int NOT NULL REFERENCES dbo.Users(UserID), ApprovedAt datetime2 DEFAULT SYSDATETIME(),
        Reference nvarchar(100), PaidBy int REFERENCES dbo.Users(UserID), PaidAt datetime2);
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE object_id=OBJECT_ID('dbo.StayRefund') AND name='UX_StayRefundReference')
    CREATE UNIQUE INDEX UX_StayRefundReference ON dbo.StayRefund(Reference) WHERE Reference IS NOT NULL;
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE object_id=OBJECT_ID('dbo.StayRefund') AND name='UX_StayRefundOpen')
    CREATE UNIQUE INDEX UX_StayRefundOpen ON dbo.StayRefund(InvoiceID) WHERE PaidAt IS NULL;

IF NOT EXISTS(SELECT 1 FROM sys.default_constraints WHERE parent_object_id=OBJECT_ID('dbo.Invoices')
    AND parent_column_id=COLUMNPROPERTY(OBJECT_ID('dbo.Invoices'),'InvoiceKind','ColumnId'))
    ALTER TABLE dbo.Invoices ADD CONSTRAINT DF_StayInvoiceKind DEFAULT 'INITIAL' FOR InvoiceKind;
IF EXISTS(SELECT 1 FROM dbo.AdmissionRequests WHERE RequestType='TRANSFER' AND Status='AWAITING_PAYMENT'
    AND ApprovedRoomFee IS NULL)
    THROW 51000,'Reconcile legacy room upgrades before applying this migration.',1;
IF EXISTS(SELECT 1 FROM dbo.Invoices WHERE InvoiceKind='TRANSFER' AND TransferRequestID IS NULL)
    THROW 51001,'Unmatched transfer invoice. Review before migrating.',1;
IF EXISTS(SELECT 1 FROM dbo.ResidencyRecords r JOIN dbo.AdmissionRequests a ON a.RequestID=r.RequestID
    WHERE a.RequestType='TRANSFER' AND r.Status='ACTIVE')
    THROW 51002,'Reconcile legacy resident transfers before migrating.',1;

-- Repair unambiguous legacy links. Do not guess a price for past approvals.
UPDATE c SET ResidencyID=rr.ResidencyID FROM dbo.Contracts c
JOIN dbo.ResidencyRecords rr ON rr.RequestID=c.RequestID AND rr.Status='ACTIVE'
WHERE c.Status='CONFIRMED' AND c.ResidencyID<>rr.ResidencyID
AND NOT EXISTS(SELECT 1 FROM dbo.ResidencyRecords x WHERE x.RequestID=c.RequestID AND x.Status='ACTIVE' AND x.ResidencyID<>rr.ResidencyID);
UPDATE a SET ExpectedEndDate=c.EndDate FROM dbo.AdmissionRequests a JOIN dbo.Contracts c ON c.RequestID=a.RequestID
WHERE a.RequestType='ADMISSION' AND c.Status='CONFIRMED' AND c.EndDate>a.ExpectedEndDate;
-- Legacy /residents transfers were approved before assignment. Return only those to proposal.
UPDATE tr SET Status='PENDING' FROM dbo.AdmissionRequests tr
WHERE tr.RequestType='TRANSFER' AND tr.Status='APPROVED' AND tr.RequestedBedID IS NULL
AND NOT EXISTS(SELECT 1 FROM dbo.Invoices i WHERE i.TransferRequestID=tr.RequestID);
COMMIT;
GO

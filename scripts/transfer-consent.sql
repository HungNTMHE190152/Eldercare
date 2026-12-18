-- Apply once after admission-lifecycle.sql. Existing invoices and stays are unchanged.
SET XACT_ABORT ON;
BEGIN TRANSACTION;
IF OBJECT_ID(N'dbo.TransferOffers', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.TransferOffers (
        TransferID int NOT NULL PRIMARY KEY REFERENCES dbo.AdmissionRequests(RequestID),
        ContractID int NOT NULL REFERENCES dbo.Contracts(ContractID),
        ResidencyID int NOT NULL REFERENCES dbo.ResidencyRecords(ResidencyID),
        TargetBedID int NOT NULL REFERENCES dbo.Beds(BedID),
        PreviousFee decimal(14,2) NOT NULL,
        RoomDifference decimal(14,2) NOT NULL CHECK (RoomDifference >= 0),
        Vat decimal(14,2) NOT NULL CHECK (Vat >= 0),
        PeriodStart date NOT NULL,
        PeriodEnd date NOT NULL,
        HoldUntil datetime2 NOT NULL,
        AcceptedBy int NULL REFERENCES dbo.Users(UserID),
        AcceptedAt datetime2 NULL,
        CHECK (PeriodStart < PeriodEnd AND HoldUntil <= PeriodEnd),
        CHECK ((AcceptedBy IS NULL AND AcceptedAt IS NULL) OR
               (AcceptedBy IS NOT NULL AND AcceptedAt IS NOT NULL AND AcceptedAt < HoldUntil))
    );
END;
IF EXISTS (
    SELECT 1 FROM dbo.AdmissionRequests tr
    LEFT JOIN dbo.TransferOffers o ON o.TransferID=tr.RequestID
    WHERE tr.RequestType='TRANSFER' AND tr.Status='AWAITING_PAYMENT' AND o.AcceptedAt IS NULL
)
    THROW 51001, N'Có yêu cầu chuyển phòng cũ đang chờ thanh toán. Hãy đối soát trước khi nâng cấp.', 1;
COMMIT;
GO

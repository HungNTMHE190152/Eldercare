IF OBJECT_ID(N'dbo.SepayWebhookLogs', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.SepayWebhookLogs (
        LogID INT IDENTITY(1,1) NOT NULL PRIMARY KEY,
        SepayTransactionID BIGINT NOT NULL UNIQUE,
        Gateway NVARCHAR(100) NULL,
        AccountNumber NVARCHAR(50) NULL,
        SubAccount NVARCHAR(50) NULL,
        TransferType NVARCHAR(20) NOT NULL,
        TransferAmount DECIMAL(18, 2) NOT NULL,
        ReferenceCode NVARCHAR(100) NULL,
        ExtractedCode NVARCHAR(100) NULL,
        Content NVARCHAR(1000) NULL,
        TransactionDate NVARCHAR(50) NULL,
        InvoiceID INT NULL REFERENCES dbo.Invoices(InvoiceID),
        PaymentID INT NULL REFERENCES dbo.Payments(PaymentID),
        Outcome NVARCHAR(40) NOT NULL,
        Detail NVARCHAR(500) NULL,
        ProcessedAt DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
        RawPayload NVARCHAR(MAX) NULL
    );
END;

IF NOT EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE name = N'IX_SepayWebhookLogs_InvoiceID_ProcessedAt'
      AND object_id = OBJECT_ID(N'dbo.SepayWebhookLogs')
)
BEGIN
    CREATE INDEX IX_SepayWebhookLogs_InvoiceID_ProcessedAt
        ON dbo.SepayWebhookLogs (InvoiceID, ProcessedAt DESC);
END;

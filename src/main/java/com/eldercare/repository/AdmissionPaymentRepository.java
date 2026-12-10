package com.eldercare.repository;

import com.eldercare.utils.Jdbc;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * SQL for dbo.Invoices and dbo.Payments of the first month before check-in.
 */
public final class AdmissionPaymentRepository {
    private static final String CONTRACT = """
            SELECT c.ContractID AS contractId, c.ContractCode AS contractCode, c.StartDate AS starts,
                   c.RoomFee AS roomRate, c.CareFee AS careRate, a.FamilyUserID AS familyId,
                   e.FullName AS elderly, u.FullName AS family, a.RequestID AS id
            FROM dbo.Contracts c JOIN dbo.AdmissionRequests a ON a.RequestID = c.RequestID
            JOIN dbo.ElderlyProfiles e ON e.ElderlyID = a.ElderlyID
            JOIN dbo.Users u ON u.UserID = a.FamilyUserID
            WHERE c.Status = 'CONFIRMED' AND a.RequestType = 'ADMISSION'
            """;
    private static final String INVOICE_LOOKUP = """
            SELECT i.InvoiceID AS invoiceId, i.InvoiceCode AS invoiceCode, i.Status AS invoiceStatus,
                   i.TotalAmount AS total, c.RequestID AS requestId, c.Status AS contractStatus,
                   a.FamilyUserID AS familyId, a.Status AS requestStatus
            FROM dbo.Invoices i WITH (UPDLOCK, HOLDLOCK)
            JOIN dbo.Contracts c ON c.ContractID = i.ContractID
            JOIN dbo.AdmissionRequests a WITH (UPDLOCK, HOLDLOCK) ON a.RequestID = c.RequestID
            WHERE a.RequestType = 'ADMISSION'
            """;

    /** Admissions with a confirmed contract that are waiting for check-in, plus initial invoice totals. */
    public List<Map<String, Object>> confirmedContracts(Connection connection) throws SQLException {
        return Jdbc.rows(connection, """
                SELECT c.ContractID AS contractId, c.ContractCode AS contractCode, c.StartDate AS starts,
                       c.RoomFee AS roomRate, c.CareFee AS careRate, a.FamilyUserID AS familyId,
                       e.FullName AS elderly, u.FullName AS family, a.RequestID AS id,
                       inv.invoiceCount, inv.invoiceCode, inv.total, inv.verified
                FROM dbo.Contracts c JOIN dbo.AdmissionRequests a ON a.RequestID = c.RequestID
                JOIN dbo.ElderlyProfiles e ON e.ElderlyID = a.ElderlyID
                JOIN dbo.Users u ON u.UserID = a.FamilyUserID
                OUTER APPLY (
                    SELECT COUNT(*) AS invoiceCount,
                           MAX(i.InvoiceCode) AS invoiceCode,
                           MAX(i.TotalAmount) AS total,
                           COALESCE(SUM(p.verified), 0) AS verified
                    FROM dbo.Invoices i
                    OUTER APPLY (
                        SELECT SUM(t.Amount) AS verified
                        FROM dbo.Payments t
                        WHERE t.InvoiceID = i.InvoiceID AND t.Status = 'SUCCESS' AND t.VerifiedAt IS NOT NULL
                    ) p
                    WHERE i.ContractID = c.ContractID
                      AND i.BillingMonth >= DATEFROMPARTS(YEAR(c.StartDate), MONTH(c.StartDate), 1)
                      AND i.BillingMonth < DATEADD(MONTH, 1, DATEFROMPARTS(YEAR(c.StartDate), MONTH(c.StartDate), 1))
                ) inv
                WHERE c.Status = 'CONFIRMED' AND a.RequestType = 'ADMISSION' AND a.Status = 'CONFIRMED'
                ORDER BY c.StartDate, a.RequestID
                """);
    }

    public List<Map<String, Object>> confirmedContract(Connection connection, int requestId) throws SQLException {
        return Jdbc.rows(connection, CONTRACT + " AND a.RequestID = ? AND a.Status = 'CONFIRMED'", requestId);
    }

    public List<Map<String, Object>> familyConfirmedContract(Connection connection, int requestId, int familyUserId)
            throws SQLException {
        return Jdbc.rows(connection, CONTRACT
                + " AND a.RequestID = ? AND a.FamilyUserID = ? AND a.Status IN ('CONFIRMED', 'ADMITTED')",
                requestId, familyUserId);
    }

    /** Invoices of the admission month with the amount already verified. lock holds them until commit. */
    public List<Map<String, Object>> initialInvoices(Connection connection, int requestId, boolean lock) throws SQLException {
        String invoiceHint = lock ? " WITH (UPDLOCK, HOLDLOCK)" : "";
        String paymentHint = lock ? " WITH (HOLDLOCK)" : "";
        return Jdbc.rows(connection, """
                SELECT i.InvoiceID AS invoiceId, i.InvoiceCode AS code, i.Status AS invoiceStatus,
                       i.TotalAmount AS total, COALESCE(p.verified, 0) AS verified,
                       i.TotalAmount - COALESCE(p.verified, 0) AS balance, p.lastVerified AS lastVerified
                FROM dbo.Contracts c
                JOIN dbo.Invoices i%s ON i.ContractID = c.ContractID
                    AND i.BillingMonth >= DATEFROMPARTS(YEAR(c.StartDate), MONTH(c.StartDate), 1)
                    AND i.BillingMonth < DATEADD(MONTH, 1, DATEFROMPARTS(YEAR(c.StartDate), MONTH(c.StartDate), 1))
                OUTER APPLY (
                    SELECT SUM(t.Amount) AS verified, MAX(t.VerifiedAt) AS lastVerified
                    FROM dbo.Payments t%s WHERE t.InvoiceID = i.InvoiceID
                        AND t.Status = 'SUCCESS' AND t.VerifiedAt IS NOT NULL
                ) p
                WHERE c.RequestID = ? AND c.Status = 'CONFIRMED'
                """.formatted(invoiceHint, paymentHint), requestId);
    }

    public List<Map<String, Object>> verifiedPayments(Connection connection, Object invoiceId) throws SQLException {
        return Jdbc.rows(connection, """
                SELECT TransactionCode AS code, GatewayTransactionCode AS gatewayCode,
                       Amount AS amount, PaymentMethod AS method, VerifiedAt AS verified
                FROM dbo.Payments WHERE InvoiceID = ? AND Status = 'SUCCESS' AND VerifiedAt IS NOT NULL
                ORDER BY PaymentID DESC
                """, invoiceId);
    }

    /** Locks the admission request and returns its status, or an empty map. */
    public Map<String, Object> lockRequestStatus(Connection connection, int requestId) throws SQLException {
        return Jdbc.one(connection, """
                SELECT Status AS status FROM dbo.AdmissionRequests WITH (UPDLOCK, HOLDLOCK)
                WHERE RequestID = ? AND RequestType = 'ADMISSION'
                """, requestId);
    }

    public void insertInvoice(Connection connection, Object contractId, String code, LocalDate billingMonth,
                              BigDecimal room, BigDecimal care, LocalDate dueDate, int cashier) throws SQLException {
        Jdbc.update(connection, """
                INSERT INTO dbo.Invoices (ContractID, InvoiceCode, BillingMonth, RoomFee, CareFee, DueDate, CreatedBy)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, contractId, code, billingMonth, room, care, dueDate, cashier);
    }

    /** Records a verified payment. Throws SQLException when the reference was already recorded. */
    public void insertVerifiedPayment(Connection connection, Object invoiceId, Object payer, String reference,
                                      BigDecimal amount, String method) throws SQLException {
        Jdbc.update(connection, """
                INSERT INTO dbo.Payments (InvoiceID, PaidBy, TransactionCode, Amount, PaymentMethod, Status, VerifiedAt)
                VALUES (?, ?, ?, ?, ?, 'SUCCESS', GETDATE())
                """, invoiceId, payer, reference, amount, method);
    }

    /** Records a verified online payment with gateway reference and returns the new PaymentID. */
    public int insertVerifiedPaymentWithGateway(
            Connection connection,
            int invoiceId,
            int payer,
            String transactionCode,
            BigDecimal amount,
            String method,
            String gatewayReference
    ) throws SQLException {
        return Jdbc.insert(connection, """
                INSERT INTO dbo.Payments (InvoiceID, PaidBy, TransactionCode, Amount, PaymentMethod, Status, GatewayTransactionCode, VerifiedAt)
                OUTPUT inserted.PaymentID
                VALUES (?, ?, ?, ?, ?, 'SUCCESS', ?, GETDATE())
                """, invoiceId, payer, transactionCode, amount, method, gatewayReference);
    }

    public boolean paymentExists(Connection connection, String transactionCode) throws SQLException {
        return !Jdbc.one(connection,
                "SELECT PaymentID FROM dbo.Payments WITH (HOLDLOCK) WHERE TransactionCode = ?",
                transactionCode).isEmpty();
    }

    public BigDecimal sumVerifiedAmount(Connection connection, int invoiceId) throws SQLException {
        return (BigDecimal) Jdbc.one(connection, """
                SELECT COALESCE(SUM(Amount), 0) AS verified
                FROM dbo.Payments WITH (HOLDLOCK)
                WHERE InvoiceID = ? AND Status = 'SUCCESS' AND VerifiedAt IS NOT NULL
                """, invoiceId).get("verified");
    }

    public Map<String, Object> findInvoiceById(Connection connection, int invoiceId) throws SQLException {
        return Jdbc.one(connection, INVOICE_LOOKUP + " AND i.InvoiceID = ?", invoiceId);
    }

    public Map<String, Object> findInvoiceByCompactCode(Connection connection, String compactCode) throws SQLException {
        return Jdbc.one(connection, INVOICE_LOOKUP + " AND REPLACE(UPPER(i.InvoiceCode), '-', '') = ?", compactCode);
    }

    public void updateInvoiceStatus(Connection connection, Object invoiceId, String status) throws SQLException {
        Jdbc.update(connection, "UPDATE dbo.Invoices SET Status = ? WHERE InvoiceID = ?", status, invoiceId);
    }

    public void insertAdmissionNotification(Connection connection, int userId, String title, String content)
            throws SQLException {
        Jdbc.update(connection, """
                INSERT INTO dbo.Notifications (UserID, Title, Content, NotificationType)
                VALUES (?, ?, ?, 'ADMISSION')
                """, userId, title, content);
    }

    public void logSepayWebhook(
            Connection connection,
            long txId,
            String gateway,
            String accountNumber,
            String subAccount,
            String transferType,
            BigDecimal amount,
            String referenceCode,
            String extractedCode,
            String content,
            String transactionDate,
            Integer invoiceId,
            Integer paymentId,
            String outcome,
            String detail,
            String rawPayload
    ) throws SQLException {
        Jdbc.update(connection, """
                IF OBJECT_ID(N'dbo.SepayWebhookLogs', N'U') IS NOT NULL
                BEGIN
                    IF EXISTS (SELECT 1 FROM dbo.SepayWebhookLogs WITH (UPDLOCK, HOLDLOCK) WHERE SepayTransactionID = ?)
                        UPDATE dbo.SepayWebhookLogs
                        SET InvoiceID = COALESCE(?, InvoiceID),
                            PaymentID = COALESCE(?, PaymentID),
                            Outcome = ?,
                            Detail = ?,
                            ProcessedAt = SYSUTCDATETIME()
                        WHERE SepayTransactionID = ?;
                    ELSE
                        INSERT INTO dbo.SepayWebhookLogs (
                            SepayTransactionID, Gateway, AccountNumber, SubAccount, TransferType,
                            TransferAmount, ReferenceCode, ExtractedCode, Content, TransactionDate,
                            InvoiceID, PaymentID, Outcome, Detail, RawPayload
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?);
                END
                """,
                txId, invoiceId, paymentId, outcome, detail, txId,
                txId, gateway, accountNumber, subAccount, transferType, amount,
                referenceCode, extractedCode, content, transactionDate,
                invoiceId, paymentId, outcome, detail, rawPayload);
    }

    public List<Map<String, Object>> sepayLogs(Connection connection, int requestId) throws SQLException {
        if (Jdbc.one(connection, "SELECT OBJECT_ID(N'dbo.SepayWebhookLogs', N'U') AS tableId").get("tableId") == null) {
            return List.of();
        }
        return Jdbc.rows(connection, """
                SELECT TOP (10) l.SepayTransactionID AS txId, l.Gateway AS gateway,
                       l.TransferAmount AS amount, l.ReferenceCode AS referenceCode,
                       l.ExtractedCode AS extractedCode, l.Outcome AS outcome,
                       l.Detail AS detail, l.ProcessedAt AS processedAt
                FROM dbo.SepayWebhookLogs l
                JOIN dbo.Invoices i ON i.InvoiceID = l.InvoiceID
                JOIN dbo.Contracts c ON c.ContractID = i.ContractID
                WHERE c.RequestID = ?
                ORDER BY l.LogID DESC
                """, requestId);
    }
}

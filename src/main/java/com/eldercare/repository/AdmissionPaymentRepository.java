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

    /** Admissions with a confirmed contract that are waiting for check-in. */
    public List<Map<String, Object>> confirmedContracts(Connection connection) throws SQLException {
        return Jdbc.rows(connection, CONTRACT + """
                AND a.Status = 'CONFIRMED'
                ORDER BY c.StartDate, a.RequestID
                """);
    }

    public List<Map<String, Object>> confirmedContract(Connection connection, int requestId) throws SQLException {
        return Jdbc.rows(connection, CONTRACT + " AND a.RequestID = ? AND a.Status = 'CONFIRMED'", requestId);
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
                SELECT TransactionCode AS code, Amount AS amount, PaymentMethod AS method, VerifiedAt AS verified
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

    public void updateInvoiceStatus(Connection connection, Object invoiceId, String status) throws SQLException {
        Jdbc.update(connection, "UPDATE dbo.Invoices SET Status = ? WHERE InvoiceID = ?", status, invoiceId);
    }
}

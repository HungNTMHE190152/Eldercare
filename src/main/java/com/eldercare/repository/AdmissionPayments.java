package com.eldercare.repository;

import com.eldercare.model.Account;
import com.eldercare.utils.Jdbc;

import com.eldercare.utils.Database;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;

public final class AdmissionPayments {
    private static final String CONTRACT = """
            SELECT c.ContractID AS contractId, c.ContractCode AS contractCode, c.StartDate AS starts,
                   c.RoomFee AS roomRate, c.CareFee AS careRate, a.FamilyUserID AS familyId,
                   e.FullName AS elderly, u.FullName AS family, a.RequestID AS id
            FROM dbo.Contracts c JOIN dbo.AdmissionRequests a ON a.RequestID = c.RequestID
            JOIN dbo.ElderlyProfiles e ON e.ElderlyID = a.ElderlyID
            JOIN dbo.Users u ON u.UserID = a.FamilyUserID
            WHERE c.Status = 'CONFIRMED' AND a.RequestType = 'ADMISSION'
            """;

    public List<Map<String, Object>> queue() throws SQLException {
        try (var connection = Database.connect()) {
            return Jdbc.rows(connection, CONTRACT + """
                    AND a.Status = 'CONFIRMED'
                    ORDER BY c.StartDate, a.RequestID
                    """);
        }
    }

    public Map<String, Object> detail(int id) throws SQLException {
        try (var connection = Database.connect()) {
            var contract = confirmedContract(connection, id);
            var invoice = initialInvoice(connection, id, false);
            contract.put("invoice", invoice);
            if (invoice.get("invoiceId") != null) {
                contract.put("payments", Jdbc.rows(connection, """
                        SELECT TransactionCode AS code, Amount AS amount, PaymentMethod AS method, VerifiedAt AS verified
                        FROM dbo.Payments WHERE InvoiceID = ? AND Status = 'SUCCESS' AND VerifiedAt IS NOT NULL
                        ORDER BY PaymentID DESC
                        """, invoice.get("invoiceId")));
            }
            return contract;
        }
    }

    public void issue(Account cashier, int id, BigDecimal room, BigDecimal care) throws SQLException {
        Jdbc.transaction(connection -> {
            lockForCashier(connection, cashier, id);
            var contract = confirmedContract(connection, id);
            if (!initialInvoice(connection, id, true).isEmpty()) {
                throw new IllegalStateException("Hồ sơ đã có hóa đơn của tháng tiếp nhận.");
            }
            LocalDate starts = LocalDate.parse(contract.get("starts").toString());
            Jdbc.update(connection, """
                    INSERT INTO dbo.Invoices (ContractID, InvoiceCode, BillingMonth, RoomFee, CareFee, DueDate, CreatedBy)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, contract.get("contractId"), "IN-" + UUID.randomUUID(), starts.withDayOfMonth(1),
                    room, care, starts, cashier.id());
            return null;
        });
    }

    public void record(Account cashier, int id, BigDecimal amount, String method, String reference) throws SQLException {
        try {
            Jdbc.transaction(connection -> {
                lockForCashier(connection, cashier, id);
                var contract = confirmedContract(connection, id);
                var invoice = initialInvoice(connection, id, true);
                if (invoice.get("invoiceId") == null || !Boolean.TRUE.equals(invoice.get("collectible"))) {
                    throw new IllegalStateException("Chưa có hóa đơn hợp lệ để đối soát.");
                }
                var balance = (BigDecimal) invoice.get("balance");
                if (balance.signum() <= 0 || amount.compareTo(balance) > 0) {
                    throw new IllegalArgumentException("Số tiền xác minh phải lớn hơn 0 và không vượt số tiền còn thiếu.");
                }
                Jdbc.update(connection, """
                        INSERT INTO dbo.Payments (InvoiceID, PaidBy, TransactionCode, Amount, PaymentMethod, Status, VerifiedAt)
                        VALUES (?, ?, ?, ?, ?, 'SUCCESS', GETDATE())
                        """, invoice.get("invoiceId"), contract.get("familyId"), reference, amount, method);
                boolean settled = amount.compareTo(balance) == 0;
                String nextStatus = settled ? "PAID" : "OVERDUE".equals(invoice.get("invoiceStatus")) ? "OVERDUE" : "UNPAID";
                Jdbc.update(connection, "UPDATE dbo.Invoices SET Status = ? WHERE InvoiceID = ?",
                        nextStatus, invoice.get("invoiceId"));
                return null;
            });
        } catch (SQLException exception) {
            if (exception.getErrorCode() == 2601 || exception.getErrorCode() == 2627) {
                throw new IllegalArgumentException("Mã giao dịch hoặc số phiếu thu này đã được ghi nhận.");
            }
            throw exception;
        }
    }

    static Map<String, Object> initialInvoice(Connection connection, int requestId, boolean lock) throws SQLException {
        String invoiceHint = lock ? " WITH (UPDLOCK, HOLDLOCK)" : "";
        String paymentHint = lock ? " WITH (HOLDLOCK)" : "";
        var invoices = Jdbc.rows(connection, """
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
        if (invoices.isEmpty()) {
            return Map.of();
        }
        if (invoices.size() != 1) {
            return Map.of("conflict", true);
        }
        var invoice = invoices.getFirst();
        boolean collectible = Set.of("UNPAID", "OVERDUE", "PAID").contains(invoice.get("invoiceStatus"))
                && ((BigDecimal) invoice.get("total")).signum() > 0;
        invoice.put("collectible", collectible);
        invoice.put("paid", collectible && ((BigDecimal) invoice.get("balance")).signum() <= 0);
        return invoice;
    }

    private static Map<String, Object> confirmedContract(Connection connection, int id) throws SQLException {
        var rows = Jdbc.rows(connection, CONTRACT + " AND a.RequestID = ? AND a.Status = 'CONFIRMED'", id);
        if (rows.size() != 1) {
            throw new NoSuchElementException();
        }
        return rows.getFirst();
    }

    private static void lockForCashier(Connection connection, Account cashier, int id) throws SQLException {
        if (!cashier.isCashier()) {
            throw new SecurityException();
        }
        var request = Jdbc.one(connection, """
                SELECT Status AS status FROM dbo.AdmissionRequests WITH (UPDLOCK, HOLDLOCK)
                WHERE RequestID = ? AND RequestType = 'ADMISSION'
                """, id);
        if (!"CONFIRMED".equals(request.get("status"))) {
            throw new IllegalStateException("Hồ sơ chưa xác nhận hợp đồng hoặc đã check-in.");
        }
    }
}

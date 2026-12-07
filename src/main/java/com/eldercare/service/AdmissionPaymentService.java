package com.eldercare.service;

import com.eldercare.constants.Message;
import com.eldercare.model.Account;
import com.eldercare.repository.AdmissionPaymentRepository;
import com.eldercare.utils.Database;
import com.eldercare.utils.Jdbc;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;

/**
 * Cashier work before check-in: issue the first invoice and record verified payments against it.
 */
public final class AdmissionPaymentService {
    private final AdmissionPaymentRepository payments = new AdmissionPaymentRepository();

    public List<Map<String, Object>> queue() throws SQLException {
        try (var connection = Database.connect()) {
            return payments.confirmedContracts(connection);
        }
    }

    /** Contract, first invoice and verified payments of one admission. */
    public Map<String, Object> detail(int id) throws SQLException {
        try (var connection = Database.connect()) {
            var contract = confirmedContract(connection, id);
            var invoice = initialInvoice(connection, id, false);
            contract.put("invoice", invoice);
            if (invoice.get("invoiceId") != null) {
                contract.put("payments", payments.verifiedPayments(connection, invoice.get("invoiceId")));
            }
            return contract;
        }
    }

    /** Creates the invoice of the admission month. The total must be greater than 0. */
    public void issue(Account cashier, int id, BigDecimal room, BigDecimal care) throws SQLException {
        if (room.add(care).signum() == 0) {
            throw new IllegalArgumentException(Message.INVOICE_TOTAL_ZERO);
        }
        Jdbc.transaction(connection -> {
            lockForCashier(connection, cashier, id);
            var contract = confirmedContract(connection, id);
            if (!initialInvoice(connection, id, true).isEmpty()) {
                throw new IllegalStateException(Message.INVOICE_EXISTS);
            }
            LocalDate starts = LocalDate.parse(contract.get("starts").toString());
            payments.insertInvoice(connection, contract.get("contractId"), "IN-" + UUID.randomUUID(),
                    starts.withDayOfMonth(1), room, care, starts, cashier.id());
            return null;
        });
    }

    /** Records money the cashier has verified. The amount cannot exceed what is still owed. */
    public void record(Account cashier, int id, BigDecimal amount, String method, String reference) throws SQLException {
        try {
            Jdbc.transaction(connection -> {
                lockForCashier(connection, cashier, id);
                var contract = confirmedContract(connection, id);
                var invoice = initialInvoice(connection, id, true);
                if (invoice.get("invoiceId") == null || !Boolean.TRUE.equals(invoice.get("collectible"))) {
                    throw new IllegalStateException(Message.INVOICE_MISSING);
                }
                var balance = (BigDecimal) invoice.get("balance");
                if (balance.signum() <= 0 || amount.compareTo(balance) > 0) {
                    throw new IllegalArgumentException(Message.PAYMENT_AMOUNT_OUT_OF_RANGE);
                }
                payments.insertVerifiedPayment(connection, invoice.get("invoiceId"), contract.get("familyId"),
                        reference, amount, method);
                boolean settled = amount.compareTo(balance) == 0;
                String nextStatus = settled ? "PAID" : "OVERDUE".equals(invoice.get("invoiceStatus")) ? "OVERDUE" : "UNPAID";
                payments.updateInvoiceStatus(connection, invoice.get("invoiceId"), nextStatus);
                return null;
            });
        } catch (SQLException exception) {
            if (Jdbc.isDuplicateKey(exception)) {
                throw new IllegalArgumentException(Message.PAYMENT_REFERENCE_TAKEN);
            }
            throw exception;
        }
    }

    /**
     * The invoice of the admission month with "collectible" and "paid" flags.
     * Empty when there is none, and {conflict=true} when there is more than one.
     * Also used by check-in, inside the same transaction.
     */
    public Map<String, Object> initialInvoice(Connection connection, int requestId, boolean lock) throws SQLException {
        var invoices = payments.initialInvoices(connection, requestId, lock);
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

    private Map<String, Object> confirmedContract(Connection connection, int id) throws SQLException {
        var rows = payments.confirmedContract(connection, id);
        if (rows.size() != 1) {
            throw new NoSuchElementException();
        }
        return rows.getFirst();
    }

    private void lockForCashier(Connection connection, Account cashier, int id) throws SQLException {
        if (!cashier.isCashier()) {
            throw new SecurityException();
        }
        if (!"CONFIRMED".equals(payments.lockRequestStatus(connection, id).get("status"))) {
            throw new IllegalStateException(Message.PAYMENT_WRONG_STEP);
        }
    }
}

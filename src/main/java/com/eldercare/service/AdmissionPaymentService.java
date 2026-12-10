package com.eldercare.service;

import com.eldercare.constants.Message;
import com.eldercare.dto.SepayGatewayOrder;
import com.eldercare.dto.SepaySyncResult;
import com.eldercare.dto.SepaySyncResult.Outcome;
import com.eldercare.dto.SepayWebhookPayload;
import com.eldercare.model.Account;
import com.eldercare.model.Role;
import com.eldercare.repository.AdmissionPaymentRepository;
import com.eldercare.utils.Database;
import com.eldercare.utils.Jdbc;
import com.eldercare.utils.SepayClient;
import com.eldercare.utils.SepayConfig;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.SQLException;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Cashier work before check-in and SePay online payment reconciliation.
 */
public final class AdmissionPaymentService {
    private static final Pattern COMPACT_INVOICE_TOKEN = Pattern.compile("IN[0-9A-F]{12,32}");
    private final AdmissionPaymentRepository payments = new AdmissionPaymentRepository();

    public record SyncSummary(int checked, int recorded, int alreadyProcessed, List<SepaySyncResult> applied) {}

    public List<Map<String, Object>> queue() throws SQLException {
        try (var connection = Database.connect()) {
            return payments.confirmedContracts(connection);
        }
    }

    /** Contract, first invoice and verified payments of one admission. */
    public Map<String, Object> detail(int id) throws SQLException {
        return detail(id, SepayConfig.fromEnvironment());
    }

    public Map<String, Object> detail(int id, SepayConfig config) throws SQLException {
        try (var connection = Database.connect()) {
            var contract = confirmedContract(connection, id);
            loadInvoiceAndPayments(connection, id, contract, config);
            contract.put("sepayLogs", payments.sepayLogs(connection, id));
            return contract;
        }
    }

    public Map<String, Object> familySepayDetail(Account account, int id, SepayConfig config) throws SQLException {
        if (account.role() != Role.FAMILY) {
            throw new SecurityException();
        }
        try (var connection = Database.connect()) {
            var rows = payments.familyConfirmedContract(connection, id, account.id());
            if (rows.size() != 1) {
                throw new NoSuchElementException();
            }
            var contract = rows.getFirst();
            loadInvoiceAndPayments(connection, id, contract, config);
            return contract;
        }
    }

    private void loadInvoiceAndPayments(
            Connection connection,
            int requestId,
            Map<String, Object> contract,
            SepayConfig config
    ) throws SQLException {
        var invoice = initialInvoice(connection, requestId, false);
        enrichSepay(invoice, config);
        contract.put("invoice", invoice);
        if (invoice.get("invoiceId") != null) {
            contract.put("payments", payments.verifiedPayments(connection, invoice.get("invoiceId")));
        }
        attachConfigMeta(contract, config);
    }

    private static void attachConfigMeta(Map<String, Object> target, SepayConfig config) {
        target.put("sepayGatewayConfigured", config.isGatewayConfigured());
        target.put("sepayEnv", config.env());
        target.put("sepayCheckoutUrl", config.checkoutInitUrl());
        target.put("sepayConfigured", config.isQrConfigured());
        target.put("sepaySyncConfigured", config.isApiSyncConfigured() || config.isGatewayConfigured());
        target.put("sepayBank", config.bank());
        target.put("sepayAccount", config.accountNumber());
        target.put("sepayAccountName", config.accountName());
    }

    public static void enrichSepay(Map<String, Object> invoice, SepayConfig config) {
        if (!(invoice.get("invoiceId") instanceof Integer invoiceId)) {
            return;
        }
        String paymentCode = config.paymentCode(invoiceId);
        invoice.put("paymentCode", paymentCode);
        BigDecimal balance = (BigDecimal) invoice.get("balance");
        boolean collectible = Boolean.TRUE.equals(invoice.get("collectible"));
        boolean paid = Boolean.TRUE.equals(invoice.get("paid"));
        String qrUrl = (config.isQrConfigured() && collectible && !paid && balance != null && balance.signum() > 0)
                ? config.qrImageUrl(balance, paymentCode)
                : null;
        invoice.put("qrUrl", qrUrl);
    }

    public static Map<String, Object> statusSnapshot(Map<String, Object> invoice) {
        var payload = new LinkedHashMap<String, Object>();
        if (invoice == null || invoice.get("invoiceId") == null) {
            payload.put("hasInvoice", false);
            payload.put("conflict", invoice != null && Boolean.TRUE.equals(invoice.get("conflict")));
            payload.put("paid", false);
            return payload;
        }
        BigDecimal balance = (BigDecimal) invoice.get("balance");
        payload.put("hasInvoice", true);
        payload.put("conflict", false);
        payload.put("invoiceCode", invoice.get("code"));
        payload.put("paymentCode", invoice.get("paymentCode"));
        payload.put("total", invoice.get("total"));
        payload.put("verified", invoice.get("verified"));
        payload.put("balance", balance != null && balance.signum() > 0 ? balance : BigDecimal.ZERO);
        payload.put("collectible", Boolean.TRUE.equals(invoice.get("collectible")));
        payload.put("paid", Boolean.TRUE.equals(invoice.get("paid")));
        payload.put("qrUrl", invoice.get("qrUrl"));
        return payload;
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

    public SepaySyncResult reconcileSepay(SepayWebhookPayload payload, String rawPayload, SepayConfig config)
            throws SQLException {
        if (payload == null || payload.id() <= 0) {
            throw new IllegalArgumentException("Thiếu mã giao dịch SePay hợp lệ.");
        }
        String txCode = "SEPAY-" + payload.id();
        BigDecimal transferAmount = payload.transferAmount() == null ? BigDecimal.ZERO : payload.transferAmount();
        try {
            return Jdbc.transaction(connection -> {
                if (!payload.isIncoming()) {
                    String msg = "Bỏ qua giao dịch tiền ra.";
                    logWebhook(connection, payload, null, null, Outcome.IGNORED_OUT, msg, rawPayload);
                    return new SepaySyncResult(Outcome.IGNORED_OUT, null, null, null, transferAmount, null, false, msg);
                }
                if (transferAmount.signum() <= 0) {
                    String msg = "Số tiền giao dịch không hợp lệ.";
                    logWebhook(connection, payload, null, null, Outcome.INVALID_AMOUNT, msg, rawPayload);
                    return new SepaySyncResult(Outcome.INVALID_AMOUNT, null, null, null, transferAmount, null, false, msg);
                }
                if (!config.matchesAccount(payload.accountNumber(), payload.subAccount())) {
                    String msg = "Số tài khoản thụ hưởng không khớp cấu hình SePay.";
                    logWebhook(connection, payload, null, null, Outcome.ACCOUNT_MISMATCH, msg, rawPayload);
                    return new SepaySyncResult(Outcome.ACCOUNT_MISMATCH, null, null, null, transferAmount, null, false, msg);
                }
                if (payments.paymentExists(connection, txCode)) {
                    return new SepaySyncResult(Outcome.ALREADY_PROCESSED, null, null, null, transferAmount, null, false,
                            "Giao dịch SePay đã được ghi nhận trước đó.");
                }

                var invoice = resolveInvoice(connection, payload.code(), payload.content(), config);
                if (invoice.isEmpty()) {
                    String msg = "Không tìm thấy hóa đơn phù hợp với nội dung chuyển khoản.";
                    logWebhook(connection, payload, null, null, Outcome.UNMATCHED, msg, rawPayload);
                    return new SepaySyncResult(Outcome.UNMATCHED, null, null, null, transferAmount, null, false, msg);
                }

                var settlement = applyInvoicePayment(
                        connection, invoice, txCode, payload.effectiveReference(), "BANK_TRANSFER",
                        transferAmount, config, "SePay"
                );
                if (settlement.result().outcome() != Outcome.ALREADY_PROCESSED) {
                    logWebhook(connection, payload, settlement.result().invoiceId(), settlement.paymentId(),
                            settlement.result().outcome(), settlement.result().message(), rawPayload);
                }
                return settlement.result();
            });
        } catch (SQLException exception) {
            if (Jdbc.isDuplicateKey(exception)) {
                return new SepaySyncResult(Outcome.ALREADY_PROCESSED, null, null, null, transferAmount, null, false,
                        "Giao dịch SePay đã được ghi nhận trước đó.");
            }
            throw exception;
        }
    }

    public SepaySyncResult reconcileGatewayOrder(SepayGatewayOrder order, String rawPayload, SepayConfig config)
            throws SQLException {
        if (order == null || order.effectiveTxKey().isBlank()) {
            throw new IllegalArgumentException("Thiếu mã đơn hàng cổng SePay.");
        }
        String txCode = truncate("SEPAYPG-" + order.effectiveTxKey(), 100);
        BigDecimal amount = order.effectiveAmount();
        var logPayload = gatewayLogPayload(order);
        try {
            return Jdbc.transaction(connection -> {
                if (!order.isCaptured()) {
                    String msg = "Đơn cổng SePay chưa hoàn tất thanh toán (" + defaultString(order.orderStatus(), "UNKNOWN") + ").";
                    logWebhook(connection, logPayload, null, null, Outcome.UNMATCHED, msg, rawPayload);
                    return new SepaySyncResult(Outcome.UNMATCHED, null, null, order.orderInvoiceNumber(), amount, null, false, msg);
                }
                if (order.orderCurrency() != null && !order.orderCurrency().isBlank()
                        && !"VND".equalsIgnoreCase(order.orderCurrency().strip())) {
                    String msg = "Loại tiền tệ không hợp lệ: " + order.orderCurrency();
                    logWebhook(connection, logPayload, null, null, Outcome.INVALID_AMOUNT, msg, rawPayload);
                    return new SepaySyncResult(Outcome.INVALID_AMOUNT, null, null, order.orderInvoiceNumber(), amount, null, false, msg);
                }
                if (amount.signum() <= 0) {
                    String msg = "Số tiền giao dịch cổng SePay không hợp lệ.";
                    logWebhook(connection, logPayload, null, null, Outcome.INVALID_AMOUNT, msg, rawPayload);
                    return new SepaySyncResult(Outcome.INVALID_AMOUNT, null, null, order.orderInvoiceNumber(), amount, null, false, msg);
                }
                if (payments.paymentExists(connection, txCode)) {
                    return new SepaySyncResult(Outcome.ALREADY_PROCESSED, null, null, order.orderInvoiceNumber(), amount, null, true,
                            "Giao dịch cổng SePay đã được ghi nhận trước đó.");
                }

                var invoice = resolveInvoice(connection, order.orderInvoiceNumber(), order.orderDescription(), config);
                if (invoice.isEmpty()) {
                    String msg = "Không tìm thấy hóa đơn khớp mã đơn " + order.orderInvoiceNumber();
                    logWebhook(connection, logPayload, null, null, Outcome.UNMATCHED, msg, rawPayload);
                    return new SepaySyncResult(Outcome.UNMATCHED, null, null, order.orderInvoiceNumber(), amount, null, false, msg);
                }

                String method = "CARD".equalsIgnoreCase(order.paymentMethod()) ? "CARD" : "BANK_TRANSFER";
                String ref = defaultString(order.orderInvoiceNumber(), order.effectiveTxKey());
                var settlement = applyInvoicePayment(
                        connection, invoice, txCode, ref, method, amount, config, "Cổng SePay"
                );
                if (settlement.result().outcome() != Outcome.ALREADY_PROCESSED) {
                    logWebhook(connection, logPayload, settlement.result().invoiceId(), settlement.paymentId(),
                            settlement.result().outcome(), settlement.result().message(), rawPayload);
                }
                return settlement.result();
            });
        } catch (SQLException exception) {
            if (Jdbc.isDuplicateKey(exception)) {
                return new SepaySyncResult(Outcome.ALREADY_PROCESSED, null, null, order.orderInvoiceNumber(), amount, null, true,
                        "Giao dịch cổng SePay đã được ghi nhận trước đó.");
            }
            throw exception;
        }
    }

    public Optional<SepaySyncResult> verifyAndSyncGatewayOrder(
            SepayConfig config,
            SepayClient client,
            String orderInvoiceNumber
    ) throws IOException, InterruptedException, SQLException {
        Optional<SepayGatewayOrder> order = client.fetchGatewayOrderDetail(config, orderInvoiceNumber);
        if (order.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(reconcileGatewayOrder(order.get(), null, config));
    }

    public SyncSummary syncFromSepayApi(SepayConfig config, SepayClient client)
            throws IOException, InterruptedException, SQLException {
        return syncFromSepayApi(config, client, null);
    }

    public SyncSummary syncFromSepayApi(SepayConfig config, SepayClient client, String paymentCodeQuery)
            throws IOException, InterruptedException, SQLException {
        if (!config.isGatewayConfigured() && !config.isApiSyncConfigured()) {
            throw new IllegalStateException("Chưa cấu hình SEPAY_MERCHANT_ID/SEPAY_SECRET_KEY hoặc SEPAY_API_TOKEN.");
        }
        int checked = 0;
        int recorded = 0;
        int alreadyProcessed = 0;
        var applied = new ArrayList<SepaySyncResult>();

        if (config.isGatewayConfigured()) {
            List<SepayGatewayOrder> orders = client.fetchGatewayOrders(config, paymentCodeQuery);
            checked += orders.size();
            for (int i = orders.size() - 1; i >= 0; i--) {
                SepayGatewayOrder order = orders.get(i);
                if (!order.isCaptured()) {
                    continue;
                }
                SepaySyncResult result = reconcileGatewayOrder(order, null, config);
                if (result.applied()) {
                    recorded++;
                    applied.add(result);
                } else if (result.outcome() == Outcome.ALREADY_PROCESSED) {
                    alreadyProcessed++;
                }
            }
        }

        if (config.isApiSyncConfigured()) {
            List<SepayWebhookPayload> transactions = client.fetchRecentTransactions(config);
            checked += transactions.size();
            for (int i = transactions.size() - 1; i >= 0; i--) {
                SepaySyncResult result = reconcileSepay(transactions.get(i), null, config);
                if (result.applied()) {
                    recorded++;
                    applied.add(result);
                } else if (result.outcome() == Outcome.ALREADY_PROCESSED) {
                    alreadyProcessed++;
                }
            }
        }

        return new SyncSummary(checked, recorded, alreadyProcessed, applied);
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

    private record Settlement(SepaySyncResult result, Integer paymentId) {}

    private Settlement applyInvoicePayment(
            Connection connection,
            Map<String, Object> invoice,
            String txCode,
            String gatewayReference,
            String paymentMethod,
            BigDecimal amount,
            SepayConfig config,
            String channelLabel
    ) throws SQLException {
        int invoiceId = (Integer) invoice.get("invoiceId");
        int requestId = (Integer) invoice.get("requestId");
        int familyId = (Integer) invoice.get("familyId");
        String invoiceCode = (String) invoice.get("invoiceCode");
        String invoiceStatus = (String) invoice.get("invoiceStatus");
        String contractStatus = (String) invoice.get("contractStatus");
        String requestStatus = (String) invoice.get("requestStatus");
        BigDecimal total = (BigDecimal) invoice.get("total");
        String paymentCode = config.paymentCode(invoiceId);

        if (!"CONFIRMED".equals(contractStatus)
                || !Set.of("CONFIRMED", "ADMITTED").contains(requestStatus)
                || !Set.of("UNPAID", "OVERDUE", "PAID").contains(invoiceStatus)
                || total == null || total.signum() <= 0) {
            String msg = "Hồ sơ hoặc hóa đơn không ở trạng thái cho phép thu tiền.";
            return new Settlement(
                    new SepaySyncResult(Outcome.UNMATCHED, invoiceId, requestId, paymentCode, amount, null, false, msg),
                    null
            );
        }

        BigDecimal verified = payments.sumVerifiedAmount(connection, invoiceId);
        BigDecimal balance = total.subtract(verified);
        if ("PAID".equals(invoiceStatus) || balance.signum() <= 0) {
            String msg = "Hóa đơn " + invoiceCode + " đã được thanh toán đủ trước đó.";
            return new Settlement(
                    new SepaySyncResult(Outcome.ALREADY_PAID, invoiceId, requestId, paymentCode, amount, BigDecimal.ZERO, true, msg),
                    null
            );
        }

        String gatewayRef = truncate(gatewayReference, 100);
        int paymentId = payments.insertVerifiedPaymentWithGateway(
                connection, invoiceId, familyId, txCode, amount, paymentMethod,
                gatewayRef == null || gatewayRef.isEmpty() ? null : gatewayRef);

        BigDecimal newBalance = balance.subtract(amount);
        boolean settled = newBalance.signum() <= 0;
        String nextStatus = settled ? "PAID" : "OVERDUE".equals(invoiceStatus) ? "OVERDUE" : "UNPAID";
        payments.updateInvoiceStatus(connection, invoiceId, nextStatus);

        Outcome outcome = newBalance.signum() < 0 ? Outcome.OVERPAID
                : settled ? Outcome.RECORDED : Outcome.PARTIAL;
        String note = switch (outcome) {
            case RECORDED -> "Đã ghi nhận " + formatVnd(amount) + " ₫ qua " + channelLabel + " (" + txCode + "). Hóa đơn "
                    + invoiceCode + " đã thanh toán đủ.";
            case PARTIAL -> "Đã ghi nhận " + formatVnd(amount) + " ₫ qua " + channelLabel + " (" + txCode + "). Còn thiếu "
                    + formatVnd(newBalance) + " ₫.";
            case OVERPAID -> "Đã ghi nhận " + formatVnd(amount) + " ₫ qua " + channelLabel + " (" + txCode
                    + "), dư " + formatVnd(newBalance.abs()) + " ₫ so với số phải thu.";
            default -> "";
        };
        String title = settled ? "Đã xác nhận thanh toán qua SePay" : "Đã nhận thanh toán một phần qua SePay";
        payments.insertAdmissionNotification(connection, familyId, title, "Hồ sơ #" + requestId + ": " + note);

        return new Settlement(
                new SepaySyncResult(outcome, invoiceId, requestId, paymentCode, amount,
                        newBalance.signum() > 0 ? newBalance : BigDecimal.ZERO, settled, note),
                paymentId
        );
    }

    private Map<String, Object> resolveInvoice(
            Connection connection,
            String code,
            String content,
            SepayConfig config
    ) throws SQLException {
        OptionalInt extractedId = config.extractInvoiceId(code, content);
        if (extractedId.isPresent()) {
            var byId = payments.findInvoiceById(connection, extractedId.getAsInt());
            if (!byId.isEmpty()) {
                return byId;
            }
        }
        String normalizedCode = SepayConfig.normalizeAlphanumeric(code);
        if (!normalizedCode.isEmpty()) {
            var byCode = payments.findInvoiceByCompactCode(connection, normalizedCode);
            if (!byCode.isEmpty()) {
                return byCode;
            }
        }
        String normalizedContent = SepayConfig.normalizeAlphanumeric(content);
        if (!normalizedContent.isEmpty()) {
            Matcher matcher = COMPACT_INVOICE_TOKEN.matcher(normalizedContent);
            while (matcher.find()) {
                var byToken = payments.findInvoiceByCompactCode(connection, matcher.group());
                if (!byToken.isEmpty()) {
                    return byToken;
                }
            }
        }
        return Map.of();
    }

    private void logWebhook(
            Connection connection,
            SepayWebhookPayload payload,
            Integer invoiceId,
            Integer paymentId,
            Outcome outcome,
            String detail,
            String rawPayload
    ) throws SQLException {
        payments.logSepayWebhook(
                connection,
                payload.id(),
                truncate(payload.gateway(), 100),
                truncate(payload.accountNumber(), 50),
                truncate(payload.subAccount(), 50),
                truncate(defaultString(payload.transferType(), "in"), 20),
                payload.transferAmount() == null ? BigDecimal.ZERO : payload.transferAmount(),
                truncate(payload.effectiveReference(), 100),
                truncate(payload.code(), 100),
                truncate(payload.content(), 1000),
                truncate(payload.transactionDate(), 50),
                invoiceId,
                paymentId,
                outcome.name(),
                truncate(detail, 500),
                rawPayload
        );
    }

    private static SepayWebhookPayload gatewayLogPayload(SepayGatewayOrder order) {
        return new SepayWebhookPayload(
                stablePositiveLong(order.effectiveTxKey()),
                defaultString(order.paymentMethod(), "SEPAY_PG"),
                null,
                null,
                null,
                order.orderInvoiceNumber(),
                order.orderDescription(),
                "in",
                order.orderDescription(),
                order.effectiveAmount(),
                null,
                order.orderId(),
                order.transactionId()
        );
    }

    private static long stablePositiveLong(String key) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(key.getBytes(StandardCharsets.UTF_8));
            long value = ByteBuffer.wrap(digest, 0, 8).getLong() & 0x7FFF_FFFF_FFFF_FFFFL;
            return value == 0 ? 1L : value;
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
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

    private static String formatVnd(BigDecimal value) {
        NumberFormat format = NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN"));
        return format.format(value);
    }

    private static String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.length() <= maxLength ? trimmed : trimmed.substring(0, maxLength);
    }

    private static String defaultString(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.strip();
    }
}

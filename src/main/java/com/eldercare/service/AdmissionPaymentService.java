package com.eldercare.service;

import com.eldercare.constants.Constants;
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
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.SQLException;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import com.eldercare.constants.CenterTime;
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
    private static final Pattern COMPACT_INVOICE_TOKEN = Pattern.compile("(?:IN|TRF[0-9]+)[0-9A-F]{8,32}");
    private static final BigDecimal VAT_DIVISOR = BigDecimal.valueOf(100);
    private static final BigDecimal VAT_MULTIPLIER = BigDecimal.valueOf(Constants.VAT_PERCENT);
    private final AdmissionPaymentRepository payments = new AdmissionPaymentRepository();

    /** Computes 10% VAT rounded to nearest whole VND. */
    public static BigDecimal vatAmount(BigDecimal subtotal) {
        if (subtotal == null || subtotal.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        return subtotal.multiply(VAT_MULTIPLIER).divide(VAT_DIVISOR, 0, RoundingMode.HALF_UP);
    }

    /** Computes room + care + 10% VAT. */
    public static BigDecimal totalWithVat(BigDecimal roomFee, BigDecimal careFee) {
        BigDecimal room = roomFee == null ? BigDecimal.ZERO : roomFee;
        BigDecimal care = careFee == null ? BigDecimal.ZERO : careFee;
        BigDecimal sub = room.add(care);
        return sub.add(vatAmount(sub));
    }

    public record SyncSummary(int checked, int recorded, int alreadyProcessed, List<SepaySyncResult> applied) {}

    public List<Map<String, Object>> queue() throws SQLException {
        try (var connection = Database.connect()) {
            var rows = payments.confirmedContracts(connection);
            for (var row : rows) {
                if (row.get("id") != null) {
                    row.put("admissionCode", AdmissionService.formatAdmissionCode(row.get("id")));
                }
                if (row.get("contractCode") instanceof String cc) {
                    row.put("contractShortCode", AdmissionService.shortCode(cc));
                }
                if (row.get("starts") != null) {
                    row.put("startsVi", AdmissionService.formatDateVi(row.get("starts")));
                }
                if (row.get("family") instanceof String fam) {
                    row.put("familyClean", AdmissionService.cleanPersonName(fam));
                }
            }
            return rows;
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
            return contract;
        }
    }

    public Map<String, Object> familySepayDetail(Account account, int id, SepayConfig config) throws SQLException {
        if (account.role() != Role.FAMILY && account.role() != Role.ELDERLY) {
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
        if ("ADMITTED".equals(contract.get("requestStatus")) && !Jdbc.one(connection, """
                SELECT TOP 1 RequestID FROM dbo.AdmissionRequests WHERE OriginalRequestID=?
                AND RequestType='TRANSFER' AND Status='AWAITING_FAMILY'
                """,requestId).isEmpty()) throw new NoSuchElementException();
        Map<String, Object> activeTransfer = "ADMITTED".equals(contract.get("requestStatus"))
                ? payments.latestTransferWithInvoice(connection, requestId)
                : Map.of();
        Map<String, Object> invoice;
        if (!activeTransfer.isEmpty() && activeTransfer.get("id") instanceof Integer transferId) {
            contract.put("invoiceKind", "TRANSFER");
            contract.put("transfer", activeTransfer);
            invoice = transferInvoice(connection, transferId, false);
        } else {
            contract.put("invoiceKind", "INITIAL");
            invoice = initialInvoice(connection, requestId, false);
        }
        enrichSepay(invoice, config);
        if (invoice.get("code") instanceof String invCode) {
            invoice.put("shortCode", AdmissionService.shortCode(invCode));
        }
        if (contract.get("id") != null || requestId > 0) {
            contract.put("admissionCode", AdmissionService.formatAdmissionCode(contract.get("id") != null ? contract.get("id") : requestId));
        }
        if (contract.get("contractCode") instanceof String cc) {
            contract.put("contractShortCode", AdmissionService.shortCode(cc));
        }
        if (contract.get("starts") != null) {
            contract.put("startsVi", AdmissionService.formatDateVi(contract.get("starts")));
        }
        if (contract.get("family") instanceof String fam) {
            contract.put("familyClean", AdmissionService.cleanPersonName(fam));
        }
        BigDecimal roomRate = contract.get("roomRate") instanceof BigDecimal r ? r : BigDecimal.ZERO;
        BigDecimal careRate = contract.get("careRate") instanceof BigDecimal c ? c : BigDecimal.ZERO;
        BigDecimal subRate = roomRate.add(careRate);
        BigDecimal vatRate = vatAmount(subRate);
        contract.put("subtotalRate", subRate);
        contract.put("vatRate", vatRate);
        contract.put("totalRateWithVat", subRate.add(vatRate));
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

    public List<Map<String, Object>> verifiedPayments(Connection connection, Object invoiceId) throws SQLException {
        return invoiceId == null ? List.of() : payments.verifiedPayments(connection, invoiceId);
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
            BigDecimal vat = vatAmount(room.add(care));
            StayLifecycle.requireHold(connection,id);
            payments.insertInvoice(connection, contract.get("contractId"), "IN-" + UUID.randomUUID(),
                    starts.withDayOfMonth(1), room, care, vat, starts, cashier.id());
            StayLifecycle.audit(connection,id,cashier.id(),"ISSUE_INITIAL",room.add(care).add(vat).toPlainString());
            return null;
        });
    }

    /**
     * Automatically creates the admission month invoice from the confirmed contract's fees if none exists yet.
     * Intended to run inside the contract-confirmation transaction.
     */
    public void ensureInitialInvoice(Connection connection, int requestId) throws SQLException {
        if (!payments.initialInvoices(connection, requestId, true).isEmpty()) {
            return;
        }
        var contract = payments.confirmedContractForInvoice(connection, requestId);
        if (contract.isEmpty()) {
            throw new IllegalStateException(Message.INVOICE_MISSING);
        }
        BigDecimal roomFee = (BigDecimal) contract.get("roomFee");
        BigDecimal careFee = (BigDecimal) contract.get("careFee");
        if (roomFee == null || careFee == null || roomFee.add(careFee).signum() <= 0) {
            throw new IllegalStateException(Message.INVOICE_TOTAL_ZERO);
        }
        LocalDate starts = LocalDate.parse(contract.get("starts").toString());
        BigDecimal vat = vatAmount(roomFee.add(careFee));
        payments.insertInvoice(connection, contract.get("contractId"), "IN-" + UUID.randomUUID(),
                starts.withDayOfMonth(1), roomFee, careFee, vat, starts, (Integer) contract.get("createdBy"));
    }

    /** Creates the supplemental VAT invoice for a room upgrade awaiting payment. */
    String issueTransferInvoice(Connection connection, int transferId) throws SQLException {
        String code = "TRF-" + transferId + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        int inserted = Jdbc.update(connection, """
                INSERT INTO dbo.Invoices(ContractID, InvoiceCode, BillingMonth, InvoiceKind, TransferRequestID,
                    PeriodStart, PeriodEnd, RoomFee, AdditionalFee, DueDate, HoldUntil, CreatedBy)
                SELECT o.ContractID,?,DATEFROMPARTS(YEAR(o.AcceptedAt),MONTH(o.AcceptedAt),1),'TRANSFER',o.TransferID,
                    o.PeriodStart,o.PeriodEnd,o.RoomDifference,o.Vat,CONVERT(date,o.HoldUntil),o.HoldUntil,tr.TransferApprover
                FROM dbo.TransferOffers o JOIN dbo.AdmissionRequests tr ON tr.RequestID=o.TransferID
                WHERE o.TransferID=? AND tr.Status='AWAITING_PAYMENT' AND o.AcceptedBy=tr.FamilyUserID
                    AND o.AcceptedAt IS NOT NULL AND o.RoomDifference+o.Vat>0
                """,code,transferId);
        if (inserted!=1) throw new IllegalStateException(Message.ADMISSION_WRONG_STEP);
        return code;
    }

    public void cancelTransferInvoices(Connection connection, int transferId) throws SQLException {
        payments.cancelTransferInvoices(connection, transferId);
    }

    /** Records money the cashier has verified. The amount cannot exceed what is still owed. */
    public void record(Account cashier, int id, BigDecimal amount, String method, String reference) throws SQLException {
        try {
            Jdbc.transaction(connection -> {
                String requestStatus = lockForCashier(connection, cashier, id);
                var contract = confirmedContract(connection, id);
                Map<String, Object> openTransfer = "ADMITTED".equals(requestStatus)
                        ? payments.openAwaitingTransfer(connection, id)
                        : Map.of();
                var invoice = (!openTransfer.isEmpty() && openTransfer.get("id") instanceof Integer transferId)
                        ? transferInvoice(connection, transferId, true)
                        : initialInvoice(connection, id, true);
                if (invoice.get("invoiceId") == null || !Boolean.TRUE.equals(invoice.get("collectible"))) {
                    throw new IllegalStateException(Message.INVOICE_MISSING);
                }
                if (openTransfer.isEmpty()) {
                    StayLifecycle.requireHold(connection,id);
                } else if (StayLifecycle.expiredUpgrade(connection,id,openTransfer.get("id"),LocalDateTime.now(CenterTime.ZONE))) {
                    throw new IllegalStateException(Message.STAY_EXPIRED);
                }
                if (amount.signum() <= 0) throw new IllegalArgumentException(Message.PAYMENT_AMOUNT_OUT_OF_RANGE);
                var balance = (BigDecimal) invoice.get("balance");
                if (balance.signum() <= 0 || amount.compareTo(balance) > 0) {
                    throw new IllegalArgumentException(Message.PAYMENT_AMOUNT_OUT_OF_RANGE);
                }
                payments.insertVerifiedPayment(connection, invoice.get("invoiceId"), contract.get("familyId"),
                        reference, amount, method);
                StayLifecycle.audit(connection,id,cashier.id(),"PAYMENT",invoice.get("code") + " · " + amount);
                boolean settled = amount.compareTo(balance) == 0;
                String nextStatus = settled ? "PAID" : "OVERDUE".equals(invoice.get("invoiceStatus")) ? "OVERDUE" : "UNPAID";
                payments.updateInvoiceStatus(connection, invoice.get("invoiceId"), nextStatus);
                String invoiceCode = String.valueOf(invoice.get("code"));
                handlePostPaymentEffects(connection, id, contract.get("familyId"), invoiceCode,
                        amount, "tại quầy Thu ngân (" + reference + ")", settled, cashier.id());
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
                    return new SepaySyncResult(Outcome.IGNORED_OUT, null, null, null, transferAmount, null, false,
                            "Bỏ qua giao dịch tiền ra.");
                }
                if (transferAmount.signum() <= 0) {
                    return new SepaySyncResult(Outcome.INVALID_AMOUNT, null, null, null, transferAmount, null, false,
                            "Số tiền giao dịch không hợp lệ.");
                }
                if (!config.matchesAccount(payload.accountNumber(), payload.subAccount())) {
                    return new SepaySyncResult(Outcome.ACCOUNT_MISMATCH, null, null, null, transferAmount, null, false,
                            "Số tài khoản thụ hưởng không khớp cấu hình SePay.");
                }
                if (payments.paymentExists(connection, txCode)) {
                    return new SepaySyncResult(Outcome.ALREADY_PROCESSED, null, null, null, transferAmount, null, false,
                            "Giao dịch SePay đã được ghi nhận trước đó.");
                }

                var invoice = resolveInvoice(connection, payload.code(), payload.content(), config);
                if (invoice.isEmpty()) {
                    return new SepaySyncResult(Outcome.UNMATCHED, null, null, null, transferAmount, null, false,
                            "Không tìm thấy hóa đơn phù hợp với nội dung chuyển khoản.");
                }

                var settlement = applyInvoicePayment(
                        connection, invoice, txCode, payload.effectiveReference(), "BANK_TRANSFER",
                        transferAmount, config, "SePay",
                        defaultString(payload.gateway(), "SePay"), payload.content()
                );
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
        try {
            return Jdbc.transaction(connection -> {
                if (!order.isCaptured()) {
                    return new SepaySyncResult(Outcome.UNMATCHED, null, null, order.orderInvoiceNumber(), amount, null, false,
                            "Đơn cổng SePay chưa hoàn tất thanh toán (" + defaultString(order.orderStatus(), "UNKNOWN") + ").");
                }
                if (order.orderCurrency() != null && !order.orderCurrency().isBlank()
                        && !"VND".equalsIgnoreCase(order.orderCurrency().strip())) {
                    return new SepaySyncResult(Outcome.INVALID_AMOUNT, null, null, order.orderInvoiceNumber(), amount, null, false,
                            "Loại tiền tệ không hợp lệ: " + order.orderCurrency());
                }
                if (amount.signum() <= 0) {
                    return new SepaySyncResult(Outcome.INVALID_AMOUNT, null, null, order.orderInvoiceNumber(), amount, null, false,
                            "Số tiền giao dịch cổng SePay không hợp lệ.");
                }
                if (payments.paymentExists(connection, txCode)) {
                    return new SepaySyncResult(Outcome.ALREADY_PROCESSED, null, null, order.orderInvoiceNumber(), amount, null, true,
                            "Giao dịch cổng SePay đã được ghi nhận trước đó.");
                }

                var invoice = resolveInvoice(connection, order.orderInvoiceNumber(), order.orderDescription(), config);
                if (invoice.isEmpty()) {
                    return new SepaySyncResult(Outcome.UNMATCHED, null, null, order.orderInvoiceNumber(), amount, null, false,
                            "Không tìm thấy hóa đơn khớp mã đơn " + order.orderInvoiceNumber());
                }

                String method = "CARD".equalsIgnoreCase(order.paymentMethod()) ? "CARD" : "BANK_TRANSFER";
                String ref = defaultString(order.orderInvoiceNumber(), order.effectiveTxKey());
                var settlement = applyInvoicePayment(
                        connection, invoice, txCode, ref, method, amount, config, "Cổng SePay",
                        "Cổng SePay (" + defaultString(order.paymentMethod(), "BANK") + ")", order.orderDescription()
                );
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
        return decorateInvoice(payments.initialInvoices(connection, requestId, lock));
    }

    /** Supplemental upgrade invoice for one transfer request, same shape as {@link #initialInvoice}. */
    public Map<String, Object> transferInvoice(Connection connection, int transferId, boolean lock) throws SQLException {
        return decorateInvoice(payments.transferInvoices(connection, transferId, lock));
    }

    private static Map<String, Object> decorateInvoice(List<Map<String, Object>> invoices) {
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
            String channelLabel,
            String gatewayName,
            String gatewayNote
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

        boolean monthly = "MONTHLY".equals(invoice.get("kind"));
        boolean upgrade = "TRANSFER".equals(invoice.get("kind"));
        if (total == null || total.signum() <= 0 || "DRAFT".equals(invoiceStatus)) {
            return new Settlement(new SepaySyncResult(Outcome.UNMATCHED,invoiceId,requestId,paymentCode,
                    amount,null,false,"Hóa đơn chưa phát hành."),null);
        }
        BigDecimal verified = payments.sumVerifiedAmount(connection, invoiceId);
        BigDecimal balance = total.subtract(verified);
        boolean alreadyPaid = "PAID".equals(invoiceStatus) || balance.signum() <= 0;
        boolean closed = !"CONFIRMED".equals(contractStatus) || "CANCELLED".equals(invoiceStatus)
                || !Set.of("CONFIRMED","ADMITTED").contains(requestStatus);
        if (!closed && !alreadyPaid && !monthly) {
            var now = LocalDateTime.now(CenterTime.ZONE);
            if (upgrade) {
                closed = StayLifecycle.expiredUpgrade(connection,requestId,invoice.get("transferId"),now);
            } else {
                var stay = new com.eldercare.repository.AdmissionRepository().latestStay(connection,requestId);
                closed = StayLifecycle.elapsed(stay.get("reservedUntil"),now);
            }
            if (closed) StayLifecycle.tick(connection,requestId,now);
        }
        String gatewayRef = truncate(gatewayReference, 100);
        int paymentId = payments.insertVerifiedPaymentWithGateway(
                connection, invoiceId, familyId, txCode, amount, paymentMethod,
                gatewayRef == null || gatewayRef.isEmpty() ? null : gatewayRef,
                truncate(gatewayName, 100), truncate(gatewayNote, 500));

        StayLifecycle.audit(connection,requestId,null,"SEPAY",invoiceCode + " · " + txCode + " · " + amount);
        if (closed || alreadyPaid) {
            String notice = "Đã nhận thêm " + formatVnd(amount) + " ₫ cho hóa đơn " + invoiceCode
                    + ". Vui lòng đối soát hoàn tiền.";
            payments.insertAdmissionNotification(connection,familyId,"Khoản tiền cần đối soát",notice);
            return new Settlement(new SepaySyncResult(Outcome.OVERPAID,invoiceId,requestId,paymentCode,
                    amount,BigDecimal.ZERO,alreadyPaid,notice),paymentId);
        }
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
        if (settled && !monthly) {
            if (invoiceCode != null && invoiceCode.startsWith("TRF-")) {
                AdmissionService.completeAwaitingTransferOnPayment(connection, invoiceCode, 0);
            } else {
                payments.notifyReceptionists(connection,
                        "Hồ sơ đã thanh toán đủ · sẵn sàng check-in",
                        "Hồ sơ #" + requestId + ": Đã xác minh thanh toán đủ qua " + channelLabel + ".");
            }
        }

        return new Settlement(
                new SepaySyncResult(outcome, invoiceId, requestId, paymentCode, amount,
                        newBalance.signum() > 0 ? newBalance : BigDecimal.ZERO, settled, note),
                paymentId
        );
    }

    private void handlePostPaymentEffects(
            Connection connection,
            int requestId,
            Object familyIdObj,
            String invoiceCode,
            BigDecimal amount,
            String channelDescription,
            boolean settled,
            int actorId
    ) throws SQLException {
        boolean isTransfer = invoiceCode != null && invoiceCode.startsWith("TRF-");
        if (settled && isTransfer) {
            AdmissionService.completeAwaitingTransferOnPayment(connection, invoiceCode, actorId);
        } else if (settled) {
            payments.notifyReceptionists(connection,
                    "Hồ sơ đã thanh toán đủ · sẵn sàng check-in",
                    "Hồ sơ #" + requestId + ": Thu ngân đã xác minh thanh toán đủ hóa đơn đầu kỳ.");
        }
        if (familyIdObj instanceof Integer famId) {
            String title = isTransfer
                    ? (settled ? "Đã thanh toán đủ · đổi phòng hoàn tất" : "Đã ghi nhận thanh toán một phần phí đổi phòng")
                    : (settled ? "Đã xác nhận thanh toán đủ" : "Đã ghi nhận thanh toán một phần");
            String detail = "Hồ sơ #" + requestId + ": Đã xác minh " + formatVnd(amount) + " ₫ " + channelDescription + ".";
            payments.insertAdmissionNotification(connection, famId, title, detail);
        }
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

    private Map<String, Object> confirmedContract(Connection connection, int id) throws SQLException {
        var rows = payments.confirmedContract(connection, id);
        if (rows.size() != 1) {
            throw new NoSuchElementException();
        }
        return rows.getFirst();
    }

    private String lockForCashier(Connection connection, Account cashier, int id) throws SQLException {
        if (!cashier.isCashier()) {
            throw new SecurityException();
        }
        Object status = payments.lockRequestStatus(connection, id).get("status");
        if ("CONFIRMED".equals(status)) {
            return "CONFIRMED";
        }
        if ("ADMITTED".equals(status) && !payments.openAwaitingTransfer(connection, id).isEmpty()) {
            return "ADMITTED";
        }
        throw new IllegalStateException(Message.PAYMENT_WRONG_STEP);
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

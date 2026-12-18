package com.eldercare.controller;

import com.eldercare.constants.Constants;
import com.eldercare.constants.Message;
import com.eldercare.constants.SessionKeys;
import com.eldercare.model.Account;
import com.eldercare.service.AccountService;
import com.eldercare.service.AdmissionPaymentService;
import com.eldercare.service.AdmissionService;
import com.eldercare.utils.AdmissionPdfDocuments;
import com.eldercare.utils.SepayClient;
import com.eldercare.utils.SepayConfig;
import com.eldercare.utils.PageWindow;
import com.eldercare.utils.Validation;
import com.eldercare.view.View;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;

/**
 * Cashier page before check-in: issue the first invoice, record verified payments, and reconcile SePay.
 */
@WebServlet("/admissions/payments/*")
public final class AdmissionPaymentServlet extends HttpServlet {
    private static final String SYNC_NOTICE_KEY = "paymentSyncNotice";
    private final AccountService accounts = new AccountService();
    private final AdmissionPaymentService payments = new AdmissionPaymentService();
    private final AdmissionService admissions = new AdmissionService();
    private final SepayClient sepayClient = new SepayClient();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        handle(request, response, false);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        handle(request, response, true);
    }

    private void handle(HttpServletRequest request, HttpServletResponse response, boolean post)
            throws ServletException, IOException {
        request.setCharacterEncoding("UTF-8");
        response.setHeader("Cache-Control", "no-store");
        var session = request.getSession(false);
        if (session == null || !(session.getAttribute(SessionKeys.USER_ID) instanceof Integer id)) {
            View.redirect(request, response, "/login");
            return;
        }
        try {
            var account = accounts.findActive(id);
            if (account.isEmpty()) {
                session.invalidate();
                View.redirect(request, response, "/login");
                return;
            }
            if (!account.get().isCashier()) {
                View.displayError(response, 403);
                return;
            }
            Object csrf = session.getAttribute(SessionKeys.CSRF);
            request.setAttribute("account", account.get());
            request.setAttribute("role", account.get().role().name());
            request.setAttribute("csrf", csrf);
            String path = Objects.toString(request.getPathInfo(), "/");
            if (!post && "/".equals(path)) {
                var page = PageWindow.of(payments.queue(), request.getParameter("page"), PageWindow.DEFAULT_PAGE_SIZE);
                request.setAttribute("requests", page.getItems());
                request.setAttribute("pagination", page);
                request.setAttribute("paginationPath", "/admissions/payments");
            } else if (!post && path.matches("/[1-9][0-9]{0,8}/(contract-pdf|invoice-pdf)")) {
                String[] segments = path.split("/");
                int admission = Integer.parseInt(segments[1]);
                boolean asAttachment = "1".equals(request.getParameter("download"));
                var docData = admissions.cashierDocumentData(account.get(), admission);
                boolean transfer = "1".equals(request.getParameter("transfer"))
                        || (!"0".equals(request.getParameter("transfer")) && docData.containsKey("transferPayment"));
                if ("contract-pdf".equals(segments[2])) {
                    var signed = new com.eldercare.service.StayLedger().signed(account.get(),admission);
                    if (signed != null) {
                        AdmissionPdfDocuments.writeHttpResponse(response,signed,"hop-dong-"+admission+".pdf",request.getMethod(),asAttachment);
                        return;
                    }
                }
                boolean served = "contract-pdf".equals(segments[2])
                        ? AdmissionPdfDocuments.writeContractPdfResponse(response, docData, "hop-dong-" + admission + ".pdf", request.getMethod(), asAttachment)
                        : AdmissionPdfDocuments.writeInvoicePdfResponse(response, docData,
                                (transfer ? "hoa-don-doi-phong-" : "hoa-don-") + admission + ".pdf",
                                request.getMethod(), asAttachment, transfer);
                if (!served) {
                    View.displayError(response, 404);
                }
                return;
            } else {
                if (!path.matches("/[1-9][0-9]{0,8}")) {
                    View.displayError(response, 404);
                    return;
                }
                int admission = Integer.parseInt(path.substring(1));
                if (post) {
                    if (csrf == null || !csrf.equals(request.getParameter("csrf"))) {
                        View.displayError(response, 403, Message.INVALID_FORM_TOKEN);
                        return;
                    }
                    try {
                        process(request, session, account.get(), admission);
                        View.redirect(request, response, "/admissions/payments/" + admission);
                        return;
                    } catch (IllegalStateException | IllegalArgumentException exception) {
                        response.setStatus(exception instanceof IllegalStateException ? 409 : 400);
                        request.setAttribute("error", exception.getMessage());
                    }
                } else {
                    request.setAttribute("notice", session.getAttribute(SYNC_NOTICE_KEY));
                    session.removeAttribute(SYNC_NOTICE_KEY);
                }
                var entry = payments.detail(admission, SepayConfig.fromEnvironment());
                if (!post && "json".equals(request.getParameter("format"))) {
                    @SuppressWarnings("unchecked")
                    var invoice = (Map<String, Object>) entry.get("invoice");
                    response.setContentType("application/json; charset=UTF-8");
                    SepayClient.mapper().writeValue(response.getWriter(), AdmissionPaymentService.statusSnapshot(invoice));
                    return;
                }
                request.setAttribute("entry", entry);
            }
            var tray = admissions.notificationTray(account.get());
            request.setAttribute("headerNotifications", tray.get("items"));
            request.setAttribute("unreadNotifications", tray.get("unread"));
            View.display(request, response, "admission-payments");
        } catch (NoSuchElementException exception) {
            View.displayError(response, 404);
        } catch (SQLException exception) {
            log("Initial admission payment operation failed", exception);
            View.displayError(response, 503, Message.PAYMENT_UNAVAILABLE);
        }
    }

    private void process(HttpServletRequest request, HttpSession session, Account account, int id) throws SQLException {
        String action = Validation.trimmed(request.getParameter("action"));
        if ("issue".equals(action)) {
            payments.issue(account, id, amount(request, "room"), amount(request, "care"));
        } else if ("record".equals(action)) {
            BigDecimal amount = amount(request, "amount");
            String method = Validation.trimmed(request.getParameter("method"));
            String reference = Validation.trimmed(request.getParameter("reference"));
            if (!Constants.PAYMENT_METHODS.contains(method) || amount.signum() == 0
                    || reference.isBlank() || reference.length() > 100
                    || !"yes".equals(Validation.trimmed(request.getParameter("verified")))) {
                throw new IllegalArgumentException(Message.PAYMENT_FORM_INVALID);
            }
            payments.record(account, id, amount, method, reference);
        } else if ("syncSepay".equals(action)) {
            try {
                var config = SepayConfig.fromEnvironment();
                var detail = payments.detail(id, config);
                @SuppressWarnings("unchecked")
                var invoice = (Map<String, Object>) detail.get("invoice");
                String paymentCode = invoice != null ? Objects.toString(invoice.get("paymentCode"), "") : "";
                var summary = payments.syncFromSepayApi(config, sepayClient, paymentCode.isBlank() ? null : paymentCode);
                session.setAttribute(SYNC_NOTICE_KEY, "Đã kiểm tra " + summary.checked()
                        + " giao dịch SePay: ghi nhận mới " + summary.recorded() + " khoản.");
            } catch (IOException | InterruptedException exception) {
                if (exception instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                throw new IllegalStateException("Không thể đồng bộ giao dịch SePay: " + exception.getMessage());
            }
        } else {
            throw new IllegalArgumentException(Message.INVALID_ACTION);
        }
    }

    /** A whole VND amount without separators. */
    private static BigDecimal amount(HttpServletRequest request, String field) {
        String value = Validation.trimmed(request.getParameter(field));
        if (!Constants.AMOUNT.matcher(value).matches()) {
            throw new IllegalArgumentException(Message.AMOUNT_INVALID);
        }
        return new BigDecimal(value);
    }
}

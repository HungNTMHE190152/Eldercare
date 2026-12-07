package com.eldercare.controller;

import com.eldercare.constants.Constants;
import com.eldercare.constants.Message;
import com.eldercare.constants.SessionKeys;
import com.eldercare.model.Account;
import com.eldercare.service.AccountService;
import com.eldercare.service.AdmissionPaymentService;
import com.eldercare.utils.Validation;
import com.eldercare.view.View;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.NoSuchElementException;
import java.util.Objects;

/**
 * Cashier page before check-in: issue the first invoice and record verified payments.
 */
@WebServlet("/admissions/payments/*")
public final class AdmissionPaymentServlet extends HttpServlet {
    private final AccountService accounts = new AccountService();
    private final AdmissionPaymentService payments = new AdmissionPaymentService();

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
            request.setAttribute("csrf", csrf);
            String path = Objects.toString(request.getPathInfo(), "/");
            if (!post && "/".equals(path)) {
                request.setAttribute("requests", payments.queue());
            } else {
                if (!path.matches("/[1-9][0-9]{0,8}")) {
                    View.displayError(response, 404);
                    return;
                }
                int admission = Integer.parseInt(path.substring(1));
                if (post) {
                    if (csrf == null || !csrf.equals(request.getParameter("csrf"))) {
                        View.displayError(response, 403);
                        return;
                    }
                    try {
                        process(request, account.get(), admission);
                        View.redirect(request, response, "/admissions/payments/" + admission);
                        return;
                    } catch (IllegalStateException | IllegalArgumentException exception) {
                        response.setStatus(exception instanceof IllegalStateException ? 409 : 400);
                        request.setAttribute("error", exception.getMessage());
                    }
                }
                request.setAttribute("entry", payments.detail(admission));
            }
            View.display(request, response, "admission-payments");
        } catch (NoSuchElementException exception) {
            View.displayError(response, 404);
        } catch (SQLException exception) {
            log("Initial admission payment operation failed", exception);
            View.displayError(response, 503, Message.PAYMENT_UNAVAILABLE);
        }
    }

    private void process(HttpServletRequest request, Account account, int id) throws SQLException {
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

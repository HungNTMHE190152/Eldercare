package com.eldercare.controller;

import com.eldercare.repository.AdmissionPayments;
import com.eldercare.model.Account;
import com.eldercare.repository.Accounts;
import com.eldercare.constants.SessionKeys;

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
import java.util.Set;

@WebServlet("/admissions/payments/*")
public final class AdmissionPaymentServlet extends HttpServlet {
    private final Accounts accounts = new Accounts();
    private final AdmissionPayments payments = new AdmissionPayments();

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
            response.sendRedirect(request.getContextPath() + "/login");
            return;
        }
        try {
            var account = accounts.findActive(id);
            if (account.isEmpty()) {
                session.invalidate();
                response.sendRedirect(request.getContextPath() + "/login");
                return;
            }
            if (!account.get().isCashier()) {
                response.sendError(403);
                return;
            }
            Object csrf = session.getAttribute(SessionKeys.CSRF);
            request.setAttribute("csrf", csrf);
            String path = Objects.toString(request.getPathInfo(), "/");
            if (!post && "/".equals(path)) {
                request.setAttribute("requests", payments.queue());
            } else {
                if (!path.matches("/[1-9][0-9]{0,8}")) {
                    response.sendError(404);
                    return;
                }
                int admission = Integer.parseInt(path.substring(1));
                if (post) {
                    if (csrf == null || !csrf.equals(request.getParameter("csrf"))) {
                        response.sendError(403);
                        return;
                    }
                    try {
                        process(request, account.get(), admission);
                        response.sendRedirect(request.getContextPath() + "/admissions/payments/" + admission);
                        return;
                    } catch (IllegalStateException | IllegalArgumentException exception) {
                        response.setStatus(exception instanceof IllegalStateException ? 409 : 400);
                        request.setAttribute("error", exception.getMessage());
                    }
                }
                request.setAttribute("entry", payments.detail(admission));
            }
            request.getRequestDispatcher("/WEB-INF/view/admission-payments.jsp").forward(request, response);
        } catch (NoSuchElementException exception) {
            response.sendError(404);
        } catch (SQLException exception) {
            log("Initial admission payment operation failed", exception);
            response.sendError(503, "Hệ thống đối soát tạm thời không khả dụng.");
        }
    }

    private void process(HttpServletRequest request, Account account, int id) throws SQLException {
        String action = field(request, "action");
        if ("issue".equals(action)) {
            BigDecimal room = amount(request, "room");
            BigDecimal care = amount(request, "care");
            if (room.add(care).signum() == 0) {
                throw new IllegalArgumentException("Tổng khoản phải thu ban đầu phải lớn hơn 0.");
            }
            payments.issue(account, id, room, care);
        } else if ("record".equals(action)) {
            BigDecimal amount = amount(request, "amount");
            String method = field(request, "method");
            String reference = field(request, "reference");
            if (!Set.of("CASH", "BANK_TRANSFER").contains(method) || amount.signum() == 0
                    || reference.isBlank() || reference.length() > 100 || !"yes".equals(field(request, "verified"))) {
                throw new IllegalArgumentException("Nhập số tiền, phương thức, mã giao dịch hoặc số phiếu thu và xác nhận đã đối soát.");
            }
            payments.record(account, id, amount, method, reference);
        } else {
            throw new IllegalArgumentException("Thao tác không hợp lệ.");
        }
    }

    private static BigDecimal amount(HttpServletRequest request, String field) {
        String value = field(request, field);
        if (!value.matches("[0-9]{1,12}")) {
            throw new IllegalArgumentException("Nhập số tiền nguyên theo VND, không dùng dấu phân cách.");
        }
        return new BigDecimal(value);
    }

    private static String field(HttpServletRequest request, String name) {
        return Objects.toString(request.getParameter(name), "").strip();
    }
}

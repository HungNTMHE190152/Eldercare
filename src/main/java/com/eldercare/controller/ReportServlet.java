package com.eldercare.controller;

import com.eldercare.constants.SessionKeys;
import com.eldercare.model.Account;
import com.eldercare.model.Role;
import com.eldercare.service.AccountService;
import com.eldercare.service.NotificationService;
import com.eldercare.service.ReportService;
import com.eldercare.utils.Validation;
import com.eldercare.view.View;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.NoSuchElementException;
import java.util.Objects;

/**
 * Manager Report Management controller (Section 4.14 — 3 dedicated screens):
 * <ul>
 *   <li>Screen 1 — {@code /reports/finance}: Financial, cost structure, debt &amp; payment reminder report</li>
 *   <li>Screen 2 — {@code /reports/users}: Users, residents, family verification &amp; staff performance report</li>
 *   <li>Screen 3 — {@code /reports/operations}: Room/bed occupancy, equipment, clinical &amp; incident report</li>
 * </ul>
 */
@WebServlet("/reports/*")
public final class ReportServlet extends HttpServlet {
    private final AccountService accounts = new AccountService();
    private final NotificationService notifications = new NotificationService();
    private final ReportService reports = new ReportService();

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
        if (session == null || !(session.getAttribute(SessionKeys.USER_ID) instanceof Integer userId)) {
            View.redirect(request, response, "/login");
            return;
        }
        try {
            var signedIn = accounts.findActive(userId);
            if (signedIn.isEmpty()) {
                session.invalidate();
                View.redirect(request, response, "/login");
                return;
            }
            Account account = signedIn.get();
            if (account.role() != Role.MANAGER) {
                throw new SecurityException();
            }

            Object csrf = session.getAttribute(SessionKeys.CSRF);
            if (post && (csrf == null || !csrf.equals(request.getParameter("csrf")))) {
                View.displayError(response, 403);
                return;
            }

            request.setAttribute("account", account);
            request.setAttribute("navUser", account);
            request.setAttribute("unreadCount", notifications.unreadCount(account.id()));
            request.setAttribute("csrf", csrf);

            String path = Objects.toString(request.getPathInfo(), "/");
            if (("/".equals(path) || path.isEmpty()) && !post) {
                View.redirect(request, response, "/reports/finance");
                return;
            }

            if ("/finance".equals(path)) {
                handleFinance(request, response, account, post);
            } else if ("/users".equals(path) && !post) {
                handleUsers(request, response, account);
            } else if ("/operations".equals(path) && !post) {
                handleOperations(request, response, account);
            } else {
                View.displayError(response, 404);
            }
        } catch (SecurityException exception) {
            View.displayError(response, 403, "Chỉ Quản lý trung tâm (Manager) mới có quyền xem báo cáo thống kê.");
        } catch (NoSuchElementException exception) {
            View.displayError(response, 404, exception.getMessage());
        } catch (IllegalArgumentException exception) {
            View.displayError(response, 400, exception.getMessage());
        } catch (SQLException exception) {
            log("Report operation failed", exception);
            View.displayError(response, 503, "Hệ thống báo cáo thống kê tạm thời không khả dụng.");
        }
    }

    private void handleFinance(HttpServletRequest request, HttpServletResponse response, Account account, boolean post)
            throws ServletException, IOException, SQLException {
        String fromMonth = request.getParameter("from");
        String toMonth = request.getParameter("to");
        String status = request.getParameter("status");
        String q = request.getParameter("q");

        if (post) {
            try {
                String action = Validation.text(request.getParameter("action"), 30, true, "Thao tác không hợp lệ.");
                if (!"remind".equals(action)) {
                    throw new IllegalArgumentException("Thao tác không hợp lệ.");
                }
                int invoiceId = Validation.positiveId(request.getParameter("invoiceId"), "Mã hóa đơn không hợp lệ.");
                String code = reports.sendPaymentReminder(account, invoiceId);
                String redirect = buildFinanceRedirect(fromMonth, toMonth, status, q, "reminded", code);
                View.redirect(request, response, redirect);
                return;
            } catch (IllegalArgumentException | IllegalStateException exception) {
                response.setStatus(exception instanceof IllegalStateException ? 409 : 400);
                request.setAttribute("error", exception.getMessage());
            }
        }

        if (!post && "csv".equalsIgnoreCase(request.getParameter("export"))) {
            String csv = reports.exportFinanceCsv(account, fromMonth, toMonth, status, q);
            sendCsv(response, "eldercare-bao-cao-tai-chinh.csv", csv);
            return;
        }

        if ("reminded".equals(request.getParameter("notice"))) {
            String code = Validation.trimmed(request.getParameter("code"));
            request.setAttribute("notice", code.isEmpty()
                    ? "Đã gửi thông báo nhắc thanh toán tới người thân cư dân."
                    : "Đã gửi thông báo nhắc thanh toán cho hóa đơn " + code + " tới người thân cư dân.");
        }

        reports.financeReport(account, fromMonth, toMonth, status, q).forEach(request::setAttribute);
        View.display(request, response, "report-finance");
    }

    private void handleUsers(HttpServletRequest request, HttpServletResponse response, Account account)
            throws ServletException, IOException, SQLException {
        String from = request.getParameter("from");
        String to = request.getParameter("to");
        String role = request.getParameter("role");
        String status = request.getParameter("status");
        String q = request.getParameter("q");

        if ("csv".equalsIgnoreCase(request.getParameter("export"))) {
            String csv = reports.exportUsersCsv(account, from, to, role, status, q);
            sendCsv(response, "eldercare-bao-cao-nguoi-dung.csv", csv);
            return;
        }

        reports.usersReport(account, from, to, role, status, q).forEach(request::setAttribute);
        View.display(request, response, "report-users");
    }

    private void handleOperations(HttpServletRequest request, HttpServletResponse response, Account account)
            throws ServletException, IOException, SQLException {
        String floorId = request.getParameter("floorId");
        String roomTypeId = request.getParameter("roomTypeId");
        String from = request.getParameter("from");
        String to = request.getParameter("to");

        if ("csv".equalsIgnoreCase(request.getParameter("export"))) {
            String csv = reports.exportOperationsCsv(account, floorId, roomTypeId, from, to);
            sendCsv(response, "eldercare-bao-cao-van-hanh.csv", csv);
            return;
        }

        reports.operationsReport(account, floorId, roomTypeId, from, to).forEach(request::setAttribute);
        View.display(request, response, "report-operations");
    }

    private static void sendCsv(HttpServletResponse response, String filename, String content) throws IOException {
        response.setContentType("text/csv; charset=UTF-8");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=\"" + filename + "\"");
        response.getWriter().write(content);
    }

    private static String buildFinanceRedirect(String from, String to, String status, String q,
                                               String notice, String code) {
        var sb = new StringBuilder("/reports/finance?notice=").append(enc(notice));
        if (code != null && !code.isBlank()) sb.append("&code=").append(enc(code));
        if (from != null && !from.isBlank()) sb.append("&from=").append(enc(from));
        if (to != null && !to.isBlank()) sb.append("&to=").append(enc(to));
        if (status != null && !status.isBlank()) sb.append("&status=").append(enc(status));
        if (q != null && !q.isBlank()) sb.append("&q=").append(enc(q));
        return sb.toString();
    }

    private static String enc(String v) {
        return URLEncoder.encode(v, StandardCharsets.UTF_8);
    }
}

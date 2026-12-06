package com.eldercare.controller;

import com.eldercare.dto.CarePlanDraft;
import com.eldercare.dto.CareTaskAssignment;

import com.eldercare.model.Account;
import com.eldercare.repository.Accounts;
import com.eldercare.model.Role;
import com.eldercare.constants.SessionKeys;
import com.eldercare.repository.CareStore;
import com.eldercare.constants.CenterTime;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;

@WebServlet("/care/*")
public final class CareServlet extends HttpServlet {
    private final Accounts accounts = new Accounts();
    private final CareStore care = new CareStore();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException, ServletException {
        handle(request, response, false);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException, ServletException {
        handle(request, response, true);
    }

    private void handle(HttpServletRequest request, HttpServletResponse response, boolean post)
            throws IOException, ServletException {
        request.setCharacterEncoding("UTF-8");
        response.setHeader("Cache-Control", "no-store");
        var session = request.getSession(false);
        if (session == null || !(session.getAttribute(SessionKeys.USER_ID) instanceof Integer userId)) {
            response.sendRedirect(request.getContextPath() + "/login");
            return;
        }
        try {
            var signedIn = accounts.findActive(userId);
            if (signedIn.isEmpty()) {
                session.invalidate();
                response.sendRedirect(request.getContextPath() + "/login");
                return;
            }
            Account account = signedIn.get();
            permit(Set.of(Role.MANAGER, Role.DOCTOR, Role.FAMILY).contains(account.role()) || account.isCareWorker());
            Object csrf = session.getAttribute(SessionKeys.CSRF);
            if (post && (csrf == null || !csrf.equals(request.getParameter("csrf")))) {
                response.sendError(403);
                return;
            }
            request.setAttribute("csrf", csrf);
            request.setAttribute("role", account.role().name());
            request.setAttribute("labels", CareStore.LABELS);
            request.setAttribute("today", LocalDate.now(CenterTime.ZONE).toString());
            String path = Objects.toString(request.getPathInfo(), "/");
            if ("/".equals(path) && !post) {
                care.list(account).forEach(request::setAttribute);
            } else if (path.matches("/(resident|plan|exam)/[1-9][0-9]{0,9}")) {
                String[] parts = path.split("/");
                int id = number(parts[2]);
                String page = parts[1];
                permit(switch (page) {
                    case "resident" -> account.role() == Role.MANAGER;
                    case "exam" -> account.role() == Role.DOCTOR;
                    default -> account.role() == Role.MANAGER || account.role() == Role.FAMILY;
                });
                if (post) {
                    try {
                        String destination = process(request, account, page, id);
                        response.sendRedirect(request.getContextPath() + "/care/" + destination);
                        return;
                    } catch (IllegalStateException | IllegalArgumentException exception) {
                        response.setStatus(exception instanceof IllegalStateException ? 409 : 400);
                        request.setAttribute("error", exception.getMessage());
                    }
                }
                switch (page) {
                    case "resident" -> care.resident(id).forEach(request::setAttribute);
                    case "exam" -> care.exam(account, id).forEach(request::setAttribute);
                    default -> care.plan(account, id).forEach(request::setAttribute);
                }
            } else {
                response.sendError(404);
                return;
            }
            request.getRequestDispatcher("/WEB-INF/view/care.jsp").forward(request, response);
        } catch (SecurityException exception) {
            response.sendError(403);
        } catch (NoSuchElementException | IllegalArgumentException exception) {
            response.sendError(404);
        } catch (SQLException exception) {
            log("Care planning operation failed", exception);
            response.sendError(503, "Hệ thống kế hoạch chăm sóc tạm thời không khả dụng.");
        }
    }

    private String process(HttpServletRequest request, Account account, String page, int id) throws SQLException {
        if ("resident".equals(page)) {
            return "plan/" + care.create(account, id, draft(request, true));
        }
        if ("exam".equals(page)) {
            care.recommend(account, id, field(request, "findings", 4000, false),
                    field(request, "recommendation", 6000, true));
            return "exam/" + id;
        }
        String action = field(request, "action", 20, true);
        if ("assign".equals(action)) {
            permit(account.role() == Role.MANAGER);
            String type = field(request, "type", 30, true);
            if (!Set.of("DAILY_CARE", "NURSING").contains(type)) {
                throw new IllegalArgumentException("Loại công việc không hợp lệ.");
            }
            LocalDateTime at;
            try {
                at = LocalDateTime.parse(field(request, "at", 16, true));
            } catch (DateTimeParseException exception) {
                throw new IllegalArgumentException("Ngày giờ thực hiện không hợp lệ.");
            }
            care.assign(account, id, new CareTaskAssignment(number(request.getParameter("employee")),
                    field(request, "title", 150, true), type, field(request, "description", 4000, false),
                    field(request, "shift", 12, true), at));
            return "plan/" + id;
        }
        return "plan/" + care.transition(account, id, action,
                "feedback".equals(action) ? field(request, "feedback", 4000, true) : null,
                "revise".equals(action) ? draft(request, false) : null);
    }

    private static CarePlanDraft draft(HttpServletRequest request, boolean withDates) {
        LocalDate starts = null;
        LocalDate ends = null;
        if (withDates) {
            try {
                starts = LocalDate.parse(field(request, "starts", 10, true));
                ends = LocalDate.parse(field(request, "ends", 10, true));
                if (starts.isBefore(LocalDate.now(CenterTime.ZONE)) || ends.isBefore(starts)) {
                    throw new IllegalArgumentException("Ngày của kế hoạch không hợp lệ hoặc đã qua.");
                }
            } catch (DateTimeParseException exception) {
                throw new IllegalArgumentException("Ngày của kế hoạch không hợp lệ.");
            }
        }
        return new CarePlanDraft(field(request, "title", 150, true),
                field(request, "description", 6000, true), starts, ends);
    }

    private static String field(HttpServletRequest request, String key, int max, boolean required) {
        String value = Objects.toString(request.getParameter(key), "").strip();
        if (value.length() > max || required && value.isBlank()) {
            throw new IllegalArgumentException("Kiểm tra các trường bắt buộc và độ dài nội dung.");
        }
        return value.isEmpty() ? null : value;
    }

    private static int number(String value) {
        try {
            int id = Integer.parseInt(value);
            if (id > 0) {
                return id;
            }
        } catch (NumberFormatException ignored) {
            // Invalid identifiers receive the same response.
        }
        throw new IllegalArgumentException("Mã mục không hợp lệ.");
    }

    private static void permit(boolean allowed) {
        if (!allowed) {
            throw new SecurityException();
        }
    }
}

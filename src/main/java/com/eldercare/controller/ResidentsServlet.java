package com.eldercare.controller;

import com.eldercare.constants.ResidentLabels;
import com.eldercare.constants.SessionKeys;
import com.eldercare.dto.ResidentRequest;
import com.eldercare.model.Account;
import com.eldercare.model.Role;
import com.eldercare.service.AccountService;
import com.eldercare.repository.ResidentRepository;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.NoSuchElementException;
import java.util.Objects;

@WebServlet("/residents/*")
public final class ResidentsServlet extends HttpServlet {
    private final AccountService accounts = new AccountService();
    private final ResidentRepository residents = new ResidentRepository();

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
            var loggedIn = accounts.findActive(userId);
            if (loggedIn.isEmpty()) {
                session.invalidate();
                response.sendRedirect(request.getContextPath() + "/login");
                return;
            }
            Account actor = loggedIn.get();
            if (!actor.isAdmissionsOperator()) {
                response.sendError(403);
                return;
            }
            Object csrf = session.getAttribute(SessionKeys.CSRF);
            if (post && (csrf == null || !csrf.equals(request.getParameter("csrf")))) {
                response.sendError(403);
                return;
            }
            request.setAttribute("csrf", csrf);
            request.setAttribute("role", actor.role().name());
            request.setAttribute("types", ResidentLabels.TYPES);
            request.setAttribute("labels", ResidentLabels.STATUS);
            String path = Objects.toString(request.getPathInfo(), "/");
            if ("/".equals(path) && !post) {
                if (actor.role() == Role.MANAGER) {
                    residents.queueExpiredContracts();
                }
                request.setAttribute("residents", residents.list(actor));
            } else if (path.matches("/(stay|request)/[1-9][0-9]{0,9}")) {
                String[] parts = path.split("/");
                boolean stayPage = "stay".equals(parts[1]);
                int id = positive(parts[2]);
                if (post) {
                    try {
                        String next = submit(request, actor, stayPage, id);
                        response.sendRedirect(request.getContextPath() + "/residents/" + next);
                        return;
                    } catch (IllegalArgumentException | IllegalStateException exception) {
                        response.setStatus(exception instanceof IllegalStateException ? 409 : 400);
                        request.setAttribute("error", exception.getMessage());
                    }
                }
                if (stayPage) {
                    request.setAttribute("stay", residents.detail(actor, id));
                } else {
                    request.setAttribute("entry", residents.request(actor, id));
                }
            } else {
                response.sendError(404);
                return;
            }
            request.getRequestDispatcher("/WEB-INF/view/residents.jsp").forward(request, response);
        } catch (SecurityException exception) {
            response.sendError(403);
        } catch (NoSuchElementException | IllegalArgumentException exception) {
            response.sendError(404);
        } catch (SQLException exception) {
            log("Resident lifecycle operation failed", exception);
            response.sendError(503, "Quản lý lưu trú tạm thời không khả dụng.");
        }
    }

    private String submit(HttpServletRequest request, Account actor, boolean stayPage, int id) throws SQLException {
        String action = field(request, "action", 15);
        String note = field(request, "note", 500);
        if (stayPage) {
            if (!ResidentLabels.TYPES.containsKey(action)) {
                throw new IllegalArgumentException("Loại yêu cầu không hợp lệ.");
            }
            LocalDate end = "EXTENSION".equals(action) ? endDate(request) : null;
            Integer roomType = "TRANSFER".equals(action) ? positive(request.getParameter("roomType")) : null;
            return "request/" + residents.create(actor, id, new ResidentRequest(action, note, end, roomType));
        }
        switch (action) {
            case "approve", "reject" -> residents.review(actor, id, "approve".equals(action), note);
            case "revoke" -> residents.revoke(actor, id, note);
            case "complete" -> {
                String bed = request.getParameter("bed");
                residents.complete(actor, id, bed == null ? null : positive(bed), note,
                        "yes".equals(request.getParameter("confirmed")));
            }
            default -> throw new IllegalArgumentException("Thao tác không hợp lệ.");
        }
        return "request/" + id;
    }

    private static LocalDate endDate(HttpServletRequest request) {
        try {
            return LocalDate.parse(field(request, "end", 10));
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("Nhập ngày hết hạn mới hợp lệ.");
        }
    }

    private static int positive(String value) {
        try {
            int parsed = Integer.parseInt(value);
            if (parsed > 0) {
                return parsed;
            }
        } catch (NumberFormatException ignored) {
            // Invalid IDs use the same message.
        }
        throw new IllegalArgumentException("Chọn một mục hợp lệ.");
    }

    private static String field(HttpServletRequest request, String name, int max) {
        String value = Objects.toString(request.getParameter(name), "").strip();
        if (value.isEmpty() || value.length() > max) {
            throw new IllegalArgumentException("Điền đủ thông tin bắt buộc và kiểm tra độ dài.");
        }
        return value;
    }
}

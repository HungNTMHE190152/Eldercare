package com.eldercare.controller;

import com.eldercare.constants.EquipmentLabels;
import com.eldercare.constants.SessionKeys;
import com.eldercare.dto.EquipmentDetails;
import com.eldercare.model.Account;
import com.eldercare.model.Role;
import com.eldercare.service.AccountService;
import com.eldercare.repository.EquipmentRepository;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.SQLException;
import java.util.NoSuchElementException;
import java.util.Objects;

@WebServlet("/equipment/*")
public final class EquipmentServlet extends HttpServlet {
    private final AccountService accounts = new AccountService();
    private final EquipmentRepository equipment = new EquipmentRepository();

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
            var active = accounts.findActive(userId);
            if (active.isEmpty()) {
                session.invalidate();
                response.sendRedirect(request.getContextPath() + "/login");
                return;
            }
            Account actor = active.get();
            boolean manager = actor.role() == Role.MANAGER;
            if (!manager && actor.role() != Role.STAFF) {
                response.sendError(403);
                return;
            }
            Object csrf = session.getAttribute(SessionKeys.CSRF);
            if (post && (csrf == null || !csrf.equals(request.getParameter("csrf")))) {
                response.sendError(403);
                return;
            }
            request.setAttribute("csrf", csrf);
            request.setAttribute("manager", manager);
            request.setAttribute("actorId", actor.id());
            request.setAttribute("labels", EquipmentLabels.STATUS);
            request.setAttribute("events", EquipmentLabels.EVENTS);
            request.setAttribute("categories", EquipmentLabels.CATEGORIES);
            String path = Objects.toString(request.getPathInfo(), "/");
            if (!post && "/".equals(path)) {
                String filter = Objects.toString(request.getParameter("filter"), "all");
                var inventory = equipment.inventory();
                var open = inventory.stream().filter(row -> row.get("ticket") != null).toList();
                var mine = open.stream().filter(row -> Integer.valueOf(actor.id()).equals(row.get("assignee"))).toList();
                request.setAttribute("openCount", open.size());
                request.setAttribute("mineCount", mine.size());
                request.setAttribute("filter", ("open".equals(filter) || "mine".equals(filter)) ? filter : "all");
                request.setAttribute("items", "open".equals(filter) ? open : "mine".equals(filter) ? mine : inventory);
            } else if ("/new".equals(path) || path.matches("/[1-9][0-9]{0,9}")) {
                boolean creating = "/new".equals(path);
                if (creating && !manager) {
                    response.sendError(403);
                    return;
                }
                Integer id = creating ? null : number(path.substring(1));
                request.setAttribute("creating", creating);
                if (post) {
                    try {
                        int destination = submit(request, actor, id);
                        response.sendRedirect(request.getContextPath() + "/equipment/" + destination);
                        return;
                    } catch (IllegalArgumentException | IllegalStateException exception) {
                        response.setStatus(exception instanceof IllegalStateException ? 409 : 400);
                        request.setAttribute("error", exception.getMessage());
                        request.setAttribute("saveFailed", "save".equals(request.getParameter("action")));
                    }
                }
                if (id != null) {
                    request.setAttribute("item", equipment.detail(id));
                }
                if (manager) {
                    equipment.options().forEach(request::setAttribute);
                }
            } else {
                response.sendError(404);
                return;
            }
            request.getRequestDispatcher("/WEB-INF/view/equipment.jsp").forward(request, response);
        } catch (SecurityException exception) {
            response.sendError(403);
        } catch (NoSuchElementException | IllegalArgumentException exception) {
            response.sendError(404);
        } catch (SQLException exception) {
            log("Equipment management operation failed", exception);
            response.sendError(503, "Danh mục thiết bị tạm thời không khả dụng.");
        }
    }

    private int submit(HttpServletRequest request, Account actor, Integer id) throws SQLException {
        String action = field(request, "action", 12);
        if ("save".equals(action)) {
            String location = Objects.toString(request.getParameter("location"), "");
            Integer floor = null;
            Integer room = null;
            if (location.startsWith("floor:")) {
                floor = number(location.substring(6));
            } else if (location.startsWith("room:")) {
                room = number(location.substring(5));
            } else if (!location.isEmpty()) {
                throw new IllegalArgumentException("Vị trí thiết bị không hợp lệ.");
            }
            return equipment.save(actor, id, new EquipmentDetails(field(request, "name", 150),
                    field(request, "category", 80), floor, room, field(request, "status", 30)));
        }
        if (id == null) {
            throw new IllegalArgumentException("Cần tạo thiết bị trước.");
        }
        Integer assignee = "assign".equals(action) ? number(request.getParameter("assignee")) : null;
        equipment.process(actor, id, action, field(request, "note", 2000), assignee);
        return id;
    }

    private static String field(HttpServletRequest request, String name, int length) {
        String value = Objects.toString(request.getParameter(name), "").strip();
        if (value.isBlank() || value.length() > length) {
            throw new IllegalArgumentException("Điền đủ thông tin bắt buộc và kiểm tra độ dài nội dung.");
        }
        return value;
    }

    private static int number(String value) {
        try {
            int number = Integer.parseInt(value);
            if (number > 0) {
                return number;
            }
        } catch (NumberFormatException ignored) {
            // Missing and invalid IDs use the same response.
        }
        throw new IllegalArgumentException("Chọn một mục hợp lệ.");
    }
}

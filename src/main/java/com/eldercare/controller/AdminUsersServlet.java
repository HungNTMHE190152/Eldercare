package com.eldercare.controller;

import com.eldercare.model.Account;

import com.eldercare.repository.Accounts;
import com.eldercare.model.Role;
import com.eldercare.constants.SessionKeys;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

@WebServlet("/admin/users")
public final class AdminUsersServlet extends HttpServlet {
    private static final List<String> POSITIONS = List.of("Receptionist", "Cashier", "Caregiver", "Nurse");
    private static final Map<String, String> POSITION_LABELS = Map.of(
            "Receptionist", "Tiếp nhận", "Cashier", "Thu ngân", "Caregiver", "Chăm sóc", "Nurse", "Điều dưỡng");
    private static final Map<String, String> ROLE_LABELS = Map.of(
            "Administrator", "Quản trị viên", "Manager", "Quản lý", "Staff", "Nhân viên",
            "Doctor", "Bác sĩ", "Family", "Người thân", "Elderly", "Cư dân");
    private static final List<String> INTERNAL_ROLES = List.of("Staff", "Manager", "Doctor");
    private static final Pattern EMAIL = Pattern.compile("[^\\s@]+@[^\\s@]+\\.[^\\s@]+");
    private final Accounts accounts = new Accounts();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        handle(request, response, false);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        handle(request, response, true);
    }

    private void handle(HttpServletRequest request, HttpServletResponse response, boolean post)
            throws IOException, ServletException {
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
            if (account.get().role() != Role.ADMINISTRATOR) {
                response.sendError(403);
                return;
            }
            Object token = session.getAttribute(SessionKeys.CSRF);
            if (post && (token == null || !token.equals(request.getParameter("csrf")))) {
                response.sendError(403);
                return;
            }
            if (post) {
                try {
                    String success = change(request);
                    session.setAttribute("adminUsersNotice", success);
                    response.sendRedirect(request.getContextPath() + "/admin/users");
                    return;
                } catch (IllegalArgumentException exception) {
                    response.setStatus(400);
                    request.setAttribute("error", exception.getMessage());
                }
            } else {
                request.setAttribute("notice", session.getAttribute("adminUsersNotice"));
                session.removeAttribute("adminUsersNotice");
            }
            String search = field(request, "q");
            request.setAttribute("accounts", accounts.managedUsers(search.substring(0, Math.min(search.length(), 254))));
            request.setAttribute("csrf", token);
            request.setAttribute("positions", POSITIONS);
            request.setAttribute("positionLabels", POSITION_LABELS);
            request.setAttribute("roleLabels", ROLE_LABELS);
            request.setAttribute("internalRoles", INTERNAL_ROLES);
            request.setAttribute("unlinkedResidents", accounts.unlinkedResidents());
            request.getRequestDispatcher("/WEB-INF/view/admin-users.jsp").forward(request, response);
        } catch (SQLException exception) {
            log("Account administration failed", exception);
            response.sendError(503, "Tạm thời không thể truy cập dữ liệu tài khoản.");
        }
    }

    private String change(HttpServletRequest request) throws SQLException {
        String action = field(request, "action");
        if ("create".equals(action) || "createResident".equals(action)) {
            boolean resident = "createResident".equals(action);
            String role = field(request, "role");
            String name = field(request, "name");
            String email = field(request, "email").toLowerCase(Locale.ROOT);
            String phone = field(request, "phone");
            String password = Objects.toString(request.getParameter("password"), "");
            if ((!resident && (!INTERNAL_ROLES.contains(role) || name.isEmpty() || name.length() > 150)) || email.length() > 254
                    || !EMAIL.matcher(email).matches() || phone.length() > 20 || password.length() < 15
                    || password.length() > 128 || !password.equals(request.getParameter("confirmPassword"))) {
                throw new IllegalArgumentException("Kiểm tra thông tin tài khoản và nhập hai mật khẩu giống nhau từ 15 đến 128 ký tự.");
            }
            boolean created = resident ? accounts.createResident(userId(request), email, phone, password)
                    : accounts.create(name, email, phone, password, role, "Staff".equals(role) ? position(request) : null);
            if (!created) {
                throw new IllegalArgumentException("Email này đã được sử dụng.");
            }
            return resident ? "Đã tạo và liên kết tài khoản Cư dân." : "Đã tạo tài khoản " + ROLE_LABELS.get(role) + ".";
        }
        if (!Set.of("position", "lock", "unlock").contains(action)) {
            throw new IllegalArgumentException("Thao tác không hợp lệ.");
        }
        int id = userId(request);
        if ("position".equals(action)) {
            if (!accounts.updatePosition(id, position(request))) {
                throw new IllegalArgumentException("Tài khoản nhân viên không còn khả dụng.");
            }
            return "Đã cập nhật chức vụ nhân viên.";
        }
        boolean active = "unlock".equals(action);
        if (!accounts.updateStatus(id, active)) {
            throw new IllegalArgumentException("Không thể đổi trạng thái tài khoản này. Vui lòng tải lại danh sách.");
        }
        return active ? "Đã mở khóa tài khoản." : "Đã khóa tài khoản.";
    }

    private static int userId(HttpServletRequest request) {
        try {
            int id = Integer.parseInt(field(request, "id"));
            if (id > 0) {
                return id;
            }
        } catch (NumberFormatException ignored) {
            // Invalid identifiers use the same response.
        }
        throw new IllegalArgumentException("Tài khoản không hợp lệ.");
    }

    private static String position(HttpServletRequest request) {
        String position = field(request, "position");
        if (!POSITIONS.contains(position)) {
            throw new IllegalArgumentException("Vui lòng chọn chức vụ nhân viên hợp lệ.");
        }
        return position;
    }

    private static String field(HttpServletRequest request, String key) {
        return Objects.toString(request.getParameter(key), "").strip();
    }
}

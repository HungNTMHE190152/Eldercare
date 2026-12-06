package com.eldercare.controller;

import com.eldercare.repository.Accounts;
import com.eldercare.constants.SessionKeys;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

@WebServlet("/profile")
public final class ProfileServlet extends HttpServlet {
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
            Object csrf = session.getAttribute(SessionKeys.CSRF);
            if (post) {
                if (csrf == null || !csrf.equals(request.getParameter("csrf"))) {
                    response.sendError(403);
                    return;
                }
                String action = parameter(request, "action");
                try {
                    String notice = switch (action) {
                        case "profile" -> save(request, id);
                        case "password" -> changePassword(request, id);
                        default -> throw new IllegalArgumentException("Thao tác không hợp lệ.");
                    };
                    if ("password".equals(action)) {
                        session.invalidate();
                        request.getSession().setAttribute("passwordResetDone", true);
                        response.sendRedirect(request.getContextPath() + "/login");
                        return;
                    }
                    session.setAttribute("profileNotice", notice);
                    response.sendRedirect(request.getContextPath() + "/profile");
                    return;
                } catch (IllegalArgumentException exception) {
                    response.setStatus(400);
                    request.setAttribute("error", exception.getMessage());
                    request.setAttribute("failedAction", action);
                }
            }
            var profile = accounts.profile(id);
            if (profile.isEmpty()) {
                session.invalidate();
                response.sendRedirect(request.getContextPath() + "/login");
                return;
            }
            request.setAttribute("profile", profile);
            request.setAttribute("account", account.get());
            request.setAttribute("csrf", csrf);
            request.setAttribute("notice", session.getAttribute("profileNotice"));
            session.removeAttribute("profileNotice");
            request.getRequestDispatcher("/WEB-INF/view/profile.jsp").forward(request, response);
        } catch (SQLException exception) {
            log("Profile operation failed", exception);
            response.sendError(503, "Hồ sơ tạm thời không khả dụng.");
        }
    }

    private String save(HttpServletRequest request, int id) throws SQLException {
        String name = parameter(request, "name").strip();
        String email = parameter(request, "email").strip().toLowerCase(Locale.ROOT);
        String phone = parameter(request, "phone").strip();
        String current = parameter(request, "emailPassword");
        if (name.isEmpty() || name.length() > 150 || email.length() > 254 || !EMAIL.matcher(email).matches()
                || phone.length() > 20 || current.length() > 128) {
            throw new IllegalArgumentException("Kiểm tra họ tên, email và số điện thoại.");
        }
        if (!accounts.updateProfile(id, name, email, phone, current)) {
            throw new IllegalArgumentException("Tài khoản vừa thay đổi. Vui lòng tải lại hồ sơ.");
        }
        return "Đã cập nhật hồ sơ.";
    }

    private String changePassword(HttpServletRequest request, int id) throws SQLException {
        String current = parameter(request, "currentPassword");
        String next = parameter(request, "newPassword");
        if (current.isEmpty() || current.length() > 128 || next.length() < 15 || next.length() > 128) {
            throw new IllegalArgumentException("Nhập mật khẩu hiện tại và dùng từ 15 đến 128 ký tự cho mật khẩu mới.");
        }
        if (!next.equals(parameter(request, "confirmPassword"))) {
            throw new IllegalArgumentException("Xác nhận mật khẩu mới chưa khớp.");
        }
        if (current.equals(next)) {
            throw new IllegalArgumentException("Mật khẩu mới phải khác mật khẩu hiện tại.");
        }
        if (!accounts.changePassword(id, current, next)) {
            throw new IllegalArgumentException("Mật khẩu hiện tại không đúng hoặc tài khoản vừa thay đổi.");
        }
        return "Đã đổi mật khẩu. Dùng mật khẩu mới cho lần đăng nhập tiếp theo.";
    }

    private static String parameter(HttpServletRequest request, String name) {
        return Objects.toString(request.getParameter(name), "");
    }
}

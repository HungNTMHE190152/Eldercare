package com.eldercare.controller;

import com.eldercare.model.Account;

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
import java.util.UUID;
import java.util.regex.Pattern;

@WebServlet({"/login", "/register", "/logout"})
public final class AuthServlet extends HttpServlet {
    private static final Pattern EMAIL = Pattern.compile("[^\\s@]+@[^\\s@]+\\.[^\\s@]+");
    private final Accounts accounts = new Accounts();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        if ("/logout".equals(request.getServletPath())) {
            response.setHeader("Allow", "POST");
            response.sendError(405);
            return;
        }
        var session = request.getSession(false);
        if (session != null && session.getAttribute(SessionKeys.USER_ID) != null) {
            response.sendRedirect(request.getContextPath() + "/portal");
            return;
        }
        boolean registering = "/register".equals(request.getServletPath());
        if (!registering && session != null && Boolean.TRUE.equals(session.getAttribute("registered"))) {
            session.removeAttribute("registered");
            request.setAttribute("registered", true);
        }
        if (!registering && session != null && Boolean.TRUE.equals(session.getAttribute("passwordResetDone"))) {
            session.removeAttribute("passwordResetDone");
            request.setAttribute("passwordResetDone", true);
        }
        render(request, response, registering, null);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        request.setCharacterEncoding("UTF-8");
        var session = request.getSession(false);
        if (session == null || session.getAttribute(SessionKeys.CSRF) == null
                || !Objects.equals(session.getAttribute(SessionKeys.CSRF), request.getParameter(SessionKeys.CSRF))) {
            response.sendError(403, "Invalid form token");
            return;
        }
        if ("/logout".equals(request.getServletPath())) {
            session.invalidate();
            response.sendRedirect(request.getContextPath() + "/");
            return;
        }
        if (session.getAttribute(SessionKeys.USER_ID) != null) {
            response.sendRedirect(request.getContextPath() + "/portal");
            return;
        }

        boolean registering = "/register".equals(request.getServletPath());
        String email = field(request, "email").toLowerCase(Locale.ROOT);
        String password = Objects.toString(request.getParameter("password"), "");
        String name = field(request, "fullName");
        String phone = field(request, "phone");
        request.setAttribute("email", email);
        request.setAttribute("fullName", name);
        request.setAttribute("phone", phone);

        if (email.length() > 254 || !EMAIL.matcher(email).matches() || password.isEmpty()
                || password.length() > 128) {
            render(request, response, registering, "Hãy kiểm tra địa chỉ email và mật khẩu.");
            return;
        }
        try {
            if (registering) {
                if (name.isEmpty() || name.length() > 150 || phone.length() > 20 || password.length() < 15
                        || !password.equals(request.getParameter("confirmPassword"))) {
                    render(request, response, true,
                            "Kiểm tra thông tin và nhập hai mật khẩu giống nhau, ít nhất 15 ký tự.");
                } else if (accounts.registerFamily(name, email, phone, password)) {
                    session.setAttribute("registered", true);
                    response.sendRedirect(request.getContextPath() + "/login");
                } else {
                    render(request, response, true, "Email này đã được sử dụng. Bạn có thể đăng nhập bằng email đó.");
                }
                return;
            }

            var account = accounts.authenticate(email, password);
            if (account.isEmpty()) {
                render(request, response, false, "Email, mật khẩu hoặc trạng thái tài khoản không hợp lệ.");
                return;
            }
            request.changeSessionId();
            session.setAttribute(SessionKeys.USER_ID, account.get().account().id());
            session.setAttribute(SessionKeys.PASSWORD_STAMP, account.get().passwordStamp());
            session.setAttribute(SessionKeys.CSRF, UUID.randomUUID().toString());
            response.sendRedirect(request.getContextPath() + account.get().account().role().path());
        } catch (SQLException exception) {
            log("Account database operation failed", exception);
            response.setStatus(503);
            render(request, response, registering, "Tạm thời không thể kết nối hệ thống tài khoản. Vui lòng thử lại.");
        }
    }

    private static String field(HttpServletRequest request, String name) {
        return Objects.toString(request.getParameter(name), "").strip();
    }

    private void render(HttpServletRequest request, HttpServletResponse response, boolean registering, String error)
            throws ServletException, IOException {
        var session = request.getSession();
        if (session.getAttribute(SessionKeys.CSRF) == null) {
            session.setAttribute(SessionKeys.CSRF, UUID.randomUUID().toString());
        }
        response.setHeader("Cache-Control", "no-store");
        request.setAttribute(SessionKeys.CSRF, session.getAttribute(SessionKeys.CSRF));
        request.setAttribute("registering", registering);
        request.setAttribute("error", error);
        request.getRequestDispatcher("/WEB-INF/view/auth.jsp").forward(request, response);
    }
}

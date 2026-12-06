package com.eldercare.controller;

import com.eldercare.repository.PasswordResetStore;
import com.eldercare.utils.ResetMailer;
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
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

@WebServlet({"/forgot-password", "/reset-password"})
public final class PasswordResetServlet extends HttpServlet {
    private static final Pattern EMAIL = Pattern.compile("[^\\s@]+@[^\\s@]+\\.[^\\s@]+");
    private record Challenge(String email, String nonce) {}
    private static final String CHALLENGE_KEY = "resetChallenge";
    private final PasswordResetStore resets = new PasswordResetStore();
    private final ResetMailer mailer = new ResetMailer();
    private final ThreadPoolExecutor queue = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(64));

    @Override
    public void destroy() {
        queue.shutdownNow();
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        boolean reset = "/reset-password".equals(request.getServletPath());
        render(request, response, reset, null);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        request.setCharacterEncoding("UTF-8");
        var session = request.getSession(false);
        if (session == null || session.getAttribute(SessionKeys.CSRF) == null
                || !session.getAttribute(SessionKeys.CSRF).equals(request.getParameter("csrf"))) {
            response.sendError(403);
            return;
        }
        if ("/forgot-password".equals(request.getServletPath())) {
            String email = parameter(request, "email").strip().toLowerCase(Locale.ROOT);
            if (email.length() > 254 || !EMAIL.matcher(email).matches()) {
                response.setStatus(400);
                render(request, response, false, "Vui lòng nhập email hợp lệ.");
                return;
            }
            if (!mailer.configured()) {
                response.setStatus(503);
                render(request, response, false, "Dịch vụ gửi OTP chưa được cấu hình.");
                return;
            }
            var existing = session.getAttribute(CHALLENGE_KEY);
            var challenge = existing instanceof Challenge current && current.email().equals(email)
                    ? current : new Challenge(email, UUID.randomUUID().toString());
            try {
                queue.execute(() -> deliver(challenge));
            } catch (RejectedExecutionException exception) {
                response.setStatus(503);
                render(request, response, false, "Hệ thống đang bận. Vui lòng thử lại sau.");
                return;
            }
            session.setAttribute(CHALLENGE_KEY, challenge);
            response.sendRedirect(request.getContextPath() + "/reset-password");
            return;
        }

        String code = parameter(request, "code").strip();
        String password = parameter(request, "password");
        try {
            if (!code.matches("[0-9]{6}") || password.length() < 15 || password.length() > 128
                    || !password.equals(parameter(request, "confirmPassword"))) {
                response.setStatus(400);
                render(request, response, true, "Nhập OTP gồm 6 số và hai mật khẩu mới giống nhau, từ 15 đến 128 ký tự.");
                return;
            }
            if (!(session.getAttribute(CHALLENGE_KEY) instanceof Challenge challenge)
                    || !resets.reset(challenge.email(), challenge.nonce(), code, password)) {
                response.setStatus(400);
                render(request, response, true, "Mã OTP không đúng, đã hết hạn hoặc đã hết lượt thử.");
                return;
            }
            session.invalidate();
            request.getSession().setAttribute("passwordResetDone", true);
            response.sendRedirect(request.getContextPath() + "/login");
        } catch (SQLException exception) {
            unavailable(response, exception);
        }
    }

    private void deliver(Challenge challenge) {
        try {
            var message = resets.issue(challenge.email(), challenge.nonce());
            if (message.isPresent()) {
                mailer.send(message.get());
            }
        } catch (Exception exception) {
            log("Could not deliver password reset message (" + exception.getClass().getSimpleName() + ")");
        }
    }

    private void unavailable(HttpServletResponse response, SQLException exception) throws IOException {
        log("Password reset database operation failed", exception);
        response.sendError(503, "Đặt lại mật khẩu tạm thời không khả dụng.");
    }

    private void render(HttpServletRequest request, HttpServletResponse response, boolean reset, String error)
            throws ServletException, IOException {
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("Referrer-Policy", "no-referrer");
        var session = request.getSession();
        if (session.getAttribute(SessionKeys.CSRF) == null) {
            session.setAttribute(SessionKeys.CSRF, UUID.randomUUID().toString());
        }
        request.setAttribute("csrf", session.getAttribute(SessionKeys.CSRF));
        request.setAttribute("reset", reset);
        request.setAttribute("hasChallenge", session.getAttribute(CHALLENGE_KEY) != null);
        request.setAttribute("error", error);
        request.getRequestDispatcher("/WEB-INF/view/password-reset.jsp").forward(request, response);
    }

    private static String parameter(HttpServletRequest request, String key) {
        return Objects.toString(request.getParameter(key), "");
    }
}

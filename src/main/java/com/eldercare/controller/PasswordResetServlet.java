package com.eldercare.controller;

import com.eldercare.constants.Constants;
import com.eldercare.constants.Message;
import com.eldercare.constants.SessionKeys;
import com.eldercare.service.PasswordResetService;
import com.eldercare.utils.Validation;
import com.eldercare.view.View;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Forgotten password: request a code by email, then enter it with a new password in the same browser.
 */
@WebServlet({"/forgot-password", "/reset-password"})
public final class PasswordResetServlet extends HttpServlet {
    /** Ties the code to the browser that asked for it. */
    private record Challenge(String email, String nonce) {}
    private static final String CHALLENGE_KEY = "resetChallenge";
    private final PasswordResetService resets = new PasswordResetService();
    /** Sends mail in the background so the page does not reveal whether the email exists. */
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
            View.displayError(response, 403, Message.INVALID_FORM_TOKEN);
            return;
        }
        if ("/forgot-password".equals(request.getServletPath())) {
            String email = Validation.trimmed(request.getParameter("email")).toLowerCase(Locale.ROOT);
            if (!Validation.isEmail(email)) {
                response.setStatus(400);
                render(request, response, false, Message.RESET_EMAIL_INVALID);
                return;
            }
            if (!resets.canDeliver()) {
                response.setStatus(503);
                render(request, response, false, Message.RESET_NOT_CONFIGURED);
                return;
            }
            var existing = session.getAttribute(CHALLENGE_KEY);
            var challenge = existing instanceof Challenge current && current.email().equals(email)
                    ? current : new Challenge(email, UUID.randomUUID().toString());
            try {
                queue.execute(() -> deliver(challenge));
            } catch (RejectedExecutionException exception) {
                response.setStatus(503);
                render(request, response, false, Message.RESET_BUSY);
                return;
            }
            session.setAttribute(CHALLENGE_KEY, challenge);
            View.redirect(request, response, "/reset-password");
            return;
        }

        String code = Validation.trimmed(request.getParameter("code"));
        String password = Validation.raw(request.getParameter("password"));
        try {
            if (!Constants.OTP.matcher(code).matches() || !Validation.isPasswordLength(password)
                    || !password.equals(Validation.raw(request.getParameter("confirmPassword")))) {
                response.setStatus(400);
                render(request, response, true, Message.RESET_FORM_INVALID.formatted(Constants.OTP_LENGTH, Constants.MIN_PASSWORD, Constants.MAX_PASSWORD));
                return;
            }
            if (!(session.getAttribute(CHALLENGE_KEY) instanceof Challenge challenge)
                    || !resets.reset(challenge.email(), challenge.nonce(), code, password)) {
                response.setStatus(400);
                render(request, response, true, Message.RESET_CODE_REJECTED);
                return;
            }
            session.invalidate();
            request.getSession().setAttribute("passwordResetDone", true);
            View.redirect(request, response, "/login");
        } catch (SQLException exception) {
            log("Password reset database operation failed", exception);
            View.displayError(response, 503, Message.RESET_UNAVAILABLE);
        }
    }

    private void deliver(Challenge challenge) {
        try {
            resets.deliver(challenge.email(), challenge.nonce());
        } catch (Exception exception) {
            log("Could not deliver password reset message (" + exception.getClass().getSimpleName() + ")");
        }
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
        View.display(request, response, "password-reset");
    }
}

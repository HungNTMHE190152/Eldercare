package com.eldercare.controller;

import com.eldercare.constants.Constants;
import com.eldercare.constants.Message;
import com.eldercare.constants.SessionKeys;
import com.eldercare.service.AccountService;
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

/**
 * "My profile" for every role: edit name, email and phone, or change the password.
 */
@WebServlet("/profile")
public final class ProfileServlet extends HttpServlet {
    private final AccountService accounts = new AccountService();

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
            View.redirect(request, response, "/login");
            return;
        }
        try {
            var account = accounts.findActive(id);
            if (account.isEmpty()) {
                session.invalidate();
                View.redirect(request, response, "/login");
                return;
            }
            Object csrf = session.getAttribute(SessionKeys.CSRF);
            if (post) {
                if (csrf == null || !csrf.equals(request.getParameter("csrf"))) {
                    View.displayError(response, 403, Message.INVALID_FORM_TOKEN);
                    return;
                }
                String action = Validation.raw(request.getParameter("action"));
                try {
                    String notice = switch (action) {
                        case "profile" -> save(request, id);
                        case "password" -> changePassword(request, id);
                        default -> throw new IllegalArgumentException(Message.INVALID_ACTION);
                    };
                    if ("password".equals(action)) {
                        session.invalidate();
                        request.getSession().setAttribute("passwordResetDone", true);
                        View.redirect(request, response, "/login");
                        return;
                    }
                    session.setAttribute("profileNotice", notice);
                    View.redirect(request, response, "/profile");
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
                View.redirect(request, response, "/login");
                return;
            }
            request.setAttribute("profile", profile);
            request.setAttribute("positionLabels", Constants.POSITION_LABELS);
            request.setAttribute("account", account.get());
            request.setAttribute("csrf", csrf);
            request.setAttribute("notice", session.getAttribute("profileNotice"));
            session.removeAttribute("profileNotice");
            View.display(request, response, "profile");
        } catch (SQLException exception) {
            log("Profile operation failed", exception);
            View.displayError(response, 503, Message.PROFILE_UNAVAILABLE);
        }
    }

    private String save(HttpServletRequest request, int id) throws SQLException {
        String name = Validation.trimmed(request.getParameter("name"));
        String email = Validation.trimmed(request.getParameter("email")).toLowerCase(Locale.ROOT);
        String phone = Validation.trimmed(request.getParameter("phone"));
        String specialty = request.getParameter("specialty");
        if (specialty != null) {
            specialty = specialty.strip();
        }
        String citizenId = Validation.trimmed(request.getParameter("citizenId"));
        String current = Validation.raw(request.getParameter("emailPassword"));
        // One message per field, so the user knows which one to fix.
        if (!Constants.PERSON_NAME.matcher(name).matches()) {
            throw new IllegalArgumentException(Message.NAME_INVALID);
        }
        if (email.length() > Constants.MAX_EMAIL || !Validation.isEmail(email)) {
            throw new IllegalArgumentException(Message.EMAIL_INVALID);
        }
        if (!phone.isEmpty() && !Constants.PHONE.matcher(phone).matches()) {
            throw new IllegalArgumentException(Message.PHONE_INVALID);
        }
        if ((specialty != null && specialty.length() > Constants.MAX_NAME) || current.length() > Constants.MAX_PASSWORD) {
            throw new IllegalArgumentException(Message.PROFILE_INVALID);
        }
        if (!citizenId.isEmpty() && !Constants.CCCD.matcher(citizenId).matches()) {
            throw new IllegalArgumentException(Message.CCCD_INVALID);
        }
        if (!accounts.updateProfile(id, name, email, phone, specialty, citizenId, current)) {
            throw new IllegalArgumentException(Message.PROFILE_CHANGED);
        }
        return Message.PROFILE_UPDATED;
    }

    private String changePassword(HttpServletRequest request, int id) throws SQLException {
        String current = Validation.raw(request.getParameter("currentPassword"));
        String next = Validation.raw(request.getParameter("newPassword"));
        if (current.isEmpty() || current.length() > Constants.MAX_PASSWORD || !Validation.isPasswordLength(next)) {
            throw new IllegalArgumentException(Message.NEW_PASSWORD_INVALID.formatted(Constants.MIN_PASSWORD, Constants.MAX_PASSWORD));
        }
        if (!next.equals(Validation.raw(request.getParameter("confirmPassword")))) {
            throw new IllegalArgumentException(Message.NEW_PASSWORD_MISMATCH);
        }
        if (current.equals(next)) {
            throw new IllegalArgumentException(Message.NEW_PASSWORD_SAME);
        }
        if (!accounts.changePassword(id, current, next)) {
            throw new IllegalArgumentException(Message.CURRENT_PASSWORD_WRONG);
        }
        return Message.PASSWORD_CHANGED;
    }
}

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
import java.net.URI;
import java.sql.SQLException;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Sign in, family registration and sign out.
 */
@WebServlet({"/login", "/register", "/logout"})
public final class AuthServlet extends HttpServlet {
    private final AccountService accounts = new AccountService();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        if ("/logout".equals(request.getServletPath())) {
            response.setHeader("Allow", "POST");
            View.displayError(response, 405);
            return;
        }
        var session = request.getSession(false);
        if (session != null && session.getAttribute(SessionKeys.USER_ID) != null) {
            View.redirect(request, response, "/portal");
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
        String path = request.getServletPath();
        var session = request.getSession(false);
        boolean validCsrf = session != null && session.getAttribute(SessionKeys.CSRF) != null
                && Objects.equals(session.getAttribute(SessionKeys.CSRF), request.getParameter(SessionKeys.CSRF));
        if ("/logout".equals(path)) {
            if (session == null || session.getAttribute(SessionKeys.USER_ID) == null) {
                View.redirect(request, response, "/");
                return;
            }
            if (!validCsrf) {
                View.displayError(response, 403, Message.INVALID_FORM_TOKEN);
                return;
            }
            session.invalidate();
            View.redirect(request, response, "/");
            return;
        }
        if (session != null && session.getAttribute(SessionKeys.USER_ID) != null) {
            View.redirect(request, response, "/portal");
            return;
        }

        boolean registering = "/register".equals(path);
        String email = Validation.trimmed(request.getParameter("email")).toLowerCase(Locale.ROOT);
        String password = Validation.raw(request.getParameter("password"));
        String name = Validation.trimmed(request.getParameter("fullName"));
        String phone = Validation.trimmed(request.getParameter("phone"));
        String accountType = Validation.trimmed(request.getParameter("accountType"));
        if (!"Elderly".equals(accountType)) {
            accountType = "Family";
        }
        String citizenId = Validation.trimmed(request.getParameter("citizenId"));
        request.setAttribute("email", cap(email, Constants.MAX_EMAIL));
        request.setAttribute("fullName", cap(name, Constants.MAX_NAME));
        request.setAttribute("phone", cap(phone, Constants.MAX_PHONE));
        request.setAttribute("accountType", accountType);
        request.setAttribute("citizenId", cap(citizenId, 12));

        if (!validCsrf) {
            if (!isSameOriginRequest(request)) {
                View.displayError(response, 403, Message.INVALID_FORM_TOKEN);
                return;
            }
            session = request.getSession(true);
            session.setAttribute(SessionKeys.CSRF, UUID.randomUUID().toString());
            if (registering) {
                render(request, response, true, "Phiên biểu mẫu vừa được làm mới. Vui lòng kiểm tra và nhấn Tạo tài khoản lại.");
                return;
            }
        }

        if (!Validation.isEmail(email) || password.isEmpty() || password.length() > Constants.MAX_PASSWORD) {
            response.setStatus(400);
            render(request, response, registering, Message.LOGIN_CHECK_EMAIL_PASSWORD);
            return;
        }
        try {
            if (registering) {
                boolean elderlySignup = "Elderly".equals(accountType);
                if (!Validation.isPersonName(name)) {
                    response.setStatus(400);
                    render(request, response, true, Message.NAME_INVALID);
                } else if (!Validation.isPhone(phone)) {
                    response.setStatus(400);
                    render(request, response, true, Message.PHONE_INVALID);
                } else if (!Validation.isValidPassword(password)
                        || !password.equals(request.getParameter("confirmPassword"))) {
                    response.setStatus(400);
                    render(request, response, true, Message.REGISTER_INVALID.formatted(Constants.MIN_PASSWORD));
                } else if (elderlySignup && !Constants.CCCD.matcher(citizenId).matches()) {
                    response.setStatus(400);
                    render(request, response, true, Message.CCCD_INVALID);
                } else {
                    try {
                        boolean created = elderlySignup
                                ? accounts.registerElderly(name, email, phone, citizenId, password)
                                : accounts.registerFamily(name, email, phone, password);
                        if (created) {
                            session.setAttribute("registered", true);
                            View.redirect(request, response, "/login");
                        } else {
                            response.setStatus(400);
                            render(request, response, true, Message.REGISTER_EMAIL_TAKEN);
                        }
                    } catch (IllegalArgumentException exception) {
                        response.setStatus(400);
                        render(request, response, true, exception.getMessage());
                    }
                }
                return;
            }

            var account = accounts.authenticate(email, password);
            if (account.isEmpty()) {
                render(request, response, false, Message.LOGIN_FAILED);
                return;
            }
            request.changeSessionId();
            session.setAttribute(SessionKeys.USER_ID, account.get().account().id());
            session.setAttribute(SessionKeys.PASSWORD_STAMP, account.get().passwordStamp());
            session.setAttribute(SessionKeys.CSRF, UUID.randomUUID().toString());
            View.redirect(request, response, account.get().account().role().path());
        } catch (SQLException exception) {
            log("Account database operation failed", exception);
            response.setStatus(503);
            render(request, response, registering, Message.ACCOUNT_SYSTEM_UNAVAILABLE);
        }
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
        View.display(request, response, "auth");
    }

    private static String cap(String value, int max) {
        return value.length() > max ? "" : value;
    }

    private static boolean isSameOriginRequest(HttpServletRequest request) {
        String fetchSite = Validation.trimmed(request.getHeader("Sec-Fetch-Site"));
        if ("cross-site".equalsIgnoreCase(fetchSite)) {
            return false;
        }
        String origin = Validation.trimmed(request.getHeader("Origin"));
        String candidate = !origin.isEmpty() ? origin : Validation.trimmed(request.getHeader("Referer"));
        if (candidate.isEmpty()) {
            return "same-origin".equalsIgnoreCase(fetchSite);
        }
        try {
            URI uri = URI.create(candidate);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null) {
                return false;
            }
            return scheme.equalsIgnoreCase(request.getScheme())
                    && host.equalsIgnoreCase(request.getServerName())
                    && effectivePort(scheme, uri.getPort()) == effectivePort(request.getScheme(), request.getServerPort());
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private static int effectivePort(String scheme, int port) {
        if (port > 0) {
            return port;
        }
        return "https".equalsIgnoreCase(scheme) ? 443 : 80;
    }
}

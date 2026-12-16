package com.eldercare.controller;

import com.eldercare.constants.Constants;
import com.eldercare.constants.Message;
import com.eldercare.constants.SessionKeys;
import com.eldercare.model.Role;
import com.eldercare.service.AccountService;
import com.eldercare.utils.PageWindow;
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
import java.util.Set;

/**
 * Administrator page: create internal and resident accounts, change staff positions, lock and unlock accounts.
 */
@WebServlet("/admin/users")
public final class AdminUsersServlet extends HttpServlet {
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
            if (account.get().role() != Role.ADMINISTRATOR) {
                View.displayError(response, 403);
                return;
            }
            Object token = session.getAttribute(SessionKeys.CSRF);
            if (post && (token == null || !token.equals(request.getParameter("csrf")))) {
                View.displayError(response, 403, Message.INVALID_FORM_TOKEN);
                return;
            }
            if (post) {
                try {
                    String success = change(request);
                    session.setAttribute("adminUsersNotice", success);
                    View.redirect(request, response, "/admin/users");
                    return;
                } catch (IllegalArgumentException exception) {
                    response.setStatus(400);
                    request.setAttribute("error", exception.getMessage());
                }
            } else {
                request.setAttribute("notice", session.getAttribute("adminUsersNotice"));
                session.removeAttribute("adminUsersNotice");
            }
            String search = Validation.trimmed(request.getParameter("q"));
            request.setAttribute("account", account.get());
            request.setAttribute("role", account.get().role().name());
            var userRows = accounts.managedUsers(search.substring(0, Math.min(search.length(), Constants.MAX_EMAIL)));
            var usersPage = PageWindow.of(userRows, request.getParameter("page"), PageWindow.DEFAULT_PAGE_SIZE);
            request.setAttribute("accounts", usersPage.getItems());
            request.setAttribute("pagination", usersPage);
            request.setAttribute("paginationPath", "/admin/users");
            request.setAttribute("paginationSearch", search);
            request.setAttribute("csrf", token);
            request.setAttribute("positions", Constants.POSITIONS);
            request.setAttribute("positionLabels", Constants.POSITION_LABELS);
            request.setAttribute("roleLabels", Constants.ROLE_LABELS);
            request.setAttribute("internalRoles", Constants.INTERNAL_ROLES);
            request.setAttribute("unlinkedResidents", accounts.unlinkedResidents());
            View.display(request, response, "admin-users");
        } catch (SQLException exception) {
            log("Account administration failed", exception);
            View.displayError(response, 503, Message.ADMIN_UNAVAILABLE);
        }
    }

    /** Runs the posted action and returns the success notice. */
    private String change(HttpServletRequest request) throws SQLException {
        String action = Validation.trimmed(request.getParameter("action"));
        if ("create".equals(action) || "createResident".equals(action)) {
            boolean resident = "createResident".equals(action);
            String role = Validation.trimmed(request.getParameter("role"));
            String name = Validation.trimmed(request.getParameter("name"));
            String email = Validation.trimmed(request.getParameter("email")).toLowerCase(Locale.ROOT);
            String phone = Validation.trimmed(request.getParameter("phone"));
            String password = Validation.raw(request.getParameter("password"));
            if (!resident && !Constants.INTERNAL_ROLES.contains(role)) {
                throw new IllegalArgumentException(Message.INVALID_ACTION);
            }
            if (!resident && !Validation.isPersonName(name)) {
                throw new IllegalArgumentException(Message.NAME_INVALID);
            }
            if (!Validation.isOptionalPhone(phone)) {
                throw new IllegalArgumentException(Message.PHONE_INVALID);
            }
            if (!Validation.isEmail(email)
                    || !Validation.isValidPassword(password) || !password.equals(request.getParameter("confirmPassword"))) {
                throw new IllegalArgumentException(Message.ACCOUNT_FORM_INVALID.formatted(Constants.MIN_PASSWORD, Constants.MAX_PASSWORD));
            }
            boolean created = resident ? accounts.createResident(userId(request), email, phone, password)
                    : accounts.create(name, email, phone, password, role, "Staff".equals(role) ? position(request) : null);
            if (!created) {
                throw new IllegalArgumentException(Message.EMAIL_TAKEN);
            }
            return resident ? Message.RESIDENT_ACCOUNT_CREATED
                    : Message.ACCOUNT_CREATED_PREFIX + Constants.ROLE_LABELS.get(role) + ".";
        }
        if (!Set.of("position", "lock", "unlock").contains(action)) {
            throw new IllegalArgumentException(Message.INVALID_ACTION);
        }
        int id = userId(request);
        if ("position".equals(action)) {
            if (!accounts.updatePosition(id, position(request))) {
                throw new IllegalArgumentException(Message.STAFF_UNAVAILABLE);
            }
            return Message.POSITION_UPDATED;
        }
        boolean active = "unlock".equals(action);
        if (!accounts.updateStatus(id, active)) {
            throw new IllegalArgumentException(Message.STATUS_CHANGE_FAILED);
        }
        return active ? Message.ACCOUNT_UNLOCKED : Message.ACCOUNT_LOCKED;
    }

    private static int userId(HttpServletRequest request) {
        return Validation.positiveId(Validation.trimmed(request.getParameter("id")), Message.INVALID_ACCOUNT);
    }

    private static String position(HttpServletRequest request) {
        String position = Validation.trimmed(request.getParameter("position"));
        if (!Constants.POSITIONS.contains(position)) {
            throw new IllegalArgumentException(Message.INVALID_POSITION);
        }
        return position;
    }
}

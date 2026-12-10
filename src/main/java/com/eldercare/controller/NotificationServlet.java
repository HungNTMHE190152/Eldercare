package com.eldercare.controller;

import com.eldercare.constants.Message;
import com.eldercare.constants.SessionKeys;
import com.eldercare.service.AccountService;
import com.eldercare.service.NotificationService;
import com.eldercare.view.View;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.SQLException;

/** Displays the signed-in user's recent notifications. */
@WebServlet("/notifications")
public final class NotificationServlet extends HttpServlet {
    private final AccountService accounts = new AccountService();
    private final NotificationService notifications = new NotificationService();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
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
            request.setAttribute("account", account.get());
            request.setAttribute(SessionKeys.CSRF, session.getAttribute(SessionKeys.CSRF));
            request.setAttribute("notifications", notifications.open(id).get("notifications"));
            request.setAttribute("unreadCount", 0);
            View.display(request, response, "notifications");
        } catch (SQLException exception) {
            log("Could not load notifications", exception);
            View.displayError(response, 503, Message.PORTAL_UNAVAILABLE);
        }
    }
}

package com.eldercare.controller;

import com.eldercare.constants.SessionKeys;
import com.eldercare.service.AccountService;
import com.eldercare.service.NotificationService;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpServletRequest;

import java.io.IOException;
import java.sql.SQLException;

/**
 * Adds what the shared header (app-header.jspf) needs to every signed-in page: the account, for the menu of its
 * role (navUser), and its unread notification count (unreadCount).
 */
@WebFilter(urlPatterns = {"/portal/*", "/care/*", "/notifications", "/medications/*", "/profile",
        "/admissions/*", "/admin/*", "/equipment/*", "/residents/*", "/billing/*", "/video-calls/*"})
public final class NotificationCountFilter implements Filter {
    private final AccountService accounts = new AccountService();
    private final NotificationService notifications = new NotificationService();

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        var session = ((HttpServletRequest) request).getSession(false);
        if (session != null && session.getAttribute(SessionKeys.USER_ID) instanceof Integer id) {
            try {
                accounts.findActive(id).ifPresent(account -> request.setAttribute("navUser", account));
                request.setAttribute("unreadCount", notifications.unreadCount(id));
            } catch (SQLException exception) {
                request.getServletContext().log("Could not load the signed-in header", exception);
            }
        }
        chain.doFilter(request, response);
    }
}

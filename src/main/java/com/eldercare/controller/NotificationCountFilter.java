package com.eldercare.controller;

import com.eldercare.constants.SessionKeys;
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

/** Adds the current user's unread notification count to applicable pages. */
@WebFilter(urlPatterns = {"/portal/*", "/care/*", "/notifications", "/medications/*", "/profile"})
public final class NotificationCountFilter implements Filter {
    private final NotificationService notifications = new NotificationService();

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        var session = ((HttpServletRequest) request).getSession(false);
        if (session != null && session.getAttribute(SessionKeys.USER_ID) instanceof Integer id) {
            try {
                request.setAttribute("unreadCount", notifications.unreadCount(id));
            } catch (SQLException exception) {
                request.getServletContext().log("Could not load unread notification count", exception);
            }
        }
        chain.doFilter(request, response);
    }
}

package com.eldercare.controller;

import com.eldercare.constants.SessionKeys;
import com.eldercare.service.AccountService;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.SQLException;

/**
 * Signs out sessions whose password was changed or reset after they signed in.
 */
@WebFilter(urlPatterns = {"/portal/*", "/admin/*", "/admissions/*", "/care/*", "/video-calls/*", "/notifications", "/medications/*", "/equipment/*", "/residents/*", "/profile", "/login", "/register"})
public final class CredentialSessionFilter implements Filter {
    private final AccountService accounts = new AccountService();

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        var session = ((HttpServletRequest) request).getSession(false);
        if (session != null && session.getAttribute(SessionKeys.USER_ID) instanceof Integer id) {
            try {
                if (!(session.getAttribute(SessionKeys.PASSWORD_STAMP) instanceof String stamp)
                        || accounts.sessionAccount(id, stamp).isEmpty()) {
                    session.invalidate();
                }
            } catch (SQLException exception) {
                throw new ServletException("Could not validate session credentials", exception);
            }
        }
        chain.doFilter(request, response);
    }
}

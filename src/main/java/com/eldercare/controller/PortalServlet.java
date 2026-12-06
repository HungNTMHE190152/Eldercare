package com.eldercare.controller;

import com.eldercare.repository.Accounts;
import com.eldercare.constants.SessionKeys;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.SQLException;

@WebServlet("/portal/*")
public final class PortalServlet extends HttpServlet {
    private final Accounts accounts = new Accounts();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        response.setHeader("Cache-Control", "no-store");
        var session = request.getSession(false);
        if (session == null || !(session.getAttribute(SessionKeys.USER_ID) instanceof Integer id)) {
            response.sendRedirect(request.getContextPath() + "/login");
            return;
        }
        try {
            var account = accounts.findActive(id);
            if (account.isEmpty()) {
                session.invalidate();
                response.sendRedirect(request.getContextPath() + "/login");
                return;
            }
            String target = account.get().role().path();
            String path = request.getPathInfo();
            if (path == null || "/".equals(path)) {
                response.sendRedirect(request.getContextPath() + target);
                return;
            }
            if (!target.equals(request.getServletPath() + path)) {
                response.sendError(403, "Bạn không có quyền truy cập khu vực này.");
                return;
            }
            request.setAttribute("account", account.get());
            request.setAttribute(SessionKeys.CSRF, session.getAttribute(SessionKeys.CSRF));
            request.getRequestDispatcher("/WEB-INF/view/portal.jsp").forward(request, response);
        } catch (SQLException exception) {
            log("Could not check the current account", exception);
            response.sendError(503, "Tạm thời không thể kiểm tra quyền truy cập.");
        }
    }
}

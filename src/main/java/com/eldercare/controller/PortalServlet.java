package com.eldercare.controller;

import com.eldercare.constants.CenterTime;
import com.eldercare.constants.Message;
import com.eldercare.constants.SessionKeys;
import com.eldercare.service.AccountService;
import com.eldercare.service.PortalService;
import com.eldercare.view.View;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Landing page of each role at /portal/&lt;role&gt;. Opening another role's page returns 403.
 */
@WebServlet("/portal/*")
public final class PortalServlet extends HttpServlet {
    /** Today's date shown in the greeting, for example "Thứ Ba, 08/12/2026". */
    private static final DateTimeFormatter TODAY = DateTimeFormatter.ofPattern("EEEE, dd/MM/yyyy", Locale.forLanguageTag("vi-VN"));

    private final AccountService accounts = new AccountService();
    private final PortalService portal = new PortalService();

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
            String target = account.get().role().path();
            String path = request.getPathInfo();
            if (path == null || "/".equals(path)) {
                View.redirect(request, response, target);
                return;
            }
            if (!target.equals(request.getServletPath() + path)) {
                View.displayError(response, 403, Message.PORTAL_FORBIDDEN);
                return;
            }
            request.setAttribute("account", account.get());
            request.setAttribute("today", LocalDate.now(CenterTime.ZONE).format(TODAY));
            request.setAttribute(SessionKeys.CSRF, session.getAttribute(SessionKeys.CSRF));
            try {
                request.setAttribute("cards", portal.cards(account.get()));
            } catch (SQLException | RuntimeException exception) {
                // The start page still opens; only the work cards are replaced by a short notice.
                log("Could not count today's work", exception);
                request.setAttribute("cardsUnavailable", true);
            }
            View.display(request, response, "portal");
        } catch (SQLException exception) {
            log("Could not check the current account", exception);
            View.displayError(response, 503, Message.PORTAL_UNAVAILABLE);
        }
    }
}

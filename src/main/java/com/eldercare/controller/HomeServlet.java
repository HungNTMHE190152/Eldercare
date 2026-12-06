package com.eldercare.controller;

import com.eldercare.constants.SessionKeys;
import com.eldercare.repository.PublicCatalog;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.SQLException;

@WebServlet({"", "/facilities", "/prices"})
public class HomeServlet extends HttpServlet {
    private final PublicCatalog catalog = new PublicCatalog();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        var session = request.getSession(false);
        request.setAttribute("signedIn", session != null && session.getAttribute(SessionKeys.USER_ID) != null);
        response.setHeader("Cache-Control", "no-cache");
        try {
            request.setAttribute("catalog", catalog.load());
        } catch (SQLException exception) {
            log("Could not load public center catalog", exception);
            request.setAttribute("catalogUnavailable", true);
        }
        String section = switch (request.getServletPath()) {
            case "/facilities" -> "facilities";
            case "/prices" -> "prices";
            default -> "";
        };
        request.setAttribute("publicPage", section);
        String view = section.isEmpty() ? "home.jsp" : "public-catalog.jsp";
        request.getRequestDispatcher("/WEB-INF/view/" + view).forward(request, response);
    }
}

package com.eldercare.view;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

/**
 * Sends results to the browser. The JSP pages themselves live in src/main/webapp/WEB-INF/view.
 */
public final class View {
    private static final String PAGES = "/WEB-INF/view/";

    private View() {}

    /** Shows a JSP page, for example display(request, response, "admissions") shows admissions.jsp. */
    public static void display(HttpServletRequest request, HttpServletResponse response, String page)
            throws ServletException, IOException {
        request.getRequestDispatcher(PAGES + page + ".jsp").forward(request, response);
    }

    /** Shows the server error page with an HTTP status code. */
    public static void displayError(HttpServletResponse response, int status) throws IOException {
        response.sendError(status);
    }

    /** Shows the server error page with an HTTP status code and a message. */
    public static void displayError(HttpServletResponse response, int status, String message) throws IOException {
        response.sendError(status, message);
    }

    /** Sends the browser to a path inside the application, for example "/login". */
    public static void redirect(HttpServletRequest request, HttpServletResponse response, String path) throws IOException {
        response.sendRedirect(request.getContextPath() + path);
    }
}

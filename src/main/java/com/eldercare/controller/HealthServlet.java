package com.eldercare.controller;

import com.eldercare.constants.Message;
import com.eldercare.constants.SessionKeys;
import com.eldercare.model.Account;
import com.eldercare.service.AccountService;
import com.eldercare.service.ExamService;
import com.eldercare.service.HealthService;
import com.eldercare.service.MedicationService;
import com.eldercare.utils.Validation;
import com.eldercare.view.View;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Nurse's health measurement page at /care/health: enter one measurement by hand or call a doctor now.
 */
@WebServlet("/care/health")
public final class HealthServlet extends HttpServlet {
    private static final List<String> VALUE_FIELDS = List.of("heart", "systolic", "diastolic", "spo", "temperature", "glucose");

    private final AccountService accounts = new AccountService();
    private final HealthService health = new HealthService();
    private final ExamService exams = new ExamService();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException, ServletException {
        handle(request, response, false);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException, ServletException {
        handle(request, response, true);
    }

    private void handle(HttpServletRequest request, HttpServletResponse response, boolean post)
            throws IOException, ServletException {
        request.setCharacterEncoding("UTF-8");
        response.setHeader("Cache-Control", "no-store");
        var session = request.getSession(false);
        if (session == null || !(session.getAttribute(SessionKeys.USER_ID) instanceof Integer userId)) {
            View.redirect(request, response, "/login");
            return;
        }
        try {
            var signedIn = accounts.findActive(userId);
            if (signedIn.isEmpty()) {
                session.invalidate();
                View.redirect(request, response, "/login");
                return;
            }
            Account account = signedIn.get();
            if (!MedicationService.isNurse(account)) {
                View.displayError(response, 403);
                return;
            }
            Object csrf = session.getAttribute(SessionKeys.CSRF);
            if (post) {
                if (csrf == null || !csrf.equals(request.getParameter("csrf"))) {
                    View.displayError(response, 403, Message.INVALID_FORM_TOKEN);
                    return;
                }
                try {
                    if ("urgent".equals(request.getParameter("action"))) {
                        exams.callNow(account, CareServlet.resident(request), CareServlet.doctor(request),
                                CareServlet.reason(request));
                        View.redirect(request, response, "/care/health?called=1");
                        return;
                    }
                    int[] saved = record(request, account);
                    View.redirect(request, response, "/care/health?saved=" + saved[0] + "&alerts=" + saved[1]);
                    return;
                } catch (HealthService.RowErrors exception) {
                    response.setStatus(400);
                    request.setAttribute("error", formError(exception.errors().getFirst()));
                } catch (IllegalArgumentException | IllegalStateException exception) {
                    response.setStatus(400);
                    request.setAttribute("error", exception.getMessage());
                }
            }
            health.page().forEach(request::setAttribute);
            request.setAttribute("doctors", exams.doctors());
            request.setAttribute("csrf", csrf);
            request.setAttribute("account", account);
            request.setAttribute("now", LocalDateTime.now(com.eldercare.constants.CenterTime.ZONE).truncatedTo(ChronoUnit.MINUTES).toString());
            View.display(request, response, "health");
        } catch (SecurityException exception) {
            View.displayError(response, 403);
        } catch (SQLException exception) {
            log("Health measurement operation failed", exception);
            View.displayError(response, 503, Message.HEALTH_UNAVAILABLE);
        }
    }

    private int[] record(HttpServletRequest request, Account account) throws SQLException {
        var values = new ArrayList<String>();
        for (String field : VALUE_FIELDS) {
            values.add(Validation.trimmed(request.getParameter(field)));
        }
        return health.record(account, Validation.trimmed(request.getParameter("resident")),
                Validation.trimmed(request.getParameter("measured")), values);
    }

    private static String formError(String error) {
        // Validation messages use file column names, while the manual form does not.
        String message = error.startsWith("cột ") ? error.substring("cột ".length()) : error;
        return Character.toUpperCase(message.charAt(0)) + message.substring(1) + ".";
    }
}

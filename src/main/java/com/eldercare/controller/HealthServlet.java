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
import jakarta.servlet.annotation.MultipartConfig;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Nurse's health measurement page at /care/health: upload a .csv or .xlsx file, download the template
 * (?template), or enter one measurement by hand.
 */
@WebServlet("/care/health")
@MultipartConfig(maxFileSize = 2L * HealthService.MAX_BYTES, maxRequestSize = 2L * HealthService.MAX_BYTES + 65536)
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
            if (!post && request.getParameter("template") != null) {
                response.setContentType("text/csv; charset=UTF-8");
                response.setHeader("Content-Disposition", "attachment; filename=\"mau-chi-so-suc-khoe.csv\"");
                response.getOutputStream().write(health.template().getBytes(StandardCharsets.UTF_8));
                return;
            }
            Object csrf = session.getAttribute(SessionKeys.CSRF);
            if (post) {
                String token;
                try {
                    token = request.getParameter("csrf");
                    // Tomcat hides a too-large upload behind empty parameters; reading the parts reports it.
                    if (request.getContentType() != null && request.getContentType().startsWith("multipart/")) {
                        request.getParts();
                    }
                } catch (IllegalStateException tooLarge) {
                    token = null;
                    request.setAttribute("error", Message.HEALTH_FILE_SIZE.formatted(HealthService.MAX_MEGABYTES));
                }
                if (request.getAttribute("error") == null) {
                    if (csrf == null || !csrf.equals(token)) {
                        View.displayError(response, 403, Message.INVALID_FORM_TOKEN);
                        return;
                    }
                    try {
                        if ("urgent".equals(request.getParameter("action"))) {
                            exams.callNow(account, Validation.positiveId(request.getParameter("resident"), Message.EXAM_RESIDENT_INVALID),
                                    Validation.positiveId(request.getParameter("doctor"), Message.EXAM_DOCTOR_INVALID),
                                    CareServlet.reason(request));
                            View.redirect(request, response, "/care/health?called=1");
                            return;
                        }
                        int[] saved = process(request, account);
                        View.redirect(request, response, "/care/health?saved=" + saved[0] + "&alerts=" + saved[1]);
                        return;
                    } catch (HealthService.RowErrors exception) {
                        response.setStatus(400);
                        if ("record".equals(request.getParameter("action"))) {
                            request.setAttribute("error", formError(exception.errors().getFirst()));
                        } else {
                            request.setAttribute("error", exception.getMessage());
                            request.setAttribute("errors", exception.errors());
                        }
                    } catch (IllegalArgumentException | IllegalStateException exception) {
                        response.setStatus(400);
                        request.setAttribute("error", exception.getMessage());
                    }
                } else {
                    response.setStatus(413);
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

    private int[] process(HttpServletRequest request, Account account) throws IOException, ServletException, SQLException {
        if ("record".equals(request.getParameter("action"))) {
            var values = new ArrayList<String>();
            for (String field : VALUE_FIELDS) {
                values.add(Validation.trimmed(request.getParameter(field)));
            }
            return health.record(account, Validation.trimmed(request.getParameter("resident")),
                    Validation.trimmed(request.getParameter("measured")), values);
        }
        var part = request.getPart("file");
        if (part == null || part.getSize() == 0) {
            throw new IllegalArgumentException(Message.HEALTH_FILE_SIZE.formatted(HealthService.MAX_MEGABYTES));
        }
        if (part.getSize() > HealthService.MAX_BYTES) {
            throw new IllegalArgumentException(Message.HEALTH_FILE_SIZE.formatted(HealthService.MAX_MEGABYTES));
        }
        try (var input = part.getInputStream()) {
            return health.importFile(account, part.getSubmittedFileName(), input.readAllBytes());
        }
    }

    private static String formError(String error) {
        // Validation messages use file column names, while the manual form does not.
        String message = error.startsWith("cột ") ? error.substring("cột ".length()) : error;
        return Character.toUpperCase(message.charAt(0)) + message.substring(1) + ".";
    }
}

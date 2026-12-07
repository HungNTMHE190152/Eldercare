package com.eldercare.controller;

import com.eldercare.constants.CenterTime;
import com.eldercare.constants.Constants;
import com.eldercare.constants.Message;
import com.eldercare.constants.SessionKeys;
import com.eldercare.dto.CarePlanDraft;
import com.eldercare.dto.CareTaskAssignment;
import com.eldercare.model.Account;
import com.eldercare.model.Role;
import com.eldercare.service.AccountService;
import com.eldercare.service.CareService;
import com.eldercare.utils.Validation;
import com.eldercare.view.View;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;

/**
 * Care planning pages.
 * <ul>
 *   <li>/care: start page for managers, doctors, families and care staff</li>
 *   <li>/care/resident/{id}: manager creates a plan</li>
 *   <li>/care/plan/{id}: plan page; POST sends, revises, confirms, assigns or records family feedback</li>
 *   <li>/care/exam/{id}: doctor records findings and a recommendation</li>
 * </ul>
 */
@WebServlet("/care/*")
public final class CareServlet extends HttpServlet {
    private final AccountService accounts = new AccountService();
    private final CareService care = new CareService();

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
            permit(Set.of(Role.MANAGER, Role.DOCTOR, Role.FAMILY).contains(account.role()) || account.isCareWorker());
            Object csrf = session.getAttribute(SessionKeys.CSRF);
            if (post && (csrf == null || !csrf.equals(request.getParameter("csrf")))) {
                View.displayError(response, 403);
                return;
            }
            request.setAttribute("csrf", csrf);
            request.setAttribute("role", account.role().name());
            request.setAttribute("labels", Constants.CARE_PLAN_STATUS_LABELS);
            request.setAttribute("today", LocalDate.now(CenterTime.ZONE).toString());
            String path = Objects.toString(request.getPathInfo(), "/");
            if ("/".equals(path) && !post) {
                care.list(account).forEach(request::setAttribute);
            } else if (path.matches("/(resident|plan|exam)/[1-9][0-9]{0,9}")) {
                String[] parts = path.split("/");
                int id = number(parts[2]);
                String page = parts[1];
                permit(switch (page) {
                    case "resident" -> account.role() == Role.MANAGER;
                    case "exam" -> account.role() == Role.DOCTOR;
                    default -> account.role() == Role.MANAGER || account.role() == Role.FAMILY;
                });
                if (post) {
                    try {
                        String destination = process(request, account, page, id);
                        View.redirect(request, response, "/care/" + destination);
                        return;
                    } catch (IllegalStateException | IllegalArgumentException exception) {
                        response.setStatus(exception instanceof IllegalStateException ? 409 : 400);
                        request.setAttribute("error", exception.getMessage());
                    }
                }
                switch (page) {
                    case "resident" -> care.resident(id).forEach(request::setAttribute);
                    case "exam" -> care.exam(account, id).forEach(request::setAttribute);
                    default -> care.plan(account, id).forEach(request::setAttribute);
                }
            } else {
                View.displayError(response, 404);
                return;
            }
            View.display(request, response, "care");
        } catch (SecurityException exception) {
            View.displayError(response, 403);
        } catch (NoSuchElementException | IllegalArgumentException exception) {
            View.displayError(response, 404);
        } catch (SQLException exception) {
            log("Care planning operation failed", exception);
            View.displayError(response, 503, Message.CARE_UNAVAILABLE);
        }
    }

    /** Runs the posted action and returns the page to open next, relative to /care/. */
    private String process(HttpServletRequest request, Account account, String page, int id) throws SQLException {
        if ("resident".equals(page)) {
            return "plan/" + care.create(account, id, draft(request, true));
        }
        if ("exam".equals(page)) {
            care.recommend(account, id, field(request, "findings", 4000, false),
                    field(request, "recommendation", 6000, true));
            return "exam/" + id;
        }
        String action = field(request, "action", 20, true);
        if ("assign".equals(action)) {
            permit(account.role() == Role.MANAGER);
            String type = field(request, "type", 30, true);
            if (!Constants.TASK_TYPES.contains(type)) {
                throw new IllegalArgumentException(Message.TASK_TYPE_INVALID);
            }
            LocalDateTime at = Validation.dateTime(field(request, "at", 16, true), Message.TASK_TIME_INVALID);
            care.assign(account, id, new CareTaskAssignment(number(request.getParameter("employee")),
                    field(request, "title", 150, true), type, field(request, "description", 4000, false),
                    field(request, "shift", 12, true), at));
            return "plan/" + id;
        }
        return "plan/" + care.transition(account, id, action,
                "feedback".equals(action) ? field(request, "feedback", 4000, true) : null,
                "revise".equals(action) ? draft(request, false) : null);
    }

    /** Plan title and description, plus dates when a new plan is created. Dates cannot be in the past. */
    private static CarePlanDraft draft(HttpServletRequest request, boolean withDates) {
        LocalDate starts = null;
        LocalDate ends = null;
        if (withDates) {
            starts = Validation.date(field(request, "starts", 10, true), Message.PLAN_DATES_INVALID);
            ends = Validation.date(field(request, "ends", 10, true), Message.PLAN_DATES_INVALID);
            if (starts.isBefore(LocalDate.now(CenterTime.ZONE)) || ends.isBefore(starts)) {
                throw new IllegalArgumentException(Message.PLAN_DATES_PAST);
            }
        }
        return new CarePlanDraft(field(request, "title", 150, true),
                field(request, "description", 6000, true), starts, ends);
    }

    private static String field(HttpServletRequest request, String key, int max, boolean required) {
        return Validation.text(request.getParameter(key), max, required, Message.CARE_FIELD_INVALID);
    }

    private static int number(String value) {
        return Validation.positiveId(value, Message.CARE_ID_INVALID);
    }

    private static void permit(boolean allowed) {
        if (!allowed) {
            throw new SecurityException();
        }
    }
}

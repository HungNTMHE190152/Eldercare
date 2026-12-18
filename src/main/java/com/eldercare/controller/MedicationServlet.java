package com.eldercare.controller;

import com.eldercare.constants.Message;
import com.eldercare.constants.SessionKeys;
import com.eldercare.model.Account;
import com.eldercare.model.Role;
import com.eldercare.service.AccountService;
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
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Medication page at /medications.
 * <ul>
 *   <li>Family: confirms the prescription of an exam or asks the doctor (confirm, ask)</li>
 *   <li>Doctor: answers the family's questions (answer)</li>
 *   <li>Nurse: receives medicine from the family (receive) and records each dose (give, refuse, miss)</li>
 *   <li>Caregiver: sees today's doses</li>
 * </ul>
 */
@WebServlet("/medications/*")
public final class MedicationServlet extends HttpServlet {
    private static final int MAX_MESSAGE = 2000;
    private final AccountService accounts = new AccountService();
    private final MedicationService medications = new MedicationService();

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
        if (request.getPathInfo() != null && !"/".equals(request.getPathInfo())) {
            View.displayError(response, 404);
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
            Object csrf = session.getAttribute(SessionKeys.CSRF);
            if (post && (csrf == null || !csrf.equals(request.getParameter("csrf")))) {
                View.displayError(response, 403, Message.INVALID_FORM_TOKEN);
                return;
            }
            LocalDate date = parseDate(request.getParameter("date"));
            String rawTab = request.getParameter("tab");
            String tab;
            if (account.role() == Role.FAMILY) {
                tab = "log".equals(rawTab) ? "log" : "orders";
            } else if (MedicationService.isNurse(account)) {
                tab = "receive".equals(rawTab) ? "receive" : "doses";
            } else {
                tab = "doses";
            }
            String sub = "history".equals(request.getParameter("sub")) ? "history" : "pending";
            if (post) {
                String actionParam = request.getParameter("action");
                if ("accept".equals(actionParam) || "reject".equals(actionParam)) {
                    tab = "receive";
                    sub = "pending";
                } else if ("ask".equals(actionParam)) {
                    tab = "orders";
                }
                try {
                    String done = process(request, account);
                    String target = "receive".equals(tab)
                            ? "/medications?tab=receive&done=" + done
                            : "log".equals(tab)
                            ? "/medications?tab=log&done=" + done
                            : "/medications?done=" + done + (date != null ? "&date=" + date : "");
                    View.redirect(request, response, target);
                    return;
                } catch (IllegalStateException | IllegalArgumentException exception) {
                    response.setStatus(exception instanceof IllegalStateException ? 409 : 400);
                    request.setAttribute("error", exception.getMessage());
                }
            }
            medications.page(account, date).forEach(request::setAttribute);
            request.setAttribute("csrf", csrf);
            request.setAttribute("account", account);
            request.setAttribute("role", account.role().name());
            request.setAttribute("activeTab", tab);
            request.setAttribute("activeSub", sub);
            View.display(request, response, "medications");
        } catch (SecurityException exception) {
            View.displayError(response, 403);
        } catch (NoSuchElementException exception) {
            View.displayError(response, 404);
        } catch (SQLException exception) {
            log("Medication operation failed", exception);
            View.displayError(response, 503, Message.MED_UNAVAILABLE);
        }
    }

    /** Runs the posted action and returns what was done, for the notice on the next page. */
    private String process(HttpServletRequest request, Account account) throws SQLException {
        String action = Validation.text(request.getParameter("action"), 20, true, Message.INVALID_ACTION);
        switch (action) {
            case "ask" -> medications.ask(account, id(request, "exam"), text(request, "question", MAX_MESSAGE, Message.MED_QUESTION_REQUIRED.formatted(MAX_MESSAGE)));
            case "answer" -> medications.answer(account, id(request, "exam"), text(request, "answer", MAX_MESSAGE, Message.MED_ANSWER_REQUIRED.formatted(MAX_MESSAGE)));
            case "accept", "reject" -> {
                Set<String> checks = request.getParameterValues("check") == null ? Set.of()
                        : Arrays.stream(request.getParameterValues("check")).collect(Collectors.toSet());
                medications.receive(account, id(request, "prescription"), id(request, "supplier"),
                        "accept".equals(action), checks, text(request, "reason", 500, false));
            }
            case "give" -> medications.give(account, id(request, "dose"), text(request, "note", 500, false));
            case "refuse" -> medications.refuse(account, id(request, "dose"), text(request, "note", 500, false));
            case "miss" -> medications.miss(account, id(request, "dose"), text(request, "note", 500, false));
            default -> throw new IllegalArgumentException(Message.INVALID_ACTION);
        }
        return action;
    }

    private static LocalDate parseDate(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(raw.strip());
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    private static int id(HttpServletRequest request, String key) {
        return Validation.positiveId(request.getParameter(key), Message.CARE_ID_INVALID);
    }

    private static String text(HttpServletRequest request, String key, int max, boolean required) {
        return Validation.text(Objects.toString(request.getParameter(key), ""), max, required, Message.CARE_FIELD_INVALID);
    }

    private static String text(HttpServletRequest request, String key, int max, String requiredMessage) {
        return Validation.text(request.getParameter(key), max, true, requiredMessage);
    }
}

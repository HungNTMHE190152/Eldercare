package com.eldercare.controller;

import com.eldercare.constants.CenterTime;
import com.eldercare.constants.Constants;
import com.eldercare.constants.Message;
import com.eldercare.constants.SessionKeys;
import com.eldercare.dto.CarePlanDraft;
import com.eldercare.dto.CareTaskAssignment;
import com.eldercare.dto.PrescriptionDraft;
import com.eldercare.model.Account;
import com.eldercare.model.Role;
import com.eldercare.service.AccountService;
import com.eldercare.service.CareService;
import com.eldercare.service.ExamService;
import com.eldercare.service.MedicationService;
import com.eldercare.utils.Validation;
import com.eldercare.view.View;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * Care planning pages.
 * <ul>
 *   <li>/care: start page for managers, doctors, families and care staff</li>
 *   <li>/care/resident/{id}: manager creates a plan</li>
 *   <li>/care/plan/{id}: plan page; POST sends, revises, confirms, assigns or records family feedback</li>
 *   <li>/care/exam/{id}: doctor records findings and a recommendation</li>
 *   <li>/care/exams: manager's examination schedule; POST creates, reschedules or cancels an exam</li>
 * </ul>
 */
@WebServlet("/care/*")
public final class CareServlet extends HttpServlet {
    /** Medicine lines on the exam form. */
    private static final int MAX_MEDICINES = 8;
    private static final int MAX_FEEDBACK = 4000;
    private final AccountService accounts = new AccountService();
    private final CareService care = new CareService();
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
            permit(Set.of(Role.MANAGER, Role.DOCTOR, Role.FAMILY).contains(account.role()) || account.isCareWorker());
            Object csrf = session.getAttribute(SessionKeys.CSRF);
            if (post && (csrf == null || !csrf.equals(request.getParameter("csrf")))) {
                View.displayError(response, 403, Message.INVALID_FORM_TOKEN);
                return;
            }
            request.setAttribute("csrf", csrf);
            request.setAttribute("role", account.role().name());
            request.setAttribute("nurse", MedicationService.isNurse(account));
            request.setAttribute("labels", Constants.CARE_PLAN_STATUS_LABELS);
            request.setAttribute("today", LocalDate.now(CenterTime.ZONE).toString());
            String path = Objects.toString(request.getPathInfo(), "/");
            if ("/".equals(path) && !post) {
                if (account.role() == Role.DOCTOR) {
                    exams.sweep();
                }
                care.list(account).forEach(request::setAttribute);
            } else if ("/assignments".equals(path)) {
                permit(account.role() == Role.MANAGER);
                assignmentBoard(request, response, account, post);
                return;
            } else if (!post && path.matches("/plan/[1-9][0-9]{0,9}/history")) {
                permit(account.role() == Role.MANAGER || account.role() == Role.FAMILY);
                care.history(account, number(path.split("/")[2])).forEach(request::setAttribute);
                View.display(request, response, "care-history");
                return;
            } else if ("/exams".equals(path)) {
                permit(account.role() == Role.MANAGER);
                if (post) {
                    try {
                        View.redirect(request, response, "/care/exams?done=" + schedule(request, account));
                        return;
                    } catch (IllegalStateException | IllegalArgumentException exception) {
                        response.setStatus(exception instanceof IllegalStateException ? 409 : 400);
                        request.setAttribute("error", exception.getMessage());
                    }
                }
                exams.board().forEach(request::setAttribute);
                View.display(request, response, "care-exams");
                return;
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

    private void assignmentBoard(HttpServletRequest request, HttpServletResponse response, Account manager, boolean post)
            throws IOException, ServletException, SQLException {
        LocalDate day = LocalDate.now(CenterTime.ZONE);
        try {
            if (request.getParameter("day") != null) {
                day = Validation.date(field(request, "day", 10, true), "Ngày ca làm không hợp lệ.");
            }
            if (post) {
                int task = number(request.getParameter("task"));
                LocalDateTime at = Validation.dateTime(field(request, "at", 16, true), Message.TASK_TIME_INVALID);
                String shift = field(request, "shift", 12, true);
                care.reassign(manager, number(request.getParameter("plan")), task,
                        number(request.getParameter("employee")), shift, at);
                LocalDate workDay = "Night".equals(shift) && at.getHour() < 6
                        ? at.toLocalDate().minusDays(1) : at.toLocalDate();
                View.redirect(request, response, "/care/assignments?day=" + workDay + "&saved=" + task + "#task-" + task);
                return;
            }
        } catch (IllegalArgumentException | IllegalStateException exception) {
            response.setStatus(exception instanceof IllegalStateException ? 409 : 400);
            request.setAttribute("error", exception.getMessage());
        }
        request.setAttribute("boardDay", day.toString());
        care.shiftBoard(day).forEach(request::setAttribute);
        View.display(request, response, "care-assignments");
    }

    /** Runs the posted action and returns the page to open next, relative to /care/. */
    private String process(HttpServletRequest request, Account account, String page, int id) throws SQLException {
        if ("resident".equals(page)) {
            return "plan/" + care.create(account, id, draft(request, true));
        }
        if ("exam".equals(page)) {
            care.recommend(account, id, field(request, "symptoms", 4000, false),
                    field(request, "findings", 4000, true), field(request, "treatment", 4000, false),
                    field(request, "recommendation", 6000, true), prescriptions(request), stops(request),
                    request.getParameter("allergyChecked") != null);
            return "exam/" + id;
        }
        String action = field(request, "action", 20, true);
        if ("deleteDraft".equals(action)) {
            permit(account.role() == Role.MANAGER);
            if (!"yes".equals(request.getParameter("agreed"))) {
                throw new IllegalArgumentException("Cần xác nhận trước khi xóa bản nháp.");
            }
            return "resident/" + care.deleteDraft(id) + "?updated=deleteDraft";
        }
        if ("editTask".equals(action) || "cancelTask".equals(action)) {
            permit(account.role() == Role.MANAGER);
            int task = number(request.getParameter("task"));
            if ("editTask".equals(action)) {
                care.editTask(id, task, field(request, "taskTitle", 150, true),
                        field(request, "taskDescription", 4000, false));
            } else {
                if (!"yes".equals(request.getParameter("agreed"))) {
                    throw new IllegalArgumentException("Cần xác nhận trước khi hủy công việc.");
                }
                care.cancelTask(id, task);
            }
            return "plan/" + id + "?updated=" + action;
        }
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
                "feedback".equals(action) ? Validation.text(request.getParameter("feedback"), MAX_FEEDBACK, true,
                        Message.CARE_FEEDBACK_REQUIRED.formatted(MAX_FEEDBACK)) : null,
                Set.of("revise", "editDraft").contains(action) ? draft(request, false) : null)
                + ("editDraft".equals(action) ? "?updated=editDraft" : "");
    }

    /** Manager's examination actions: create, update (time or doctor) or cancel. Returns the action done. */
    private String schedule(HttpServletRequest request, Account account) throws SQLException {
        String action = field(request, "action", 10, true);
        switch (action) {
            case "create" -> exams.create(account, number(request.getParameter("resident")),
                    field(request, "type", 10, true), examTime(request), number(request.getParameter("doctor")));
            case "update" -> {
                if (!exams.reschedule(account, number(request.getParameter("exam")), examTime(request),
                        number(request.getParameter("doctor")))) {
                    return "unchanged";
                }
            }
            case "cancel" -> exams.cancel(account, number(request.getParameter("exam")));
            default -> throw new IllegalArgumentException(Message.EXAM_ACTION_INVALID);
        }
        return action;
    }

    /**
     * Medicine lines from the exam form. Each line is a set of parameters ending in its row number, for example
     * medName1, medDose1, medTimes1 ("08:00, 20:00"). Lines without a medicine name are ignored.
     */
    private static List<PrescriptionDraft> prescriptions(HttpServletRequest request) {
        var drafts = new ArrayList<PrescriptionDraft>();
        for (int row = 1; row <= MAX_MEDICINES; row++) {
            String name = Validation.trimmed(request.getParameter("medName" + row));
            if (name.isEmpty()) {
                continue;
            }
            String invalid = Message.MED_ROW_INVALID.formatted(row);
            try {
                BigDecimal dose = new BigDecimal(Validation.trimmed(request.getParameter("medDose" + row)).replace(',', '.'));
                if (dose.signum() <= 0 || dose.compareTo(BigDecimal.valueOf(100)) > 0 || dose.scale() > 2) {
                    throw new IllegalArgumentException(invalid);
                }
                var times = new TreeSet<LocalTime>();
                for (String time : Validation.trimmed(request.getParameter("medTimes" + row)).split("[,;\\s]+")) {
                    if (!time.isEmpty()) {
                        times.add(LocalTime.parse(time.length() == 4 ? "0" + time : time));
                    }
                }
                drafts.add(new PrescriptionDraft(Validation.text(name, 150, true, invalid),
                        Validation.text(request.getParameter("medStrength" + row), 100, false, invalid),
                        Validation.trimmed(request.getParameter("medRoute" + row)), dose,
                        Validation.trimmed(request.getParameter("medUnit" + row)), List.copyOf(times),
                        Validation.date(request.getParameter("medStarts" + row), invalid),
                        Validation.date(request.getParameter("medEnds" + row), invalid),
                        Validation.text(request.getParameter("medNote" + row), 1000, false, invalid),
                        request.getParameter("medChronic" + row) != null));
            } catch (NumberFormatException | DateTimeParseException exception) {
                throw new IllegalArgumentException(invalid);
            }
        }
        return drafts;
    }

    /** Current prescriptions the doctor ticked to stop. */
    private static List<Integer> stops(HttpServletRequest request) {
        var values = request.getParameterValues("stop");
        return values == null ? List.of() : Arrays.stream(values).map(CareServlet::number).distinct().toList();
    }

    private static LocalDateTime examTime(HttpServletRequest request) {
        return Validation.dateTime(field(request, "at", 16, true), Message.EXAM_TIME_INVALID);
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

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
import com.eldercare.utils.PageWindow;
import com.eldercare.utils.Validation;
import com.eldercare.view.View;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Care planning pages.
 * <ul>
 *   <li>/care: role-specific start page, including daily-care work and published resident diaries</li>
 *   <li>/care/resident/{id}: manager creates a plan</li>
 *   <li>/care/plan/{id}: plan page; POST sends, revises, confirms, assigns or records family feedback</li>
 *   <li>/care/exam/{id}: doctor records findings and a recommendation</li>
 *   <li>/care/task/{id}: assigned caregiver or nurse starts a task and submits its report</li>
 *   <li>/care/diary/{id}: manager reviews an aggregated daily diary or staff resubmits revisions</li>
 *   <li>/care/exams: manager's examination schedule; POST creates, reschedules or cancels an exam</li>
 *   <li>/care/records/{resident}?exam={id}: doctor reads a resident's exam history and one exam in full</li>
 * </ul>
 */
@WebServlet("/care/*")
public final class CareServlet extends HttpServlet {
    private static final Set<String> TASK_FILTER_STATUSES = Set.of(
            "ALL", "OPEN", "PENDING", "IN_PROGRESS", "COMPLETED", "NOT_COMPLETED", "DEFERRED", "CANCELLED");
    /** Medicine lines on the exam form. */
    private static final int MAX_MEDICINES = 8;
    /** "review<prescription id>": the Tiếp tục / Ngưng answer for one current medicine. */
    private static final Pattern REVIEWED_MED = Pattern.compile("review[1-9][0-9]{0,8}");
    /** Longest reason of an urgent exam or follow-up. */
    static final int MAX_REASON = 500;
    private static final int MAX_FEEDBACK = 4000;
    private static final Map<String, String> FEEDBACK_CHANGES = Map.of(
            "TIMING", "Đổi giờ hoặc số lần thực hiện",
            "SUPPORT", "Đổi cách nhân viên hỗ trợ",
            "ADD", "Thêm hoạt động mới",
            "DATES", "Đổi ngày bắt đầu hoặc kết thúc kế hoạch",
            "REVIEW", "Đặt câu hỏi hoặc góp ý khác");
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
            permit(Set.of(Role.MANAGER, Role.DOCTOR, Role.FAMILY, Role.ELDERLY).contains(account.role())
                    || account.isCareWorker());
            Object csrf = session.getAttribute(SessionKeys.CSRF);
            if (post && (csrf == null || !csrf.equals(request.getParameter("csrf")))) {
                View.displayError(response, 403, Message.INVALID_FORM_TOKEN);
                return;
            }
            request.setAttribute("csrf", csrf);
            request.setAttribute("role", account.role().name());
            request.setAttribute("account", account);
            request.setAttribute("nurse", MedicationService.isNurse(account));
            request.setAttribute("labels", Constants.CARE_PLAN_STATUS_LABELS);
            request.setAttribute("feedbackChanges", FEEDBACK_CHANGES);
            request.setAttribute("taskLabels", Constants.CARE_TASK_STATUS_LABELS);
            request.setAttribute("taskTypeLabels", Constants.CARE_TASK_TYPE_LABELS);
            request.setAttribute("categoryLabels", Constants.CARE_CATEGORY_LABELS);
            request.setAttribute("categoryOptions", Constants.CARE_CATEGORIES);
            request.setAttribute("diaryLabels", Constants.DAILY_DIARY_STATUS_LABELS);
            request.setAttribute("today", LocalDate.now(CenterTime.ZONE).toString());
            request.setAttribute("now", LocalDateTime.now(CenterTime.ZONE).withSecond(0).withNano(0).toString());
            String path = Objects.toString(request.getPathInfo(), "/");
            if ("/".equals(path) && !post) {
                if (account.role() == Role.DOCTOR) {
                    exams.sweep();
                }
                String requestedView = Objects.toString(request.getParameter("view"), "");
                Set<String> allowedViews = switch (account.role()) {
                    case MANAGER -> Set.of("overview", "residents", "plans", "task-dashboard", "diaries");
                    case STAFF -> Set.of("tasks", "diaries");
                    case DOCTOR -> Set.of("exams");
                    case FAMILY -> Set.of("plans", "diaries");
                    case ELDERLY -> Set.of("diaries");
                    default -> Set.of();
                };
                String defaultView = switch (account.role()) {
                    case MANAGER -> "overview";
                    case STAFF -> "tasks";
                    case DOCTOR -> null;
                    case FAMILY -> "plans";
                    case ELDERLY -> "diaries";
                    default -> "";
                };
                String selectedView = allowedViews.contains(requestedView) ? requestedView : defaultView;
                // Keep old Manager links/bookmarks working after task tracking moves into its dashboard.
                if (account.role() == Role.MANAGER && "tasks".equals(requestedView)) {
                    selectedView = "task-dashboard";
                }
                request.setAttribute("careView", selectedView);
                Map<String, Object> listing = care.list(account);
                listing.forEach(request::setAttribute);
                if (account.role() == Role.MANAGER && "task-dashboard".equals(request.getAttribute("careView"))) {
                    care.taskDashboard(account).forEach(request::setAttribute);
                }
                String listName = switch (account.role()) {
                    case MANAGER -> switch ((String) request.getAttribute("careView")) {
                        case "residents" -> "residents";
                        case "plans" -> "plans";
                        case "task-dashboard" -> "managerTasks";
                        case "diaries" -> "dailyDiaries";
                        default -> null;
                    };
                    case STAFF -> "tasks".equals(request.getAttribute("careView")) ? "tasks" : "dailyDiaries";
                    case DOCTOR -> null;
                    case FAMILY -> "plans".equals(request.getAttribute("careView")) ? "plans" : "dailyDiaries";
                    case ELDERLY -> "dailyDiaries";
                    default -> null;
                };
                if (listName != null) {
                    Object rows = listing.get(listName);
                    if ("tasks".equals(request.getAttribute("careView"))
                            || account.role() == Role.MANAGER
                                    && "task-dashboard".equals(request.getAttribute("careView"))) {
                        String taskStatus = Objects.toString(request.getParameter("status"), "ALL")
                                .strip().toUpperCase(Locale.ROOT);
                        if (!TASK_FILTER_STATUSES.contains(taskStatus)) {
                            taskStatus = "ALL";
                        }
                        String taskSearch = Objects.toString(request.getParameter("q"), "").strip();
                        if (taskSearch.length() > 100) {
                            taskSearch = taskSearch.substring(0, 100);
                        }
                        request.setAttribute("taskFilterStatus", taskStatus);
                        request.setAttribute("taskFilterSearch", taskSearch);
                        request.setAttribute("paginationSearch", taskSearch);
                        request.setAttribute("paginationStatus", "ALL".equals(taskStatus) ? null : taskStatus);
                        String taskCategory = Objects.toString(request.getParameter("category"), "ALL")
                                .strip().toUpperCase(Locale.ROOT);
                        if (!"ALL".equals(taskCategory) && !Constants.CARE_CATEGORIES.contains(taskCategory)) {
                            taskCategory = "ALL";
                        }
                        request.setAttribute("taskFilterCategory", taskCategory);
                        request.setAttribute("paginationCategory", "ALL".equals(taskCategory) ? null : taskCategory);
                        boolean overdueOnly = "1".equals(request.getParameter("overdue"));
                        request.setAttribute("taskFilterOverdue", overdueOnly);
                        request.setAttribute("paginationOverdue", overdueOnly ? "1" : null);
                        rows = filterCareRows(rows, taskStatus, taskSearch, List.of("title", "elderly", "staff"),
                                taskCategory, overdueOnly);
                    } else if (account.role() == Role.FAMILY && "plans".equals(listName) && rows instanceof List<?> familyPlans) {
                        String status = Objects.toString(request.getParameter("status"), "ALL").strip();
                        if ("DRAFT".equals(status) || !Constants.CARE_PLAN_STATUS_LABELS.containsKey(status)) {
                            status = "ALL";
                        }
                        String query = Objects.toString(request.getParameter("q"), "").strip();
                        query = query.substring(0, Math.min(query.length(), 100));
                        request.setAttribute("familyPlanTotal", familyPlans.size());
                        request.setAttribute("familyPlanWaiting", filterCareRows(rows, "WAITING_FEEDBACK", "", List.of()).size());
                        request.setAttribute("familyPlanActive", filterCareRows(rows, "ACTIVE", "", List.of()).size());
                        request.setAttribute("paginationSearch", query);
                        request.setAttribute("paginationStatus", "ALL".equals(status) ? null : status);
                        rows = filterCareRows(rows, status, query, List.of("title", "elderly", "id"));
                    }
                    if (account.role() == Role.STAFF && "tasks".equals(listName)) {
                        staffWeek(request, rows);
                    } else {
                        paginate(request, rows, listName, "/care", (String) request.getAttribute("careView"));
                    }
                }
            } else if (!post && "/residents".equals(path)) {
                permit(account.role() == Role.MANAGER);
                View.redirect(request, response, "/care?view=residents");
                return;
            } else if (path.matches("/plan/[1-9][0-9]{0,9}/tasks")) {
                permit(account.role() == Role.MANAGER);
                int id = number(path.split("/")[2]);
                request.setAttribute("taskPage", true);
                if (post) {
                    try {
                        if (!Set.of("assign", "editTask", "cancelTask").contains(field(request, "action", 20, true))) {
                            throw new IllegalArgumentException(Message.INVALID_ACTION);
                        }
                        View.redirect(request, response, "/care/" + process(request, account, "plan", id));
                        return;
                    } catch (IllegalStateException | IllegalArgumentException exception) {
                        response.setStatus(exception instanceof IllegalStateException ? 409 : 400);
                        request.setAttribute("error", exception.getMessage());
                    }
                }
                care.planAssignments(id).forEach(request::setAttribute);
            } else if ("/assignments".equals(path)) {
                permit(account.role() == Role.MANAGER);
                assignmentBoard(request, response, account, post);
                return;
            } else if (path.matches("/plan/[1-9][0-9]{0,9}/history")) {
                permit(account.role() == Role.MANAGER || account.role() == Role.FAMILY);
                int id = number(path.split("/")[2]);
                if (post) {
                    permit(account.role() == Role.MANAGER);
                    try {
                        if (!"copyDraft".equals(request.getParameter("action"))) {
                            throw new IllegalArgumentException(Message.INVALID_ACTION);
                        }
                        int copied = care.copyAsDraft(account, id, draft(request, false));
                        View.redirect(request, response, "/care/plan/" + copied + "?updated=copyDraft");
                        return;
                    } catch (IllegalArgumentException | IllegalStateException exception) {
                        response.setStatus(exception instanceof IllegalStateException ? 409 : 400);
                        request.setAttribute("error", exception.getMessage());
                    }
                }
                care.history(account, id).forEach(request::setAttribute);
                View.display(request, response, "care-history");
                return;
            } else if (!post && path.matches("/records/[1-9][0-9]{0,9}")) {
                // A doctor reads a resident's medical record: every exam and the chosen one in full.
                permit(account.role() == Role.DOCTOR);
                request.setAttribute("careView", "exams");
                exams.record(account, number(path.substring("/records/".length())),
                        optionalPositiveId(request.getParameter("exam"))).forEach(request::setAttribute);
                View.display(request, response, "care-record");
                return;
            } else if ("/exams".equals(path)) {
                // Managers book initial exams and can call a doctor now; doctors book periodic exams with themselves.
                permit(account.role() == Role.MANAGER || account.role() == Role.DOCTOR);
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
            } else if (path.matches("/(resident|plan|exam|task|diary)/[1-9][0-9]{0,9}")) {
                String[] parts = path.split("/");
                int id = number(parts[2]);
                String page = parts[1];
                request.setAttribute("careView", switch (page) {
                    case "resident" -> "residents";
                    case "plan" -> "plans";
                    case "exam" -> "exams";
                    case "diary" -> "diaries";
                    default -> "tasks";
                });
                permit(switch (page) {
                    case "resident" -> account.role() == Role.MANAGER;
                    case "exam" -> account.role() == Role.DOCTOR;
                    case "task" -> account.role() == Role.MANAGER || account.isCareWorker();
                    case "diary" -> account.role() == Role.MANAGER || account.role() == Role.FAMILY
                            || account.isCareWorker();
                    default -> account.role() == Role.MANAGER || account.role() == Role.FAMILY;
                });
                if (!post && "task".equals(page)) {
                    if (account.isCareWorker()) {
                        request.setAttribute("task", care.staffTask(account, id));
                        request.setAttribute("taskReturnWeek", weekStart(request).toString());
                        request.setAttribute("taskFilterSearch", searchValue(request.getParameter("q")));
                        request.setAttribute("taskReturnStatus", taskStatusValue(request.getParameter("status")));
                        request.setAttribute("taskReturnDiary", optionalPositiveId(request.getParameter("revisionDiary")));
                        View.display(request, response, "care-task");
                        return;
                    }
                    View.redirect(request, response, "/care?view=tasks");
                    return;
                }
                if (post) {
                    try {
                        String destination = process(request, account, page, id);
                        String target = destination != null ? "/care/" + destination
                                : "diary".equals(page) ? "/care/diary/" + id
                                    + ("saveNotes".equals(request.getParameter("action")) ? "?updated=notesSaved"
                                        : "submit".equals(request.getParameter("action")) && account.isCareWorker()
                                            ? "?updated=submitted" : "")
                                : "task".equals(page) && account.role() == Role.STAFF
                                    ? staffTaskTarget(request, id, taskSuccessStatus(request))
                                    : "task".equals(page) ? "/care?view=tasks" : "/care";
                        View.redirect(request, response, target);
                        return;
                    } catch (IllegalStateException | IllegalArgumentException exception) {
                        response.setStatus(exception instanceof IllegalStateException ? 409 : 400);
                        request.setAttribute("error", exception.getMessage());
                    }
                }
                switch (page) {
                    case "resident" -> care.resident(id).forEach(request::setAttribute);
                    case "exam" -> care.exam(account, id).forEach(request::setAttribute);
                    case "diary" -> {
                        care.dailyDiary(account, id).forEach(request::setAttribute);
                    }
                    case "task" -> {
                        if (account.isCareWorker()) {
                            request.setAttribute("task", care.staffTask(account, id));
                            request.setAttribute("taskReturnWeek", weekStart(request).toString());
                            request.setAttribute("taskFilterSearch", searchValue(request.getParameter("listSearch")));
                            request.setAttribute("taskReturnStatus", taskStatusValue(request.getParameter("listStatus")));
                            request.setAttribute("taskReturnDiary", optionalPositiveId(request.getParameter("revisionDiary")));
                            View.display(request, response, "care-task");
                            return;
                        }
                        Map<String, Object> listing = care.list(account);
                        listing.forEach(request::setAttribute);
                        paginate(request, listing.get("tasks"), "tasks", "/care", "tasks");
                    }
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
            log("Care workflow operation failed", exception);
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
                int plan = number(request.getParameter("plan"));
                if ("cancelTask".equals(request.getParameter("action"))) {
                    requireTaskCancellation(request);
                    care.cancelTask(plan, task);
                    View.redirect(request, response, "/care/assignments?day=" + day + "&cancelled=" + task + "#task-" + task);
                    return;
                }
                LocalDateTime at = Validation.dateTime(field(request, "at", 16, true), Message.TASK_TIME_INVALID);
                String shift = CareService.shiftAt(at.toLocalTime());
                care.reassign(manager, plan, task,
                        number(request.getParameter("employee")), shift, at);
                LocalDate workDay = at.toLocalDate();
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
            return "plan/" + care.create(account, id, draft(request, false));
        }
        if ("exam".equals(page)) {
            if ("start".equals(request.getParameter("action"))) {
                care.startExam(account, id);
                return "exam/" + id;
            }
            care.recommend(account, id, examField(request, "symptoms", "triệu chứng", 4000, false),
                    examField(request, "findings", "chẩn đoán", 4000, true),
                    examField(request, "treatment", "hướng điều trị", 4000, false),
                    examField(request, "recommendation", "khuyến nghị chăm sóc", 6000, false), prescriptions(request), stops(request),
                    request.getParameter("allergyChecked") != null, followUp(request), review(request));
            return "exam/" + id;
        }
        if ("task".equals(page)) {
            String action = field(request, "action", 20, true);
            if ("remind".equals(action)) {
                care.remindTask(account, id);
                return null;
            }
            if ("start".equals(action)) {
                care.startTask(account, id);
                return null;
            }
            if ("editReport".equals(action)) {
                int diaryId = number(request.getParameter("revisionDiary"));
                var actualTime = Validation.dateTime(field(request, "actualTime", 16, true), Message.TASK_TIME_INVALID);
                care.reviseTaskReport(account, id, diaryId, field(request, "outcome", 30, true), actualTime,
                        field(request, "result", 4000, true), field(request, "notes", 1000, false),
                        request.getParameter("incident") != null);
                return null;
            }
            String outcome = field(request, "outcome", 30, true);
            var actualTime = Validation.dateTime(field(request, "actualTime", 16, true), Message.TASK_TIME_INVALID);
            String result = field(request, "result", 4000, true);
            String notes = field(request, "notes", 1000, false);
            boolean incident = request.getParameter("incident") != null;
            if ("report".equals(action)) {
                care.reportTask(account, id, outcome, actualTime, result, notes, incident);
            } else {
                throw new IllegalArgumentException(Message.TASK_REPORT_INVALID);
            }
            return null;
        }
        if ("diary".equals(page)) {
            String action = field(request, "action", 20, true);
            if ("saveNotes".equals(action)) {
                care.saveDailyDiaryNotes(account, id, field(request, "staffNotes", 4000, false));
            } else if ("submit".equals(action)) {
                care.submitDailyDiary(account, id, field(request, "staffNotes", 4000, false));
            } else if ("feedback".equals(action)) {
                care.submitDailyDiaryFeedback(account, id, field(request, "feedback", 4000, true));
            } else if ("acknowledgeFeedback".equals(action)) {
                care.acknowledgeDailyDiaryFeedback(account, id, number(request.getParameter("familyId")),
                        field(request, "feedbackId", 36, true));
            } else {
                String notes = field(request, "reviewNotes", 1000, "return".equals(action));
                care.reviewDailyDiary(account, id, action, notes);
            }
            return null;
        }
        String action = field(request, "action", 20, true);
        if ("editDraft".equals(action)) {
            permit(account.role() == Role.MANAGER);
            care.editDraft(id, draft(request, true));
            return "plan/" + id + "?updated=editDraft";
        }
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
                requireTaskCancellation(request);
                care.cancelTask(id, task);
            }
            return "plan/" + id + "/tasks?updated=" + action + "#care-tasks";
        }
        if ("assign".equals(action)) {
            permit(account.role() == Role.MANAGER);
            String type = field(request, "type", 30, true);
            if (!Constants.TASK_TYPES.contains(type)) {
                throw new IllegalArgumentException(Message.TASK_TYPE_INVALID);
            }
            LocalDateTime at = Validation.dateTime(field(request, "at", 16, true), Message.TASK_TIME_INVALID);
            care.assign(account, id, new CareTaskAssignment(number(request.getParameter("employee")),
                    field(request, "title", 150, true), type, field(request, "category", 30, true),
                    field(request, "description", 4000, false), CareService.shiftAt(at.toLocalTime()), at));
            return "plan/" + id + "/tasks?updated=assign#care-tasks";
        }
        return "plan/" + care.transition(account, id, action,
                "feedback".equals(action) ? familyFeedback(request) : null,
                "revise".equals(action) ? draft(request, true) : null);
    }

    private static String familyFeedback(HttpServletRequest request) {
        if (request.getParameter("feedbackChange") == null) {
            return Validation.text(request.getParameter("feedback"), MAX_FEEDBACK, true,
                    Message.CARE_FEEDBACK_REQUIRED.formatted(MAX_FEEDBACK));
        }
        String kind = request.getParameter("feedbackChange");
        String change = FEEDBACK_CHANGES.get(kind);
        if (change == null) {
            throw new IllegalArgumentException("Chọn loại thay đổi mong muốn.");
        }
        String scope = switch (kind) {
            case "DATES" -> "Thời gian áp dụng kế hoạch";
            case "ADD" -> "Hoạt động mới";
            case "REVIEW" -> "Góp ý chung";
            default -> Validation.text(request.getParameter("feedbackScope"), 160, true,
                    "Chọn hoạt động cần thay đổi.");
        };
        String timing = switch (kind) {
            case "DATES" -> requestedPlanDates(request);
            case "TIMING" -> Validation.text(request.getParameter("feedbackTiming"), 120, true,
                    "Vui lòng ghi thời gian mong muốn (tối đa 120 ký tự).");
            case "ADD" -> field(request, "feedbackTiming", 120, false);
            default -> null;
        };
        String note = Validation.text(request.getParameter("feedbackNote"), 3500,
                !kind.equals("TIMING") && !kind.equals("DATES"),
                "Vui lòng ghi rõ đề nghị của gia đình (tối đa 3.500 ký tự).");
        var message = new StringBuilder().append("Nội dung cần điều chỉnh: ").append(scope)
                .append("\nĐề nghị: ").append(change);
        if (timing != null) {
            message.append(kind.equals("DATES") ? "\nNgày áp dụng mong muốn: "
                    : "\nThời điểm hoặc tần suất mong muốn: ").append(timing);
        }
        if (note != null) {
            message.append("\nGhi chú: ").append(note);
        }
        return message.toString();
    }

    private static String requestedPlanDates(HttpServletRequest request) {
        String start = field(request, "feedbackStart", 10, false);
        String end = field(request, "feedbackEnd", 10, false);
        if (start == null && end == null) {
            throw new IllegalArgumentException("Chọn ít nhất một ngày muốn thay đổi.");
        }
        LocalDate from = start == null ? null : Validation.date(start, "Ngày bắt đầu không hợp lệ.");
        LocalDate to = end == null ? null : Validation.date(end, "Ngày kết thúc không hợp lệ.");
        if (from != null && to != null && to.isBefore(from)) {
            throw new IllegalArgumentException("Ngày kết thúc không được trước ngày bắt đầu.");
        }
        var format = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");
        return (from == null ? "" : "Bắt đầu " + from.format(format))
                + (from != null && to != null ? " · " : "")
                + (to == null ? "" : "Kết thúc " + to.format(format));
    }

    private static void requireTaskCancellation(HttpServletRequest request) {
        if (!"yes".equals(request.getParameter("agreed"))) {
            throw new IllegalArgumentException("Cần xác nhận trước khi hủy công việc.");
        }
    }

    /** Manager's examination actions: create, update (time or doctor) or cancel. Returns the action done. */
    private String schedule(HttpServletRequest request, Account account) throws SQLException {
        String action = field(request, "action", 10, true);
        switch (action) {
            case "create" -> exams.create(account, resident(request), examTime(request), doctor(request));
            case "update" -> {
                if (!exams.reschedule(account, number(request.getParameter("exam")), examTime(request), doctor(request))) {
                    return "unchanged";
                }
            }
            case "cancel" -> exams.cancel(account, number(request.getParameter("exam")));
            case "urgent" -> exams.callNow(account, resident(request), doctor(request), reason(request));
            default -> throw new IllegalArgumentException(Message.EXAM_ACTION_INVALID);
        }
        return action;
    }

    /**
     * Medicine lines from the exam form. Each line is a set of parameters ending in its row number, for example
     * medName1, medDose1, medTimes1 ("08:00, 20:00"). Blank lines are ignored; a line with only some
     * fields filled in (a dose but no name, say) is rejected so nothing the doctor typed is silently lost.
     */
    private static List<PrescriptionDraft> prescriptions(HttpServletRequest request) {
        var drafts = new ArrayList<PrescriptionDraft>();
        for (int row = 1; row <= MAX_MEDICINES; row++) {
            String name = Validation.trimmed(request.getParameter("medName" + row));
            if (name.isEmpty() && Validation.trimmed(request.getParameter("medDose" + row)).isEmpty()
                    && Validation.trimmed(request.getParameter("medStrength" + row)).isEmpty()
                    && Validation.trimmed(request.getParameter("medNote" + row)).isEmpty()) {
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

    /** Current prescriptions to stop: ticked on most exams, or answered "Ngưng" on a periodic or follow-up exam. */
    private static List<Integer> stops(HttpServletRequest request) {
        var stops = new LinkedHashSet<Integer>();
        var values = request.getParameterValues("stop");
        if (values != null) {
            Arrays.stream(values).map(CareServlet::number).forEach(stops::add);
        }
        request.getParameterMap().forEach((name, answer) -> {
            if (REVIEWED_MED.matcher(name).matches() && "stop".equals(answer[0])) {
                stops.add(number(name.substring("review".length())));
            }
        });
        return List.copyOf(stops);
    }

    /** A periodic or follow-up exam's answers: keep or adjust the care plan, and each current medicine answered. */
    private static CareService.Review review(HttpServletRequest request) {
        var medicines = new HashSet<Integer>();
        for (String name : request.getParameterMap().keySet()) {
            if (REVIEWED_MED.matcher(name).matches()) {
                medicines.add(number(name.substring("review".length())));
            }
        }
        return new CareService.Review(Validation.trimmed(request.getParameter("plan")), medicines);
    }

    static String reason(HttpServletRequest request) {
        return Validation.text(request.getParameter("reason"), MAX_REASON, true, Message.EXAM_REASON_REQUIRED.formatted(MAX_REASON));
    }

    /** The optional follow-up on the exam form: all fields empty means none, otherwise all three are needed. */
    private static CareService.FollowUp followUp(HttpServletRequest request) {
        if (Validation.trimmed(request.getParameter("followUpDate")).isEmpty()
                && Validation.trimmed(request.getParameter("followUpTime")).isEmpty()
                && Validation.trimmed(request.getParameter("followUpReason")).isEmpty()) {
            return null;
        }
        return new CareService.FollowUp(slot(request, "followUp"),
                Validation.text(request.getParameter("followUpReason"), MAX_REASON, true,
                        Message.EXAM_REASON_REQUIRED.formatted(MAX_REASON)));
    }

    /** The resident picked in an exam form; shared with the urgent call on the health page. */
    static int resident(HttpServletRequest request) {
        return Validation.positiveId(request.getParameter("resident"), Message.EXAM_RESIDENT_REQUIRED);
    }

    /** The doctor picked in an exam form; shared with the urgent call on the health page. */
    static int doctor(HttpServletRequest request) {
        return Validation.positiveId(request.getParameter("doctor"), Message.EXAM_DOCTOR_REQUIRED);
    }

    private static LocalDateTime examTime(HttpServletRequest request) {
        return slot(request, "at");
    }

    /** The date and slot fields of exam-time.jspf, joined into one time. */
    private static LocalDateTime slot(HttpServletRequest request, String name) {
        String date = Validation.trimmed(request.getParameter(name + "Date"));
        String time = Validation.trimmed(request.getParameter(name + "Time"));
        return Validation.dateTime(date + "T" + time, Message.EXAM_TIME_INVALID);
    }

    private static CarePlanDraft draft(HttpServletRequest request, boolean allowExistingDates) {
        LocalDate starts = Validation.date(field(request, "starts", 10, true), Message.PLAN_DATES_INVALID);
        LocalDate ends = Validation.date(field(request, "ends", 10, true), Message.PLAN_DATES_INVALID);
        if ((!allowExistingDates && starts.isBefore(LocalDate.now(CenterTime.ZONE))) || ends.isBefore(starts)) {
            throw new IllegalArgumentException(Message.PLAN_DATES_PAST);
        }
        return new CarePlanDraft(field(request, "title", 150, true),
                field(request, "description", 6000, true), starts, ends);
    }

    private static String field(HttpServletRequest request, String key, int max, boolean required) {
        return Validation.text(request.getParameter(key), max, required, Message.CARE_FIELD_INVALID);
    }

    /** A text box of the exam form; the error names the box, since the form has several. */
    private static String examField(HttpServletRequest request, String key, String label, int max, boolean required) {
        String message = required ? Message.EXAM_TEXT_REQUIRED : Message.EXAM_TEXT_TOO_LONG;
        return Validation.text(request.getParameter(key), max, required, message.formatted(label, max));
    }

    private static int number(String value) {
        return Validation.positiveId(value, Message.CARE_ID_INVALID);
    }

    private static Integer optionalPositiveId(String value) {
        return value == null || value.isBlank() ? null : number(value);
    }

    private static String staffTaskTarget(HttpServletRequest request, int taskId, String updated) {
        if ("editReport".equals(request.getParameter("action"))) {
            return "/care/diary/" + number(request.getParameter("revisionDiary")) + "?updated=taskRevised";
        }
        String search = searchValue(Objects.toString(request.getParameter("listSearch"),
                request.getParameter("q")));
        String status = taskStatusValue(Objects.toString(request.getParameter("listStatus"),
                request.getParameter("status")));
        String category = Objects.toString(request.getParameter("category"), "");
        return "/care/task/" + taskId + "?week=" + weekStart(request)
                + ("list".equals(request.getParameter("layout")) ? "&layout=list" : "")
                + (Constants.CARE_CATEGORIES.contains(category) ? "&category=" + category : "")
                + (search.isEmpty() ? "" : "&q=" + URLEncoder.encode(search, StandardCharsets.UTF_8))
                + ("ALL".equals(status) ? "" : "&status=" + URLEncoder.encode(status, StandardCharsets.UTF_8))
                + "&updated=" + updated + "#task-report";
    }

    private static String taskSuccessStatus(HttpServletRequest request) {
        if ("start".equals(request.getParameter("action"))) {
            return "started";
        }
        return switch (Objects.toString(request.getParameter("outcome"), "")) {
            case "CANCELLED" -> "cancelled";
            case "DEFERRED" -> "deferred";
            default -> "reported";
        };
    }

    private static String taskStatusValue(String value) {
        String status = Objects.toString(value, "ALL").strip().toUpperCase(Locale.ROOT);
        return TASK_FILTER_STATUSES.contains(status) ? status : "ALL";
    }

    private static String searchValue(String value) {
        String search = Objects.toString(value, "").strip();
        return search.length() > 100 ? search.substring(0, 100) : search;
    }

    private static LocalDate weekStart(HttpServletRequest request) {
        LocalDate day = LocalDate.now(CenterTime.ZONE);
        String requested = request.getParameter("week");
        if (requested != null && requested.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
            try {
                day = LocalDate.parse(requested);
            } catch (DateTimeParseException ignored) {
                // Keep the current week for invalid input.
            }
        }
        return day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    private static void staffWeek(HttpServletRequest request, Object rows) {
        LocalDate start = weekStart(request);
        LocalDate end = start.plusDays(6);
        var days = start.datesUntil(end.plusDays(1)).map(LocalDate::toString).toList();
        var grid = new LinkedHashMap<String, Map<String, List<Map<String, Object>>>>();
        CareService.SHIFT_STARTS.keySet().forEach(shift -> grid.put(shift, new LinkedHashMap<>()));
        var visible = new ArrayList<Map<String, Object>>();
        for (var task : filterCareRows(rows, "ALL", "", List.of())) {
            String date = Objects.toString(task.get("shiftDate"), "");
            var byDay = grid.get(task.get("shift"));
            if (byDay != null && days.contains(date)) {
                byDay.computeIfAbsent(date, key -> new ArrayList<>()).add(task);
                visible.add(task);
            }
        }
        request.setAttribute("tasks", visible);
        request.setAttribute("staffWeekGrid", grid);
        request.setAttribute("staffWeekDays", days);
        request.setAttribute("staffWeekStart", start.toString());
        request.setAttribute("staffWeekEnd", end.toString());
        request.setAttribute("staffWeekPrevious", start.minusWeeks(1).toString());
        request.setAttribute("staffWeekNext", start.plusWeeks(1).toString());
        request.setAttribute("staffWeekTaskCount", visible.size());
        request.setAttribute("staffCurrentWeek", LocalDate.now(CenterTime.ZONE)
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString());
    }

    private static void paginate(HttpServletRequest request, Object rows, String attribute, String path, String view) {
        if (attribute == null || !(rows instanceof List<?> list)) {
            return;
        }
        String requestedPage = Objects.toString(request.getAttribute("paginationRequestedPage"),
                request.getParameter("page"));
        var page = PageWindow.of(list, requestedPage, PageWindow.DEFAULT_PAGE_SIZE);
        request.setAttribute(attribute, page.getItems());
        request.setAttribute("pagination", page);
        request.setAttribute("paginationPath", path);
        request.setAttribute("paginationView", view);
    }

    private static List<Map<String, Object>> filterCareRows(Object rows, String status, String search, List<String> fields) {
        return filterCareRows(rows, status, search, fields, "ALL");
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> filterCareRows(Object rows, String status, String search,
                                                             List<String> fields, String category) {
        return filterCareRows(rows, status, search, fields, category, false);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> filterCareRows(Object rows, String status, String search,
                                                             List<String> fields, String category, boolean overdueOnly) {
        if (!(rows instanceof List<?> list)) {
            return List.of();
        }
        String needle = search.toLowerCase(Locale.ROOT);
        LocalDateTime now = LocalDateTime.now(CenterTime.ZONE);
        return list.stream()
                .filter(Map.class::isInstance)
                .map(row -> (Map<String, Object>) row)
                .filter(task -> "ALL".equals(status) || "OPEN".equals(status)
                        && ("PENDING".equals(task.get("status")) || "IN_PROGRESS".equals(task.get("status")))
                        || status.equals(task.get("status")))
                .filter(task -> "ALL".equals(category) || category.equals(task.get("category")))
                .filter(task -> !overdueOnly || ("PENDING".equals(task.get("status"))
                        || "IN_PROGRESS".equals(task.get("status")))
                        && task.get("scheduled") instanceof java.sql.Timestamp scheduled
                        && scheduled.toLocalDateTime().isBefore(now))
                .filter(task -> needle.isEmpty() || fields.stream()
                        .map(task::get)
                        .filter(Objects::nonNull)
                        .map(value -> value.toString().toLowerCase(Locale.ROOT))
                        .anyMatch(value -> value.contains(needle)))
                .toList();
    }

    private static void permit(boolean allowed) {
        if (!allowed) {
            throw new SecurityException();
        }
    }
}

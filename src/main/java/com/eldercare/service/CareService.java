package com.eldercare.service;

import com.eldercare.constants.CenterTime;
import com.eldercare.constants.Constants;
import com.eldercare.constants.Message;
import com.eldercare.dto.CarePlanDraft;
import com.eldercare.dto.CareTaskAssignment;
import com.eldercare.dto.PrescriptionDraft;
import com.eldercare.model.Account;
import com.eldercare.model.Role;
import com.eldercare.repository.AdmissionRepository;
import com.eldercare.repository.CareRepository;
import com.eldercare.utils.AdmissionDocuments;
import com.eldercare.utils.Database;

import java.sql.Connection;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Period;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;

import static com.eldercare.utils.Jdbc.transaction;

/**
 * Care planning and daily care after check-in.
 *
 * <pre>
 * Doctor recommends -> Manager creates DRAFT --send--> WAITING_FEEDBACK
 *   family: feedback --> REVISION_REQUIRED --revise--> new version WAITING_FEEDBACK
 *   family: accept   --> FAMILY_ACCEPTED --confirm--> CONFIRMED --first task assigned--> ACTIVE
 *   staff reports planned tasks --> system generates the daily diary --> PENDING_REVIEW
 *       --> APPROVED --> PUBLISHED to Family
 *       manager returns --> REVISION_REQUIRED --> Staff corrects task reports and regenerates the diary
 * </pre>
 */
public final class CareService {
    /** The doctor sees the readings taken this many hours before an exam. */
    public static final int READINGS_BEFORE_EXAM_HOURS = 24;
    public static final int SHIFT_HOURS = 8;
    /** Start time of each shift, in the order the manager picks them. */
    public static final Map<String, LocalTime> SHIFT_STARTS = shiftStarts();
    public static final Map<String, LocalTime> SHIFT_ENDS = Map.of(
            "Morning", LocalTime.of(12, 0),
            "Afternoon", LocalTime.of(17, 30),
            "Night", LocalTime.of(23, 0));

    private final CareRepository care = new CareRepository();
    private final MedicationService medications = new MedicationService();
    private final ExamService exams = new ExamService();
    private static final DateTimeFormatter EXAM_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    // ---- Reading ----

    /** Start page data for each role. */
    public Map<String, Object> list(Account account) throws SQLException {
        try (var connection = Database.connect()) {
            return switch (account.role()) {
                case MANAGER -> Map.of("plans", care.allPlans(connection), "residents", care.activeResidents(connection),
                        "managerTasks", care.managerTasks(connection),
                        "dailyDiaries", addDiaryDeadlineState(care.dailyDiariesForManager(connection)));
                case FAMILY -> Map.of("plans", care.familyPlans(connection, account.id()),
                        "dailyDiaries", care.familyDailyDiaries(connection, account.id()));
                case DOCTOR -> doctorList(connection, account.id());
                case STAFF -> Map.of("tasks", care.staffTasks(connection, account.id()),
                        "dailyDiaries", addDiaryDeadlineState(care.dailyDiariesForStaff(connection, account.id())));
                case ELDERLY -> Map.of("dailyDiaries", care.residentDailyDiaries(connection, account.id()));
                default -> throw new SecurityException();
            };
        }
    }

    /**
     * Doctor's start page: pending exams by time, each with the number of abnormal readings in the 24 hours
     * before it and whether it is today, then every finished exam, newest first (the page shows them 10 at a time),
     * and how many residents have alerts.
     */
    private Map<String, Object> doctorList(Connection connection, int doctor) throws SQLException {
        LocalDate today = LocalDate.now(CenterTime.ZONE);
        var pending = new ArrayList<Map<String, Object>>();
        var done = new ArrayList<Map<String, Object>>();
        var alerted = new HashSet<Object>();
        for (var exam : care.doctorExams(connection, doctor)) {
            if ("SCHEDULED".equals(exam.get("status"))) {
                LocalDateTime at = ((Timestamp) exam.get("scheduled")).toLocalDateTime();
                var readings = care.healthBetween(connection, (Integer) exam.get("resident"), at.minusHours(READINGS_BEFORE_EXAM_HOURS), at);
                int abnormal = 0;
                for (var reading : readings) {
                    abnormal += HealthThresholds.flags(reading).size();
                }
                exam.put("readings", readings.size());
                exam.put("abnormal", abnormal);
                if (abnormal > 0) {
                    alerted.add(exam.get("resident"));
                }
                exam.put("today", at.toLocalDate().equals(today));
                // Started on an earlier day and still without a result: the doctor most likely forgot to finish it.
                var started = (Timestamp) exam.get("started");
                exam.put("unfinished", started != null && started.toLocalDateTime().toLocalDate().isBefore(today));
                pending.add(exam);
            } else {
                done.add(exam);
            }
        }
        return Map.of("pending", pending, "done", done, "alerts", alerted.size());
    }

    /** A plan page. Managers also get the resident, tasks and the employees they can assign. */
    public Map<String, Object> plan(Account account, int id) throws SQLException {
        try (var connection = Database.connect()) {
            if (account.role() == Role.MANAGER) {
                var plan = required(care.findPlan(connection, id));
                var data = resident(connection, (Integer) plan.get("resident"));
                data.put("plan", plan);
                data.put("tasks", care.planTasks(connection, id));
                data.put("employees", care.careEmployees(connection));
                return data;
            }
            if (account.role() == Role.FAMILY) {
                return Map.of("plan", required(care.findFamilyPlan(connection, id, account.id())));
            }
            throw new SecurityException();
        }
    }

    /** Resident page used by the manager to start a plan. */
    public Map<String, Object> resident(int id) throws SQLException {
        try (var connection = Database.connect()) {
            return resident(connection, id);
        }
    }

    public Map<String, Object> planAssignments(int id) throws SQLException {
        try (var connection = Database.connect()) {
            var plan = required(care.findPlan(connection, id));
            var tasks = care.planTasks(connection, id);
            var timetable = new LinkedHashMap<String, List<Map<String, Object>>>();
            for (var task : tasks) {
                if (!"CANCELLED".equals(task.get("status"))) {
                    String day = task.get("localTime").toString().substring(0, 10);
                    timetable.computeIfAbsent(day, date -> new ArrayList<>()).add(task);
                }
            }
            return Map.of("plan", plan, "tasks", tasks, "timetable", timetable,
                    "employees", care.careEmployees(connection));
        }
    }

    public Map<String, Object> history(Account account, int id) throws SQLException {
        try (var connection = Database.connect()) {
            boolean family = account.role() == Role.FAMILY;
            if (!family && account.role() != Role.MANAGER) {
                throw new SecurityException();
            }
            var plan = required(family ? care.findFamilyPlan(connection, id, account.id()) : care.findPlan(connection, id));
            return Map.of("plan", plan, "versions", care.planHistory(connection, id, (Integer) plan.get("resident"), family));
        }
    }

    public Map<String, Object> shiftBoard(LocalDate date) throws SQLException {
        try (var connection = Database.connect()) {
            return Map.of("tasks", care.shiftBoard(connection, date), "employees", care.careEmployees(connection));
        }
    }

    /**
     * Examination page for a doctor: the resident, the previous result, and measurements from the 24 hours
     * before the exam with values outside the warning thresholds flagged.
     */
    public Map<String, Object> exam(Account doctor, int id) throws SQLException {
        try (var connection = Database.connect()) {
            var exam = required(care.findExam(connection, id, doctor.id()));
            int resident = (Integer) exam.get("resident");
            LocalDateTime at = ((Timestamp) exam.get("scheduled")).toLocalDateTime();
            exam.put("age", Period.between(LocalDate.parse(exam.get("birth").toString()),
                    at.toLocalDate()).getYears());
            exam.put("medicalIsImage", AdmissionDocuments.isImage((String) exam.get("medicalDoc")));
            var readings = care.healthBetween(connection, resident, at.minusHours(READINGS_BEFORE_EXAM_HOURS), at);
            int abnormal = 0;
            for (var reading : readings) {
                var flags = HealthThresholds.flags(reading);
                reading.put("flags", flags);
                reading.put("flagLabels", HealthThresholds.labels(reading));
                abnormal += flags.size();
                trimNumbers(reading);
            }
            var data = new LinkedHashMap<String, Object>();
            data.put("exam", exam);
            if (exam.get("admissionId") instanceof Integer admissionId) {
                data.put("examAdmissionServices", new AdmissionRepository().requestServices(connection, admissionId));
            }
            data.put("readings", readings);
            data.put("abnormalCount", abnormal);
            if (readings.isEmpty()) {
                var latest = care.health(connection, resident);
                for (var item : latest) {
                    item.put("flags", HealthThresholds.flags(item));
                    item.put("flagLabels", HealthThresholds.labels(item));
                    trimNumbers(item);
                }
                data.put("baselineReadings", latest);
            }
            data.put("previous", care.previousExam(connection, resident, id));
            data.put("nextExam", exams.nextExam(connection, resident, id));
            data.put("nextDate", exams.nextDate(connection).toString());
            data.putAll(medications.examData(connection, id, resident));
            data.put("knownAllergies", MedicationService.hasAllergies(exam.get("allergies")));
            return data;
        }
    }

    /** Manager review page, assigned Staff editor, or published diary for verified Family. */
    public Map<String, Object> dailyDiary(Account actor, int id) throws SQLException {
        if (actor.role() == Role.FAMILY) {
            try (var connection = Database.connect()) {
                var diary = required(care.familyDailyDiary(connection, id, actor.id()));
                var data = new LinkedHashMap<String, Object>();
                data.put("dailyDiary", diary);
                data.put("taskReports", diaryTaskRows(connection, id));
                var feedback = care.familyDiaryFeedback(connection, id, actor.id());
                data.put("familyDiaryFeedback", feedback);
                data.put("canContinueFeedback", feedback.isEmpty() || feedback.get("acknowledgedAt") != null);
                return data;
            }
        }
        if (actor.role() != Role.MANAGER && !actor.isCareWorker()) {
            throw new SecurityException();
        }
        try (var connection = Database.connect()) {
            var diary = required(care.dailyDiary(connection, id));
            String status = (String) diary.get("status");
            if (actor.isCareWorker() && (!care.staffHasTaskForDiary(connection, id, actor.id())
                    || !List.of("DRAFT", "REVISION_REQUIRED").contains(status))) {
                throw new SecurityException();
            }
            var data = new LinkedHashMap<String, Object>();
            data.put("dailyDiary", diary);
            var taskReports = diaryTaskRows(connection, id);
            for (var task : taskReports) {
                task.put("canEditReport", actor.isCareWorker()
                        && "REVISION_REQUIRED".equals(status)
                        && Objects.equals(task.get("employeeId"), actor.id())
                        && task.get("reportedAt") != null);
            }
            data.put("taskReports", taskReports);
            data.put("allTasksReported", care.diaryTasksReported(connection, id));
            data.put("hasTaskReportChanges", care.diaryTaskReportUpdatedSinceRevision(connection, id));
            data.put("canResubmitGeneratedDiary", actor.isCareWorker() && "REVISION_REQUIRED".equals(status));
            data.put("diaryLate", isDiaryLate(diary));
            data.put("diaryDeadline", diaryDeadline(diary));
            if (actor.role() == Role.MANAGER) {
                data.put("familyDiaryFeedbacks", care.familyDiaryFeedbacks(connection, id));
            }
            return data;
        }
    }

    /** A verified family member can comment on an approved and published diary. */
    public void submitDailyDiaryFeedback(Account family, int diaryId, String feedback) throws SQLException {
        if (family.role() != Role.FAMILY || feedback == null || feedback.isBlank() || feedback.length() > 4000) {
            throw new IllegalArgumentException(Message.DIARY_FEEDBACK_REQUIRED);
        }
        transaction(connection -> {
            var diary = required(care.familyDailyDiary(connection, diaryId, family.id()));
            var previous = care.familyDiaryFeedback(connection, diaryId, family.id());
            if (!previous.isEmpty() && previous.get("acknowledgedAt") != null) {
                String existingText = Objects.toString(previous.get("feedback"), "");
                if (existingText.length() + feedback.strip().length() + 30 > 4000) {
                    throw new IllegalArgumentException(Message.DIARY_FEEDBACK_TOO_LONG);
                }
            }
            check(care.saveFamilyDiaryFeedback(connection, diaryId, family.id(), feedback.strip()),
                    Message.DIARY_FEEDBACK_WAITING_MANAGER);
            care.notifyDiaryManagers(connection, Message.NOTICE_DAILY_DIARY_FEEDBACK,
                    family.fullName() + " đã góp ý nhật ký ngày " + diary.get("diaryDate")
                            + " của " + diary.get("elderly") + ".");
            return null;
        });
    }

    /** Manager acknowledges a Family comment so that Family can continue the discussion. */
    public void acknowledgeDailyDiaryFeedback(Account manager, int diaryId, int familyId) throws SQLException {
        if (manager.role() != Role.MANAGER) {
            throw new SecurityException();
        }
        transaction(connection -> {
            var diary = required(care.dailyDiary(connection, diaryId));
            check(care.acknowledgeFamilyDiaryFeedback(connection, diaryId, familyId),
                    Message.DIARY_FEEDBACK_NOT_PENDING);
            care.notifyDiaryUser(connection, familyId, "Quản lý đã tiếp nhận góp ý nhật ký",
                    "Bạn có thể gửi thêm ý kiến cho nhật ký ngày " + diary.get("diaryDate") + " của "
                            + diary.get("elderly") + ".");
            return null;
        });
    }

    /** Manager's separate task dashboard; this summarizes approved-plan tasks without creating assignments. */
    public Map<String, Object> taskDashboard(Account manager) throws SQLException {
        if (manager.role() != Role.MANAGER) {
            throw new SecurityException();
        }
        try (var connection = Database.connect()) {
            var tasks = care.managerTasks(connection);
            LocalDateTime now = LocalDateTime.now(CenterTime.ZONE);
            int pending = 0, inProgress = 0, completed = 0, notCompleted = 0;
            int deferred = 0, cancelled = 0, overdue = 0, medicationPending = 0, medicationOverdue = 0;
            var followUp = new ArrayList<Map<String, Object>>();
            for (var task : tasks) {
                String status = Objects.toString(task.get("status"), "");
                boolean open = "PENDING".equals(status) || "IN_PROGRESS".equals(status);
                boolean late = open && task.get("scheduled") instanceof Timestamp scheduled
                        && scheduled.toLocalDateTime().isBefore(now);
                switch (status) {
                    case "PENDING" -> pending++;
                    case "IN_PROGRESS" -> inProgress++;
                    case "COMPLETED" -> completed++;
                    case "NOT_COMPLETED" -> notCompleted++;
                    case "DEFERRED" -> deferred++;
                    case "CANCELLED" -> cancelled++;
                    default -> { }
                }
                if (late) overdue++;
                if ("MEDICATION".equals(task.get("category")) && open) {
                    medicationPending++;
                    if (late) medicationOverdue++;
                }
                if (late || "NOT_COMPLETED".equals(status) || "DEFERRED".equals(status)
                        || "CANCELLED".equals(status) && task.get("reportedAt") != null) {
                    task.put("overdue", late);
                    task.put("medicationPriority", "MEDICATION".equals(task.get("category")));
                    followUp.add(task);
                }
            }
            return Map.ofEntries(Map.entry("taskTotal", tasks.size()), Map.entry("taskPending", pending),
                    Map.entry("taskInProgress", inProgress), Map.entry("taskCompleted", completed),
                    Map.entry("taskNotCompleted", notCompleted), Map.entry("taskDeferred", deferred),
                    Map.entry("taskCancelled", cancelled), Map.entry("taskOverdue", overdue),
                    Map.entry("medicationPending", medicationPending), Map.entry("medicationOverdue", medicationOverdue),
                    Map.entry("taskFollowUp", followUp));
        }
    }

    private List<Map<String, Object>> diaryTaskRows(Connection connection, int diaryId) throws SQLException {
        var rows = care.diaryTasks(connection, diaryId);
        for (var row : rows) {
            String status = Objects.toString(row.get("status"), "");
            row.put("statusLabel", "CANCELLED".equals(status) && row.get("reportedAt") != null
                    ? "Cư dân từ chối / hủy"
                    : Constants.CARE_TASK_STATUS_LABELS.getOrDefault(status, status));
            row.put("categoryLabel", Constants.CARE_CATEGORY_LABELS.getOrDefault(
                    Objects.toString(row.get("category"), ""), "Khác"));
            row.put("medicationPriority", "MEDICATION".equals(row.get("category")));
        }
        return rows;
    }

    private String diaryTaskSummary(List<Map<String, Object>> taskRows) {
        var lines = new ArrayList<String>();
        for (var task : taskRows) {
            lines.add(diaryTaskLine(task, true));
        }
        return lines.isEmpty() ? "Trong ngày không có công việc chăm sóc theo kế hoạch." : String.join("\n", lines);
    }

    private static Map<String, String> generatedDiarySummary(List<Map<String, Object>> tasks) {
        var categoryFields = Map.of(
                "MEAL", "MEAL", "PERSONAL_CARE", "PERSONAL_CARE", "MOBILITY", "MOBILITY",
                "EXERCISE", "EXERCISE", "RECREATION", "RECREATION", "REST", "REST",
                "MEDICATION", "MEDICATION", "HEALTH", "HEALTH", "MENTAL", "MENTAL", "OTHER", "OTHER");
        var grouped = new LinkedHashMap<String, StringBuilder>();
        var incidents = new ArrayList<String>();
        var notes = new ArrayList<String>();
        for (var task : tasks) {
            String field = categoryFields.getOrDefault(Objects.toString(task.get("category"), ""), "OTHER");
            grouped.computeIfAbsent(field, ignored -> new StringBuilder());
            if (grouped.get(field).length() > 0) {
                grouped.get(field).append('\n');
            }
            grouped.get(field).append(diaryTaskLine(task, false));
            if (Boolean.TRUE.equals(task.get("incident"))) {
                incidents.add(diaryTaskLine(task, false));
            }
            if (task.get("notes") != null && !task.get("notes").toString().isBlank()) {
                notes.add(Objects.toString(task.get("title"), "Công việc") + ": " + task.get("notes"));
            }
        }
        var summary = new LinkedHashMap<String, String>();
        for (String field : List.of("MEAL", "PERSONAL_CARE", "MOBILITY", "EXERCISE", "RECREATION",
                "REST", "MEDICATION", "HEALTH", "MENTAL", "OTHER")) {
            var value = grouped.get(field);
            summary.put(field, value == null ? null : value.toString());
        }
        summary.put("INCIDENTS", incidents.isEmpty() ? "Không ghi nhận sự cố trong các task." : String.join("\n", incidents));
        summary.put("NOTES", notes.isEmpty() ? "Không có ghi chú bổ sung từ Staff." : String.join("\n", notes));
        return summary;
    }

    private static String diaryTaskLine(Map<String, Object> task, boolean includePlanDescription) {
        var time = DateTimeFormatter.ofPattern("HH:mm");
        var line = new StringBuilder();
        if (task.get("scheduled") instanceof Timestamp scheduled) {
            line.append(scheduled.toLocalDateTime().format(time)).append(" · ");
        }
        if (task.get("performedAt") instanceof Timestamp performed) {
            line.append("Thực hiện ").append(performed.toLocalDateTime().format(time)).append(" · ");
        }
        if (includePlanDescription && task.get("planName") != null) {
            line.append("Kế hoạch: ").append(task.get("planName")).append(" · ");
        }
        line.append(Objects.toString(task.get("title"), "Công việc"))
                .append(" · ").append(Objects.toString(task.get("categoryLabel"), "Khác"))
                .append(" · ").append(Objects.toString(task.get("statusLabel"), "Chưa xác định"));
        if (task.get("staff") != null) {
            line.append(" · Nhân viên: ").append(task.get("staff"));
        }
        if (task.get("result") != null && !task.get("result").toString().isBlank()) {
            String resultLabel = "COMPLETED".equals(task.get("status")) ? "Kết quả" : "Lý do / tình trạng";
            line.append(" · ").append(resultLabel).append(": ").append(task.get("result"));
        }
        if (includePlanDescription && task.get("description") != null && !task.get("description").toString().isBlank()) {
            line.append(" · Hướng dẫn kế hoạch: ").append(task.get("description"));
        }
        if (task.get("notes") != null && !task.get("notes").toString().isBlank()) {
            line.append(" · Ghi chú: ").append(task.get("notes"));
        }
        if (Boolean.TRUE.equals(task.get("incident"))) {
            line.append(" · Có sự cố");
        }
        return line.toString();
    }

    private Map<String, Object> resident(Connection connection, int id) throws SQLException {
        var resident = required(care.residentSummary(connection, id));
        resident.put("medicalIsImage", AdmissionDocuments.isImage((String) resident.get("medicalDoc")));
        var health = care.health(connection, id);
        for (var reading : health) {
            reading.put("flags", HealthThresholds.flags(reading));
            reading.put("flagLabels", HealthThresholds.labels(reading));
            trimNumbers(reading);
        }
        return new LinkedHashMap<>(Map.of("resident", resident, "health", health,
                "recommendation", care.latestRecommendation(connection, id),
                "services", care.admissionServices(connection, resident.get("admission"))));
    }

    /** Shows 80 and 36.5 instead of 80.00 and 36.50. */
    private static void trimNumbers(Map<String, Object> reading) {
        reading.replaceAll((key, value) -> value instanceof BigDecimal number
                ? number.stripTrailingZeros().toPlainString() : value);
    }

    // ---- Doctor ----

    /** The doctor starts one of their pending exams, from its booked time on. */
    public void startExam(Account doctor, int exam) throws SQLException {
        transaction(connection -> {
            var row = required(care.findExam(connection, exam, doctor.id()));
            if (!"SCHEDULED".equals(row.get("status"))) {
                throw new IllegalStateException(Message.EXAM_TAKEN);
            }
            LocalDateTime now = LocalDateTime.now(CenterTime.ZONE).withSecond(0).withNano(0);
            LocalDateTime booked = ((Timestamp) row.get("scheduled")).toLocalDateTime();
            if (now.isBefore(booked)) {
                throw new IllegalArgumentException(Message.EXAM_TOO_EARLY.formatted(booked.format(EXAM_TIME)));
            }
            check(care.startExam(connection, exam, doctor.id(), now), Message.EXAM_TAKEN);
            return null;
        });
    }

    /**
     * Saves the exam result, care recommendation and prescriptions, stops prescriptions the doctor no longer wants,
     * completes the exam, books the next exam (required unless one is booked), sends the result and prescriptions to the family and
     * notifies managers. A periodic or follow-up exam must also review every current medicine and say whether the
     * care plan stays; managers are only told when it changes.
     */
    public void recommend(Account doctor, int exam, String symptoms, String findings, String treatment,
                          String recommendation, List<PrescriptionDraft> drafts, List<Integer> stops,
                          boolean allergyChecked, FollowUp followUp, Review review) throws SQLException {
        transaction(connection -> {
            var row = required(care.findExam(connection, exam, doctor.id()));
            // Periodic and follow-up results are only taken after "Bắt đầu khám"; the initial exam keeps its own flow.
            if (!"INITIAL".equals(row.get("type")) && "SCHEDULED".equals(row.get("status"))
                    && row.get("started") == null) {
                throw new IllegalStateException(Message.EXAM_NOT_STARTED);
            }
            int resident = (Integer) row.get("resident");
            // Doctors do not book exams: each exam books the next one, unless one is already booked.
            if (followUp == null && exams.nextExam(connection, resident, exam).isEmpty()) {
                throw new IllegalArgumentException(Message.EXAM_NEXT_REQUIRED);
            }
            boolean reviewing = REVIEW_TYPES.contains(row.get("type"));
            if (reviewing && !Set.of("keep", "adjust").contains(review.plan())) {
                throw new IllegalArgumentException(Message.EXAM_PLAN_CHOICE);
            }
            if (reviewing && !review.medicines().containsAll(medications.currentIds(connection, resident, exam))) {
                throw new IllegalArgumentException(Message.EXAM_MED_REVIEW);
            }
            boolean planKept = reviewing && "keep".equals(review.plan());
            String advice = planKept ? null : recommendation;
            if (!planKept && advice == null) {
                throw new IllegalArgumentException(Message.EXAM_RECOMMENDATION_REQUIRED);
            }
            check(care.completeExam(connection, exam, doctor.id(), symptoms, findings, treatment, advice),
                    Message.EXAM_TAKEN);
            LocalDate stayEnds = row.get("stayEnds") == null ? null : LocalDate.parse(row.get("stayEnds").toString());
            var prescribed = medications.prescribe(connection, exam, resident, row.get("allergies"), stayEnds, drafts,
                    stops, allergyChecked);
            if (followUp != null) {
                exams.bookFollowUp(connection, doctor, resident, exam, followUp.at(), followUp.reason());
            }
            if (!planKept) {
                care.notifyManagers(connection, Message.NOTICE_RECOMMENDATION,
                        Message.NOTICE_RECOMMENDATION_BODY.formatted(row.get("elderly"), doctor.fullName()));
            }
            String body = Message.NOTICE_EXAM_RESULT_BODY.formatted(row.get("elderly"), doctor.fullName(), findings,
                    planKept ? Message.EXAM_PLAN_KEPT : advice);
            if (!prescribed.added().isEmpty()) {
                body += Message.NOTICE_EXAM_RESULT_MEDS.formatted(String.join("\n- ", prescribed.added()));
            }
            if (!prescribed.stopped().isEmpty()) {
                body += Message.NOTICE_EXAM_RESULT_STOPPED.formatted(String.join(", ", prescribed.stopped()));
            }
            if (followUp != null) {
                body += Message.NOTICE_EXAM_RESULT_FOLLOW_UP.formatted(followUp.at().format(EXAM_TIME), followUp.reason());
            }
            care.notifyVerifiedFamily(connection, resident, Message.NOTICE_EXAM_RESULT, body, "EXAMINATION");
            return null;
        });
    }

    /** A follow-up exam the doctor books at the end of an exam. */
    public record FollowUp(LocalDateTime at, String reason) {}

    /** Exams that check on an ongoing treatment, so they review the care plan and current medicines. */
    public static final Set<String> REVIEW_TYPES = Set.of("PERIODIC", "FOLLOW_UP");

    /** A periodic or follow-up exam's answers: "keep" or "adjust" the care plan, and the medicines it reviewed. */
    public record Review(String plan, Set<Integer> medicines) {}

    // ---- Plans ----

    /**
     * Creates a DRAFT plan. The period must fall inside an active stay, a doctor must have recommended care,
     * and no other plan in use may overlap it.
     */
    public int create(Account manager, int resident, CarePlanDraft draft) throws SQLException {
        return transaction(connection -> {
            required(care.lockActiveResident(connection, resident));
            validatePlanPeriod(connection, resident, 0, draft);
            if (!care.hasRecommendation(connection, resident)) {
                throw new IllegalStateException(Message.PLAN_NEEDS_RECOMMENDATION);
            }
            return care.insertPlan(connection, manager.id(), resident, null, draft, "DRAFT");
        });
    }

    public int copyAsDraft(Account manager, int version, CarePlanDraft draft) throws SQLException {
        int resident;
        try (var connection = Database.connect()) {
            resident = (Integer) required(care.findPlan(connection, version)).get("resident");
        }
        return create(manager, resident, draft);
    }

    private void validatePlanPeriod(Connection connection, int resident, int excludedPlan, CarePlanDraft draft)
            throws SQLException {
        if (!care.stayCovers(connection, resident, draft.starts(), draft.ends())) {
            throw new IllegalStateException(Message.PLAN_OUTSIDE_STAY);
        }
        if (care.hasOverlappingPlan(connection, resident, excludedPlan, draft.starts(), draft.ends())) {
            throw new IllegalStateException(Message.PLAN_OVERLAPS);
        }
    }

    public void editDraft(int id, CarePlanDraft draft) throws SQLException {
        transaction(connection -> {
            int resident = (Integer) required(care.findPlan(connection, id)).get("resident");
            required(care.lockActiveResident(connection, resident));
            var plan = required(care.lockPlan(connection, id));
            requireState((String) plan.get("status"), "DRAFT");
            if (!draft.starts().equals(dateValue(plan.get("starts")))
                    || !draft.ends().equals(dateValue(plan.get("ends")))) {
                if (draft.starts().isBefore(LocalDate.now(CenterTime.ZONE))) {
                    throw new IllegalArgumentException(Message.PLAN_DATES_PAST);
                }
                validatePlanPeriod(connection, resident, id, draft);
            }
            care.updateDraft(connection, id, draft);
            return null;
        });
    }

    /**
     * Family actions: feedback, accept. Manager actions: send, revise, confirm.
     * Returns the plan to show next, which is the new version after "revise".
     */
    public int transition(Account actor, int id, String action, String feedback, CarePlanDraft draft) throws SQLException {
        return transaction(connection -> {
            if (actor.role() == Role.MANAGER && "revise".equals(action)) {
                int owner = (Integer) required(care.findPlan(connection, id)).get("resident");
                required(care.lockActiveResident(connection, owner));
            }
            var plan = required(care.lockPlan(connection, id));
            String state = (String) plan.get("status");
            int resident = (Integer) plan.get("resident");
            if (!care.isActiveResident(connection, resident)) {
                throw new IllegalStateException("Cư dân đã kết thúc lưu trú.");
            }
            if (actor.role() == Role.FAMILY) {
                var familyPlan = required(care.findFamilyPlan(connection, id, actor.id()));
                boolean additional = "feedback".equals(action);
                if (!additional && !"accept".equals(action)) {
                    throw new SecurityException();
                }
                String combinedFeedback = feedback;
                if (additional && "REVISION_REQUIRED".equals(state)) {
                    String previous = (String) familyPlan.get("feedback");
                    if (previous != null && !previous.isBlank()) {
                        combinedFeedback = previous + "\n\n" + feedback;
                    }
                } else {
                    requireState(state, "WAITING_FEEDBACK");
                }
                care.recordFamilyResponse(connection, id, additional ? "REVISION_REQUIRED" : "FAMILY_ACCEPTED",
                        additional, combinedFeedback, actor.id());
            } else if (actor.role() == Role.MANAGER) {
                switch (action) {
                    case "send" -> {
                        requireState(state, "DRAFT");
                        notifyFamily(connection, resident, id);
                        care.setPlanStatus(connection, id, "WAITING_FEEDBACK");
                    }
                    case "revise" -> {
                        requireState(state, "REVISION_REQUIRED");
                        if ((!draft.starts().equals(dateValue(plan.get("starts")))
                                && draft.starts().isBefore(LocalDate.now(CenterTime.ZONE)))
                                || draft.ends().isBefore(LocalDate.now(CenterTime.ZONE))) {
                            throw new IllegalArgumentException(Message.PLAN_DATES_PAST);
                        }
                        validatePlanPeriod(connection, resident, id, draft);
                        care.setPlanStatus(connection, id, "SUPERSEDED");
                        int revised = care.insertPlan(connection, actor.id(), resident, id, draft, "WAITING_FEEDBACK");
                        notifyFamily(connection, resident, revised);
                        return revised;
                    }
                    case "confirm" -> {
                        requireState(state, "FAMILY_ACCEPTED");
                        care.confirmPlan(connection, id, actor.id());
                    }
                    default -> throw new SecurityException();
                }
            } else {
                throw new SecurityException();
            }
            return id;
        });
    }

    private void notifyFamily(Connection connection, int resident, int plan) throws SQLException {
        int notified = care.notifyVerifiedFamily(connection, resident, Message.NOTICE_PLAN_FEEDBACK,
                Message.NOTICE_PLAN_FEEDBACK_BODY.formatted(plan));
        check(notified > 0 ? 1 : 0, Message.PLAN_NO_FAMILY);
    }

    public int deleteDraft(int id) throws SQLException {
        return transaction(connection -> {
            var plan = required(care.lockPlan(connection, id));
            requireState((String) plan.get("status"), "DRAFT");
            care.deleteDraft(connection, id);
            return (Integer) plan.get("resident");
        });
    }

    // ---- Daily task reports and resident diary ----

    /** Loads a task-processing page for the Staff member assigned to the task. */
    public Map<String, Object> staffTask(Account staff, int taskId) throws SQLException {
        requireCareWorker(staff);
        try (var connection = Database.connect()) {
            return required(care.staffTask(connection, taskId, staff.id()));
        }
    }

    /** Starts an assigned task after its scheduled time. */
    public void startTask(Account staff, int taskId) throws SQLException {
        requireCareWorker(staff);
        transaction(connection -> {
            var task = required(care.lockTask(connection, taskId, staff.id()));
            LocalDateTime now = LocalDateTime.now(CenterTime.ZONE).withSecond(0).withNano(0);
            if (!"PENDING".equals(task.get("status")) || task.get("reportedAt") != null
                    || dateTimeValue(task.get("scheduled")).isAfter(now)) {
                throw new IllegalStateException(Message.TASK_START_INVALID);
            }
            if ("MEDICATION".equals(task.get("category")) && !"Nurse".equalsIgnoreCase(staff.position())) {
                throw new SecurityException();
            }
            check(care.startTask(connection, taskId, staff.id()), Message.TASK_START_INVALID);
            return null;
        });
    }

    /** Saves a task report independently from the resident's daily diary. */
    public void reportTask(Account staff, int taskId, String outcome, LocalDateTime actualTime,
                           String result, String notes, boolean incident) throws SQLException {
        requireCareWorker(staff);
        validateReport(outcome, actualTime, result);
        transaction(connection -> {
            var task = required(care.lockTask(connection, taskId, staff.id()));
            if (!"IN_PROGRESS".equals(task.get("status")) || task.get("reportedAt") != null) {
                throw new IllegalStateException(Message.TASK_ALREADY_REPORTED);
            }
            if ("MEDICATION".equals(task.get("category")) && !"Nurse".equalsIgnoreCase(staff.position())) {
                throw new SecurityException();
            }
            validatePerformedTime(task, actualTime);
            check(care.submitTaskReport(connection, taskId, staff.id(), outcome, actualTime,
                    result, notes, incident), Message.TASK_ALREADY_REPORTED);
            LocalDate day = dateValue(task.get("scheduled"));
            int resident = (Integer) task.get("resident");
            care.ensureDiaryDraft(connection, resident, day);
            submitGeneratedDiaryIfReady(connection, resident, day, "DRAFT");
            if (!"COMPLETED".equals(outcome)) {
                String status = switch (outcome) {
                    case "NOT_COMPLETED" -> "chưa hoàn thành";
                    case "DEFERRED" -> "đề nghị chuyển sang ca sau";
                    case "CANCELLED" -> "được cư dân từ chối hoặc hủy";
                    default -> "cần được xem xét";
                };
                care.notifyCareManagers(connection, "Cập nhật công việc chăm sóc",
                        staff.fullName() + " báo công việc " + task.get("title") + " của "
                                + task.get("elderly") + " " + status + ": " + result);
            }
            return null;
        });
    }

    /** A returned diary is corrected at the source task report, never by typing diary text. */
    public void reviseTaskReport(Account staff, int taskId, int diaryId, String outcome, LocalDateTime actualTime,
                                 String result, String notes, boolean incident) throws SQLException {
        requireCareWorker(staff);
        validateReport(outcome, actualTime, result);
        transaction(connection -> {
            var task = required(care.lockTask(connection, taskId, staff.id()));
            if (task.get("reportedAt") == null || !"REVISION_REQUIRED".equals(task.get("diaryStatus"))) {
                throw new IllegalStateException(Message.DIARY_WRONG_STEP);
            }
            if ("MEDICATION".equals(task.get("category")) && !"Nurse".equalsIgnoreCase(staff.position())) {
                throw new SecurityException();
            }
            validatePerformedTime(task, actualTime);
            check(care.reviseTaskReport(connection, taskId, staff.id(), diaryId, outcome, actualTime,
                    result, notes, incident), Message.DIARY_WRONG_STEP);
            return null;
        });
    }

    /** Sends one manual completion reminder for an unreported task to its assigned Staff member. */
    public void remindTask(Account manager, int taskId) throws SQLException {
        if (manager.role() != Role.MANAGER) {
            throw new SecurityException();
        }
        transaction(connection -> {
            var task = care.markManagerTaskReminderSent(connection, taskId);
            if (task.isEmpty()) {
                throw new IllegalStateException(Message.TASK_REMINDER_UNAVAILABLE);
            }
            care.notifyEmployee(connection, (Integer) task.get("employee"), Message.NOTICE_TASK_REMINDER,
                    "Quản lý nhắc bạn hoàn thành công việc '" + task.get("title")
                            + "'. Vui lòng thực hiện theo lịch và gửi báo cáo sau khi xử lý.");
            return null;
        });
    }

    /** Staff resubmits a diary regenerated from corrected task reports. */
    public void resubmitGeneratedDiary(Account staff, int diaryId) throws SQLException {
        requireCareWorker(staff);
        transaction(connection -> {
            var diary = required(care.lockDailyDiary(connection, diaryId));
            String status = (String) diary.get("status");
            if (!"REVISION_REQUIRED".equals(status)) {
                throw new IllegalStateException(Message.DIARY_WRONG_STEP);
            }
            if (!care.staffHasTaskForDiary(connection, diaryId, staff.id())) {
                throw new SecurityException();
            }
            if (!care.diaryTasksReported(connection, diaryId)) {
                throw new IllegalStateException(Message.DIARY_TASKS_PENDING);
            }
            if (!care.diaryTaskReportUpdatedSinceRevision(connection, diaryId)) {
                throw new IllegalStateException(Message.DIARY_REVISION_NOT_UPDATED);
            }
            var taskRows = diaryTaskRows(connection, diaryId);
            var summary = generatedDiarySummary(taskRows);
            check(care.submitGeneratedDailyDiary(connection, diaryId, status, summary, diaryTaskSummary(taskRows)),
                    Message.DIARY_WRONG_STEP);
            care.notifyDiaryManagers(connection, Message.NOTICE_DAILY_DIARY_REVIEW,
                    "Nhật ký sinh hoạt ngày " + diary.get("diaryDate")
                            + " đã được tạo lại từ báo cáo task và gửi duyệt.");
            return null;
        });
    }

    private void submitGeneratedDiaryIfReady(Connection connection, int resident, LocalDate day, String expectedStatus)
            throws SQLException {
        var diary = care.lockDiaryForDate(connection, resident, day);
        if (diary.isEmpty() || !expectedStatus.equals(diary.get("status"))
                || !care.diaryTasksReported(connection, (Integer) diary.get("id"))) {
            return;
        }
        int diaryId = (Integer) diary.get("id");
        var taskRows = diaryTaskRows(connection, diaryId);
        if (taskRows.isEmpty()) return;
        var summary = generatedDiarySummary(taskRows);
        check(care.submitGeneratedDailyDiary(connection, diaryId, expectedStatus, summary, diaryTaskSummary(taskRows)),
                Message.DIARY_WRONG_STEP);
        care.notifyDiaryManagers(connection, Message.NOTICE_DAILY_DIARY_REVIEW,
                "Nhật ký ngày " + day + " đã được hệ thống tổng hợp từ các task và gửi Manager duyệt.");
    }

    /** Manager reviews the aggregate, approves it, then publishes the approved daily diary to Family. */
    public void reviewDailyDiary(Account manager, int diaryId, String action, String notes) throws SQLException {
        if (manager.role() != Role.MANAGER) {
            throw new SecurityException();
        }
        if (!List.of("approve", "publish", "return").contains(action)
                || "return".equals(action) && (notes == null || notes.isBlank())) {
            throw new IllegalArgumentException(Message.DIARY_RETURN_NOTE_REQUIRED);
        }
        transaction(connection -> {
            var diary = required(care.lockDailyDiary(connection, diaryId));
            String status = (String) diary.get("status");
            if (!"return".equals(action) && !care.diaryTasksReported(connection, diaryId)) {
                throw new IllegalStateException("Còn công việc chưa báo cáo. Hãy kiểm tra lại trước khi duyệt hoặc gửi nhật ký.");
            }
            switch (action) {
                case "approve" -> {
                    requireDiaryState(status, "PENDING_REVIEW");
                    check(care.approveDailyDiary(connection, diaryId, manager.id()), Message.DIARY_WRONG_STEP);
                }
                case "return" -> {
                    requireDiaryState(status, "PENDING_REVIEW");
                    check(care.returnDailyDiary(connection, diaryId, manager.id(), notes), Message.DIARY_WRONG_STEP);
                    care.notifyDailyDiaryStaff(connection, diaryId, Message.NOTICE_DIARY_RETURNED,
                            "Nhật ký ngày " + diary.get("diaryDate") + " cần bổ sung: " + notes);
                }
                case "publish" -> {
                    requireDiaryState(status, "APPROVED");
                    check(care.publishDailyDiary(connection, diaryId), Message.DIARY_WRONG_STEP);
                    care.notifyDiaryRecipients(connection, (Integer) diary.get("resident"),
                            Message.NOTICE_DIARY_PUBLISHED,
                            "Nhật ký chăm sóc ngày " + diary.get("diaryDate") + " đã được công bố.");
                }
                default -> throw new IllegalArgumentException(Message.DIARY_WRONG_STEP);
            }
            return null;
        });
    }

    /** One reminder per overdue, unreported task. */
    public void sendOverdueTaskReminders() throws SQLException {
        transaction(connection -> {
            for (var task : care.dueTasksForReminder(connection)) {
                int id = (Integer) task.get("id");
                if (care.markReminderSent(connection, id) == 1) {
                    care.notifyEmployee(connection, (Integer) task.get("employee"), Message.NOTICE_TASK_REMINDER,
                            "Công việc '" + task.get("title") + "' của " + task.get("elderly")
                                    + " đã đến hạn nhưng chưa có báo cáo.");
                }
            }
            return null;
        });
    }

    static void validatePerformedTime(Map<String, Object> task, LocalDateTime actualTime) {
        Object start = task.get("startedAt") != null ? task.get("startedAt") : task.get("scheduled");
        if (actualTime.isBefore(dateTimeValue(start).withSecond(0).withNano(0))) {
            throw new IllegalArgumentException("Thời gian thực hiện không được trước lúc bắt đầu công việc.");
        }
        if (actualTime.isAfter(LocalDateTime.now(CenterTime.ZONE))) {
            throw new IllegalArgumentException("Thời gian thực hiện không được ở tương lai.");
        }
    }

    private static void validateReport(String outcome, LocalDateTime actualTime, String result) {
        if (!List.of("COMPLETED", "NOT_COMPLETED", "CANCELLED", "DEFERRED").contains(outcome)
                || actualTime == null
                || result == null || result.isBlank()) {
            throw new IllegalArgumentException(Message.TASK_REPORT_REQUIRED);
        }
    }

    private static List<Map<String, Object>> addDiaryDeadlineState(List<Map<String, Object>> diaries) {
        for (var diary : diaries) {
            diary.put("diaryDeadline", diaryDeadline(diary));
            boolean late = isDiaryLate(diary);
            diary.put("late", late);
            if (late) {
                diary.put("lateLabel", lateDiaryLabel(diary));
            }
        }
        return diaries;
    }

    private static java.sql.Timestamp diaryDeadline(Map<String, Object> diary) {
        return java.sql.Timestamp.valueOf(dateValue(diary.get("diaryDate")).atTime(23, 59));
    }

    /** A late diary remains submittable so the Manager can still receive and review it. */
    private static boolean isDiaryLate(Map<String, Object> diary) {
        LocalDate day = dateValue(diary.get("diaryDate"));
        if (day == null) {
            return false;
        }
        LocalDateTime nextDay = day.plusDays(1).atStartOfDay();
        Object submittedAt = diary.get("submittedAt");
        if (submittedAt != null && !dateTimeValue(submittedAt).isBefore(nextDay)) {
            return true;
        }
        String status = Objects.toString(diary.get("status"), "");
        return ("DRAFT".equals(status) || "REVISION_REQUIRED".equals(status))
                && !LocalDateTime.now(CenterTime.ZONE).isBefore(nextDay);
    }

    private static String lateDiaryLabel(Map<String, Object> diary) {
        return switch (Objects.toString(diary.get("status"), "")) {
            case "DRAFT" -> "Quá hạn nộp";
            case "REVISION_REQUIRED" -> "Quá hạn bổ sung";
            default -> "Đã nộp trễ";
        };
    }

    private static void requireCareWorker(Account account) {
        if (!account.isCareWorker()) {
            throw new SecurityException();
        }
    }

    // ---- Staff assignment ----

    public void editTask(int plan, int task, String title, String description) throws SQLException {
        changeTask(plan, task, title, description);
    }

    public void cancelTask(int plan, int task) throws SQLException {
        changeTask(plan, task, null, null);
    }

    private void changeTask(int plan, int task, String title, String description) throws SQLException {
        transaction(connection -> {
            var current = required(care.lockPlan(connection, plan));
            requireState((String) current.get("status"), "ACTIVE");
            var assignment = care.lockPendingTask(connection, plan, task);
            if (assignment.isEmpty()) {
                throw new IllegalStateException("Công việc đã được xử lý hoặc không thuộc kế hoạch này.");
            }
            boolean cancel = title == null;
            if (cancel) {
                care.cancelTask(connection, plan, task);
                submitGeneratedDiaryIfReady(connection, (Integer) current.get("resident"),
                        dateValue(assignment.get("scheduled")), "DRAFT");
            } else {
                care.updateTask(connection, plan, task, title, description);
            }
            if (assignment.get("employee") instanceof Integer employee) {
                care.notifyEmployee(connection, employee,
                        cancel ? "Hủy công việc chăm sóc" : "Cập nhật công việc chăm sóc",
                        cancel ? (String) assignment.get("title") : title);
            }
            return null;
        });
    }

    /**
     * Assigns a task of a confirmed plan to a caregiver (DAILY_CARE) or nurse (NURSING).
     * Checks the plan period, the resident's stay, the employee's position, overlapping shifts and tasks.
     */
    public void assign(Account manager, int id, CareTaskAssignment task) throws SQLException {
        saveAssignment(manager, id, 0, task);
    }

    public void reassign(Account manager, int plan, int task, int employee, String shift, LocalDateTime at)
            throws SQLException {
        saveAssignment(manager, plan, task, new CareTaskAssignment(employee, null, null, null, null, shift, at));
    }

    private void saveAssignment(Account manager, int id, int taskId, CareTaskAssignment requested) throws SQLException {
        transaction(connection -> {
            var plan = required(care.lockPlan(connection, id));
            if (!List.of("CONFIRMED", "ACTIVE").contains(plan.get("status"))) {
                throw new IllegalStateException(Message.PLAN_NOT_CONFIRMED);
            }
            var previous = taskId == 0 ? Map.<String, Object>of() : care.lockPendingTask(connection, id, taskId);
            if (taskId != 0 && previous.isEmpty()) {
                throw new IllegalStateException("Chỉ có thể điều phối công việc đang chờ của kế hoạch này.");
            }
            var task = taskId == 0 ? requested : new CareTaskAssignment(requested.employee(),
                    (String) previous.get("title"), (String) previous.get("type"), (String) previous.get("category"),
                    (String) previous.get("description"), requested.shift(), requested.at());
            if (!Constants.TASK_TYPES.contains(task.type())) {
                throw new IllegalArgumentException(Message.TASK_TYPE_INVALID);
            }
            if (!Constants.CARE_CATEGORIES.contains(task.category())) {
                throw new IllegalArgumentException(Message.TASK_CATEGORY_INVALID);
            }
            if ("MEDICATION".equals(task.category()) && !"NURSING".equals(task.type())) {
                throw new IllegalArgumentException(Message.MEDICATION_NEEDS_NURSE);
            }
            LocalDate day = task.at().toLocalDate();
            if (day.isBefore(dateValue(plan.get("starts")))
                    || plan.get("ends") != null && day.isAfter(dateValue(plan.get("ends")))
                    || task.at().isBefore(LocalDateTime.now(CenterTime.ZONE).withSecond(0).withNano(0))) {
                throw new IllegalArgumentException(Message.TASK_OUTSIDE_PLAN);
            }
            var resident = care.residentFloorOn(connection, plan.get("resident"), day);
            if (resident.isEmpty()) {
                throw new IllegalStateException(Message.RESIDENT_NOT_STAYING);
            }
            int residentId = (Integer) plan.get("resident");
            var diary = care.lockDiaryForDate(connection, residentId, day);
            if (diary.isEmpty()) {
                care.ensureDiaryDraft(connection, residentId, day);
            } else if ("PENDING_REVIEW".equals(diary.get("status"))) {
                check(care.reopenPendingDiary(connection, (Integer) diary.get("id")), Message.DIARY_WRONG_STEP);
            } else if (List.of("APPROVED", "PUBLISHED").contains(diary.get("status"))) {
                throw new IllegalStateException("Nhật ký ngày này đã duyệt hoặc công bố. Không thể thêm công việc vào ngày đã chốt.");
            }
            String position = "NURSING".equals(task.type()) ? "Nurse" : "Caregiver";
            if (!care.lockStaffWithPosition(connection, task.employee(), position)) {
                throw new IllegalStateException(Message.EMPLOYEE_UNAVAILABLE);
            }
            int shift = assignShift(connection, manager.id(), task, (Integer) resident.get("floor"));
            if (care.hasTaskAt(connection, task.employee(), task.at(), taskId)) {
                throw new IllegalStateException(Message.EMPLOYEE_BUSY);
            }
            if (taskId == 0) {
                care.insertTask(connection, id, task, shift);
                care.setPlanStatus(connection, id, "ACTIVE");
                care.notifyEmployee(connection, task.employee(), Message.NOTICE_NEW_TASK, task.title());
            } else {
                check(care.moveTask(connection, id, taskId, task, shift), "Công việc vừa thay đổi. Vui lòng tải lại.");
                LocalDate original = dateValue(previous.get("scheduled"));
                if (!original.equals(day)) {
                    submitGeneratedDiaryIfReady(connection, residentId, original, "DRAFT");
                }
                if (previous.get("employee") instanceof Integer oldEmployee && oldEmployee != task.employee()) {
                    care.notifyEmployee(connection, oldEmployee, "Công việc đã chuyển cho nhân viên khác", task.title());
                }
                care.notifyEmployee(connection, task.employee(), "Đã cập nhật phân công chăm sóc",
                        task.title() + " · " + task.at().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")));
            }
            return null;
        });
    }

    /**
     * Finds or creates the shift that contains the task time (see {@link #SHIFT_STARTS}).
     * Previously stored shifts may still cross midnight.
     */
    private int assignShift(Connection connection, int manager, CareTaskAssignment task, int floor) throws SQLException {
        LocalTime starts = SHIFT_STARTS.get(task.shift());
        if (starts == null) {
            throw new IllegalArgumentException(Message.SHIFT_INVALID);
        }
        LocalTime ends = SHIFT_ENDS.get(task.shift());
        LocalDate workDate = task.at().toLocalDate();
        LocalDateTime from = workDate.atTime(starts);
        LocalDateTime until = workDate.atTime(ends);
        if (task.at().isBefore(from) || !task.at().isBefore(until)) {
            throw new IllegalArgumentException(Message.TASK_OUTSIDE_SHIFT);
        }
        var shifts = care.shiftsBetween(connection, task.employee(), workDate.minusDays(1), workDate.plusDays(1));
        Integer existing = null;
        Duration scheduledDuration = Duration.ZERO;
        for (var shift : shifts) {
            LocalDate day = dateValue(shift.get("day"));
            LocalTime start = LocalTime.parse(shift.get("starts").toString());
            LocalTime end = LocalTime.parse(shift.get("ends").toString());
            LocalDateTime a = day.atTime(start);
            LocalDateTime b = (end.isAfter(start) ? day : day.plusDays(1)).atTime(end);
            boolean sameDay = workDate.equals(day);
            if (sameDay && !"CANCELLED".equals(shift.get("status"))) {
                scheduledDuration = scheduledDuration.plus(Duration.between(a, b));
            }
            boolean sameKey = sameDay && task.shift().equals(shift.get("name"));
            if (sameKey && "SCHEDULED".equals(shift.get("status")) && a.equals(from) && b.equals(until)
                    && Integer.valueOf(floor).equals(shift.get("floor"))) {
                existing = (Integer) shift.get("id");
            } else if (sameKey || !"CANCELLED".equals(shift.get("status")) && a.isBefore(until) && from.isBefore(b)) {
                throw new IllegalStateException(Message.SHIFT_CONFLICT);
            }
        }
        if (existing != null) {
            return existing;
        }
        if (scheduledDuration.plus(Duration.between(from, until)).compareTo(Duration.ofHours(SHIFT_HOURS)) > 0) {
            throw new IllegalStateException(Message.SHIFT_DAILY_LIMIT);
        }
        return care.insertShift(connection, task.employee(), task.shift(), starts, ends, floor, manager, workDate);
    }

    // ---- Helpers ----

    private static LocalDate dateValue(Object date) {
        if (date == null) {
            return null;
        }
        if (date instanceof java.sql.Date sqlDate) {
            return sqlDate.toLocalDate();
        }
        if (date instanceof LocalDate localDate) {
            return localDate;
        }
        if (date instanceof java.sql.Timestamp timestamp) {
            return timestamp.toLocalDateTime().toLocalDate();
        }
        if (date instanceof LocalDateTime dateTime) {
            return dateTime.toLocalDate();
        }
        String value = date.toString();
        return LocalDate.parse(value.length() > 10 ? value.substring(0, 10) : value);
    }

    private static LocalDateTime dateTimeValue(Object dateTime) {
        if (dateTime instanceof java.sql.Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        if (dateTime instanceof LocalDateTime value) {
            return value;
        }
        return LocalDateTime.parse(dateTime.toString().replace(' ', 'T'));
    }

    private static void requireDiaryState(String actual, String expected) {
        if (!expected.equals(actual)) {
            throw new IllegalStateException(Message.DIARY_WRONG_STEP);
        }
    }

    private static void requireState(String actual, String expected) {
        if (!expected.equals(actual)) {
            throw new IllegalStateException(Message.PLAN_WRONG_STEP);
        }
    }

    private static void check(int count, String message) {
        if (count != 1) {
            throw new IllegalStateException(message);
        }
    }

    private static Map<String, Object> required(Map<String, Object> row) {
        if (row.isEmpty()) {
            throw new NoSuchElementException();
        }
        return row;
    }

    public static String shiftAt(LocalTime time) {
        for (var shift : SHIFT_STARTS.entrySet()) {
            if (!time.isBefore(shift.getValue()) && time.isBefore(SHIFT_ENDS.get(shift.getKey()))) {
                return shift.getKey();
            }
        }
        throw new IllegalArgumentException("Giờ thực hiện nằm ngoài ca làm việc. Hãy chọn giờ khác.");
    }

    private static Map<String, LocalTime> shiftStarts() {
        var starts = new LinkedHashMap<String, LocalTime>();
        starts.put("Morning", LocalTime.of(7, 0));
        starts.put("Afternoon", LocalTime.of(13, 30));
        starts.put("Night", LocalTime.of(19, 0));
        return Collections.unmodifiableMap(starts);
    }
}

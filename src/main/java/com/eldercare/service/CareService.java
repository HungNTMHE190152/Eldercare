package com.eldercare.service;

import com.eldercare.constants.CenterTime;
import com.eldercare.constants.Message;
import com.eldercare.dto.CarePlanDraft;
import com.eldercare.dto.CareTaskAssignment;
import com.eldercare.model.Account;
import com.eldercare.model.Role;
import com.eldercare.repository.CareRepository;
import com.eldercare.utils.Database;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

import static com.eldercare.utils.Jdbc.transaction;

/**
 * Care planning after check-in.
 *
 * <pre>
 * Doctor recommends -> Manager creates DRAFT --send--> WAITING_FEEDBACK
 *   family: feedback --> REVISION_REQUIRED --revise--> new version WAITING_FEEDBACK
 *   family: accept   --> FAMILY_ACCEPTED --confirm--> CONFIRMED --first task assigned--> ACTIVE
 * </pre>
 */
public final class CareService {
    private final CareRepository care = new CareRepository();

    // ---- Reading ----

    /** Start page data for each role. */
    public Map<String, Object> list(Account account) throws SQLException {
        try (var connection = Database.connect()) {
            return switch (account.role()) {
                case MANAGER -> Map.of("plans", care.allPlans(connection), "residents", care.activeResidents(connection));
                case FAMILY -> Map.of("plans", care.familyPlans(connection, account.id()));
                case DOCTOR -> Map.of("exams", care.doctorExams(connection, account.id()));
                case STAFF -> Map.of("tasks", care.staffTasks(connection, account.id()));
                default -> throw new SecurityException();
            };
        }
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

    /** Examination page for a doctor. */
    public Map<String, Object> exam(Account doctor, int id) throws SQLException {
        try (var connection = Database.connect()) {
            var exam = required(care.findExam(connection, id, doctor.id()));
            return Map.of("exam", exam, "health", care.health(connection, (Integer) exam.get("resident")));
        }
    }

    private Map<String, Object> resident(Connection connection, int id) throws SQLException {
        var resident = required(care.residentSummary(connection, id));
        return new LinkedHashMap<>(Map.of("resident", resident, "health", care.health(connection, id),
                "recommendation", care.latestRecommendation(connection, id),
                "services", care.admissionServices(connection, resident.get("admission"))));
    }

    // ---- Doctor ----

    /** Saves findings and the care recommendation, completing the examination. */
    public void recommend(Account doctor, int exam, String findings, String recommendation) throws SQLException {
        try (var connection = Database.connect()) {
            check(care.completeExam(connection, exam, doctor.id(), findings, recommendation), Message.EXAM_TAKEN);
        }
    }

    // ---- Plans ----

    /**
     * Creates a DRAFT plan. The period must fall inside an active stay, a doctor must have recommended care,
     * and no other plan in use may overlap it.
     */
    public int create(Account manager, int resident, CarePlanDraft draft) throws SQLException {
        return transaction(connection -> {
            required(care.lockActiveResident(connection, resident));
            if (!care.stayCovers(connection, resident, draft.starts(), draft.ends())) {
                throw new IllegalStateException(Message.PLAN_OUTSIDE_STAY);
            }
            if (!care.hasRecommendation(connection, resident)) {
                throw new IllegalStateException(Message.PLAN_NEEDS_RECOMMENDATION);
            }
            if (care.hasOverlappingPlan(connection, resident, draft.starts(), draft.ends())) {
                throw new IllegalStateException(Message.PLAN_OVERLAPS);
            }
            return care.insertPlan(connection, manager.id(), resident, null, draft, "DRAFT");
        });
    }

    /**
     * Family actions: feedback, accept. Manager actions: send, revise, confirm.
     * Returns the plan to show next, which is the new version after "revise".
     */
    public int transition(Account actor, int id, String action, String feedback, CarePlanDraft draft) throws SQLException {
        return transaction(connection -> {
            var plan = required(care.lockPlan(connection, id));
            String state = (String) plan.get("status");
            int resident = (Integer) plan.get("resident");
            if (actor.role() == Role.FAMILY) {
                required(care.findFamilyPlan(connection, id, actor.id()));
                requireState(state, "WAITING_FEEDBACK");
                boolean additional = "feedback".equals(action);
                if (!additional && !"accept".equals(action)) {
                    throw new SecurityException();
                }
                care.recordFamilyResponse(connection, id, additional ? "REVISION_REQUIRED" : "FAMILY_ACCEPTED",
                        additional, feedback, actor.id());
            } else if (actor.role() == Role.MANAGER) {
                switch (action) {
                    case "send" -> {
                        requireState(state, "DRAFT");
                        notifyFamily(connection, resident, id);
                        care.setPlanStatus(connection, id, "WAITING_FEEDBACK");
                    }
                    case "revise" -> {
                        requireState(state, "REVISION_REQUIRED");
                        care.setPlanStatus(connection, id, "SUPERSEDED");
                        int revised = care.insertPlan(connection, actor.id(), resident, id,
                                new CarePlanDraft(draft.title(), draft.description(),
                                        dateValue(plan.get("starts")), dateValue(plan.get("ends"))), "WAITING_FEEDBACK");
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

    // ---- Staff assignment ----

    /**
     * Assigns a task of a confirmed plan to a caregiver (DAILY_CARE) or nurse (NURSING).
     * Checks the plan period, the resident's stay, the employee's position, overlapping shifts and tasks.
     */
    public void assign(Account manager, int id, CareTaskAssignment task) throws SQLException {
        transaction(connection -> {
            var plan = required(care.lockPlan(connection, id));
            if (!List.of("CONFIRMED", "ACTIVE").contains(plan.get("status"))) {
                throw new IllegalStateException(Message.PLAN_NOT_CONFIRMED);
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
            String position = "NURSING".equals(task.type()) ? "Nurse" : "Caregiver";
            if (!care.lockStaffWithPosition(connection, task.employee(), position)) {
                throw new IllegalStateException(Message.EMPLOYEE_UNAVAILABLE);
            }
            int shift = assignShift(connection, manager.id(), task, (Integer) resident.get("floor"));
            if (care.hasTaskAt(connection, task.employee(), task.at())) {
                throw new IllegalStateException(Message.EMPLOYEE_BUSY);
            }
            care.insertTask(connection, id, task, shift);
            care.setPlanStatus(connection, id, "ACTIVE");
            care.notifyEmployee(connection, task.employee(), Message.NOTICE_NEW_TASK, task.title());
            return null;
        });
    }

    /**
     * Finds or creates the 8-hour shift that contains the task time.
     * Morning 06:00, Afternoon 14:00, Night 22:00. Night work after midnight belongs to the previous day's shift.
     */
    private int assignShift(Connection connection, int manager, CareTaskAssignment task, int floor) throws SQLException {
        LocalTime starts = switch (task.shift()) {
            case "Morning" -> LocalTime.of(6, 0);
            case "Afternoon" -> LocalTime.of(14, 0);
            case "Night" -> LocalTime.of(22, 0);
            default -> throw new IllegalArgumentException(Message.SHIFT_INVALID);
        };
        LocalTime ends = starts.plusHours(8);
        LocalDate workDate = task.at().toLocalDate();
        if ("Night".equals(task.shift()) && task.at().toLocalTime().isBefore(ends)) {
            workDate = workDate.minusDays(1);
        }
        LocalDateTime from = workDate.atTime(starts);
        LocalDateTime until = from.plusHours(8);
        if (task.at().isBefore(from) || !task.at().isBefore(until)) {
            throw new IllegalArgumentException(Message.TASK_OUTSIDE_SHIFT);
        }
        var shifts = care.shiftsBetween(connection, task.employee(), workDate.minusDays(1), workDate.plusDays(1));
        Integer existing = null;
        for (var shift : shifts) {
            LocalDate day = dateValue(shift.get("day"));
            LocalTime start = LocalTime.parse(shift.get("starts").toString());
            LocalTime end = LocalTime.parse(shift.get("ends").toString());
            LocalDateTime a = day.atTime(start);
            LocalDateTime b = (end.isAfter(start) ? day : day.plusDays(1)).atTime(end);
            boolean sameKey = workDate.equals(day) && task.shift().equals(shift.get("name"));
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
        return care.insertShift(connection, task.employee(), task.shift(), starts, ends, floor, manager, workDate);
    }

    // ---- Helpers ----

    private static LocalDate dateValue(Object date) {
        return date == null ? null : LocalDate.parse(date.toString());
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
}

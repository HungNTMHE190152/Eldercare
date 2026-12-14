package com.eldercare.service;

import com.eldercare.constants.CenterTime;
import com.eldercare.constants.Message;
import com.eldercare.model.Account;
import com.eldercare.model.Role;
import com.eldercare.repository.ExamRepository;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;

import static com.eldercare.utils.Jdbc.transaction;

/**
 * Health examination scheduling. The manager creates initial and periodic exams and assigns a doctor.
 *
 * <pre>
 * Check-in -> System notifies managers -> Manager creates INITIAL (within 1 day of check-in)
 * SCHEDULED --doctor records result--> COMPLETED
 * SCHEDULED --day passes--> MISSED (manager and doctor notified, manager books a make-up exam)
 * SCHEDULED --manager cancels--> CANCELLED
 * Next due date = date of the last COMPLETED exam + cycle, or the missed date when an exam was MISSED after it
 * (a make-up exam is due at once). Managers are reminded 3 days before.
 * Exams are booked in working hours 07:00-17:00.
 * </pre>
 */
public final class ExamService {
    public static final int REMIND_DAYS = 3;
    /** The first exam must be booked within this many days after check-in. */
    public static final int INITIAL_EXAM_DAYS = 1;
    public static final LocalTime OPEN = LocalTime.of(7, 0);
    public static final LocalTime CLOSE = LocalTime.of(17, 0);
    /** One exam takes this long, so a doctor's exams must start at least this far apart. */
    public static final int EXAM_MINUTES = 30;
    /** Order of the manager's list: the most urgent first. */
    private static final List<String> URGENCY = List.of("OVERDUE", "DUE_SOON", "NOT_DUE", "SCHEDULED");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final Map<String, String> TYPES = Map.of(
            "INITIAL", "Khám ban đầu", "PERIODIC", "Khám định kỳ", "ADDITIONAL", "Khám bổ sung");

    private final ExamRepository exams = new ExamRepository();

    /** Manager's schedule page: residents with due dates, doctors, pending and recent exams. */
    public Map<String, Object> board() throws SQLException {
        return transaction(connection -> {
            sweep(connection);
            String cycle = exams.cycle(connection);
            LocalDate today = LocalDate.now(CenterTime.ZONE);
            var residents = exams.residents(connection);
            var counts = new LinkedHashMap<String, Integer>();
            for (var resident : residents) {
                LocalDate due = due(resident, cycle);
                resident.put("dueType", isInitialDone(resident) ? "PERIODIC" : "INITIAL");
                resident.put("due", due.format(DAY));
                resident.put("state", resident.get("examAt") != null ? "SCHEDULED"
                        : due.isBefore(today) ? "OVERDUE"
                        : !due.isAfter(today.plusDays(REMIND_DAYS)) ? "DUE_SOON" : "NOT_DUE");
                counts.merge((String) resident.get("state"), 1, Integer::sum);
            }
            residents.sort(Comparator.comparingInt((Map<String, Object> r) -> URGENCY.indexOf(r.get("state")))
                    .thenComparing(r -> LocalDate.parse((String) r.get("due"), DAY)));
            // Today's exams past their time are not MISSED until midnight; flag them so the manager can follow up.
            var scheduled = exams.scheduled(connection);
            scheduled.forEach(exam -> exam.put("late", toLocal(exam.get("scheduled")).isBefore(now())));
            var data = new LinkedHashMap<String, Object>();
            data.put("cycle", cycle);
            data.put("residents", residents);
            data.put("counts", counts);
            data.put("doctors", exams.doctors(connection));
            data.put("exams", scheduled);
            data.put("recent", exams.recent(connection));
            data.put("now", now().toString());
            return data;
        });
    }

    /** Runs the time-based steps: marks past exams MISSED and reminds managers of periodic exams coming due. */
    public void sweep() throws SQLException {
        transaction(connection -> {
            sweep(connection);
            return null;
        });
    }

    public int create(Account manager, int resident, String type, LocalDateTime at, int doctor) throws SQLException {
        requireManager(manager);
        if (!"INITIAL".equals(type) && !"PERIODIC".equals(type)) {
            throw new IllegalArgumentException(Message.EXAM_TYPE_INVALID);
        }
        return transaction(connection -> {
            sweep(connection);
            var stay = stay(connection, resident);
            boolean initialDone = exams.hasInitial(connection, resident, "COMPLETED");
            if ("INITIAL".equals(type) && initialDone) {
                throw new IllegalStateException(Message.EXAM_INITIAL_DONE);
            }
            if ("PERIODIC".equals(type) && !initialDone) {
                throw new IllegalStateException(Message.EXAM_INITIAL_FIRST);
            }
            if (exams.hasPending(connection, resident, 0)) {
                throw new IllegalStateException(Message.EXAM_ALREADY_SCHEDULED);
            }
            checkTime(connection, stay, resident, type, at);
            checkDoctor(connection, doctor, at, 0);
            int id = exams.insertExam(connection, resident, doctor, at, type);
            String body = body(stay.get("name"), type, at);
            exams.notifyUser(connection, doctor, Message.NOTICE_EXAM_NEW, body);
            exams.notifyRole(connection, "Staff", "Nurse", Message.NOTICE_EXAM_NEW, body);
            return id;
        });
    }

    /** Changes the time or doctor of a pending exam. Returns false, changing nothing, when both are unchanged. */
    public boolean reschedule(Account manager, int id, LocalDateTime at, int doctor) throws SQLException {
        requireManager(manager);
        return transaction(connection -> {
            var exam = pending(connection, id);
            if (toLocal(exam.get("scheduled")).equals(at) && Integer.valueOf(doctor).equals(exam.get("doctorId"))) {
                return false;
            }
            int resident = (Integer) exam.get("resident");
            String type = (String) exam.get("type");
            var stay = stay(connection, resident);
            checkTime(connection, stay, resident, type, at);
            checkDoctor(connection, doctor, at, id);
            exams.reschedule(connection, id, at, doctor);
            String body = body(exam.get("elderly"), type, at);
            exams.notifyUser(connection, doctor, Message.NOTICE_EXAM_CHANGED, body);
            Object previous = exam.get("doctorId");
            if (previous != null && !previous.equals(doctor)) {
                exams.notifyUser(connection, (Integer) previous, Message.NOTICE_EXAM_CANCELLED,
                        body(exam.get("elderly"), type, toLocal(exam.get("scheduled"))));
            }
            exams.notifyRole(connection, "Staff", "Nurse", Message.NOTICE_EXAM_CHANGED, body);
            return true;
        });
    }

    /** Cancels a pending exam, for example while the resident is treated in hospital. */
    public void cancel(Account manager, int id) throws SQLException {
        requireManager(manager);
        transaction(connection -> {
            var exam = pending(connection, id);
            exams.cancel(connection, id);
            String body = body(exam.get("elderly"), exam.get("type"), toLocal(exam.get("scheduled")));
            if (exam.get("doctorId") instanceof Integer doctor) {
                exams.notifyUser(connection, doctor, Message.NOTICE_EXAM_CANCELLED, body);
            }
            exams.notifyRole(connection, "Staff", "Nurse", Message.NOTICE_EXAM_CANCELLED, body);
            return null;
        });
    }

    // ---- Rules ----

    private void sweep(Connection connection) throws SQLException {
        LocalDateTime startOfToday = LocalDate.now(CenterTime.ZONE).atStartOfDay();
        for (var missed : exams.markMissed(connection, startOfToday)) {
            String body = Message.NOTICE_EXAM_MISSED_BODY.formatted(missed.get("elderly"),
                    toLocal(missed.get("scheduled")).format(TIME));
            exams.notifyRole(connection, "Manager", "", Message.NOTICE_EXAM_MISSED, body);
            if (missed.get("doctorId") instanceof Integer doctor) {
                exams.notifyUser(connection, doctor, Message.NOTICE_EXAM_MISSED, body);
            }
        }
        String cycle = exams.cycle(connection);
        LocalDate remindUntil = LocalDate.now(CenterTime.ZONE).plusDays(REMIND_DAYS);
        for (var resident : exams.residents(connection)) {
            if (resident.get("examAt") != null || !isInitialDone(resident)) {
                continue;
            }
            LocalDate due = due(resident, cycle);
            if (due.isAfter(remindUntil)) {
                continue;
            }
            String body = Message.NOTICE_EXAM_DUE_BODY.formatted(resident.get("name"), due.format(DAY));
            if (!exams.notified(connection, body)) {
                exams.notifyRole(connection, "Manager", "", Message.NOTICE_EXAM_DUE, body);
            }
        }
    }

    /**
     * The initial exam is due one day after check-in. After it, the next exam is due one cycle after
     * the last completed exam. An exam missed since then makes a make-up exam due on the missed date.
     */
    private static LocalDate due(Map<String, Object> resident, String cycle) {
        if (!isInitialDone(resident)) {
            return toLocal(resident.get("checkedIn")).toLocalDate().plusDays(INITIAL_EXAM_DAYS);
        }
        if (resident.get("missedAt") != null) {
            return toLocal(resident.get("missedAt")).toLocalDate();
        }
        LocalDate last = toLocal(resident.get("lastAt")).toLocalDate();
        return "WEEKLY".equals(cycle) ? last.plusWeeks(1) : last.plusMonths(1);
    }

    /**
     * The time must be in the future, in working hours 07:00-17:00 and inside the stay;
     * a first initial exam must be within 1 day of check-in.
     */
    private void checkTime(Connection connection, Map<String, Object> stay, int resident, String type, LocalDateTime at)
            throws SQLException {
        if (at.isBefore(now())) {
            throw new IllegalArgumentException(Message.EXAM_TIME_PAST);
        }
        if (at.toLocalTime().isBefore(OPEN) || at.toLocalTime().isAfter(CLOSE)) {
            throw new IllegalArgumentException(Message.EXAM_OUTSIDE_HOURS.formatted(OPEN, CLOSE));
        }
        if (at.toLocalDate().isAfter(LocalDate.parse(stay.get("stayEnds").toString()))) {
            throw new IllegalArgumentException(Message.EXAM_AFTER_STAY);
        }
        LocalDate latest = toLocal(stay.get("checkedIn")).toLocalDate().plusDays(INITIAL_EXAM_DAYS);
        if ("INITIAL".equals(type) && at.toLocalDate().isAfter(latest)
                && !exams.hasInitial(connection, resident, "MISSED")) {
            throw new IllegalArgumentException(Message.EXAM_INITIAL_LATE.formatted(INITIAL_EXAM_DAYS));
        }
    }

    private void checkDoctor(Connection connection, int doctor, LocalDateTime at, int exceptExam) throws SQLException {
        if (!exams.lockDoctor(connection, doctor)) {
            throw new IllegalStateException(Message.EXAM_DOCTOR_INVALID);
        }
        if (exams.doctorBusy(connection, doctor, at, EXAM_MINUTES, exceptExam)) {
            throw new IllegalStateException(Message.EXAM_DOCTOR_BUSY.formatted(EXAM_MINUTES));
        }
    }

    private Map<String, Object> stay(Connection connection, int resident) throws SQLException {
        var stay = exams.lockStay(connection, resident);
        if (stay.isEmpty()) {
            throw new IllegalStateException(Message.EXAM_RESIDENT_INVALID);
        }
        return stay;
    }

    private Map<String, Object> pending(Connection connection, int id) throws SQLException {
        var exam = exams.lockExam(connection, id);
        if (exam.isEmpty()) {
            throw new NoSuchElementException();
        }
        if (!"SCHEDULED".equals(exam.get("status"))) {
            throw new IllegalStateException(Message.EXAM_NOT_SCHEDULED);
        }
        return exam;
    }

    // ---- Helpers ----

    private static boolean isInitialDone(Map<String, Object> resident) {
        return Objects.equals(resident.get("initialDone"), 1);
    }

    private static String body(Object elderly, Object type, LocalDateTime at) {
        return Message.NOTICE_EXAM_BODY.formatted(elderly, TYPES.getOrDefault(String.valueOf(type), ""), at.format(TIME));
    }

    private static LocalDateTime toLocal(Object value) {
        return ((Timestamp) value).toLocalDateTime();
    }

    private static LocalDateTime now() {
        return LocalDateTime.now(CenterTime.ZONE).truncatedTo(ChronoUnit.MINUTES);
    }

    private static void requireManager(Account account) {
        if (account.role() != Role.MANAGER) {
            throw new SecurityException();
        }
    }
}

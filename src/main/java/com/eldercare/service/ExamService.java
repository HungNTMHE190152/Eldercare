package com.eldercare.service;

import com.eldercare.constants.CenterTime;
import com.eldercare.constants.Message;
import com.eldercare.model.Account;
import com.eldercare.model.Role;
import com.eldercare.repository.CareRepository;
import com.eldercare.repository.ExamRepository;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Period;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;

import static com.eldercare.utils.Jdbc.transaction;

/**
 * Health examination scheduling. Doctors do not book exams: the manager books the INITIAL exam and picks its doctor,
 * and every exam ends with the doctor booking the next one (FOLLOW_UP) with themself. The manager only books a
 * make-up PERIODIC exam when that chain breaks (an exam was missed or cancelled), and changes or cancels bookings.
 *
 * <pre>
 * Check-in -> System notifies managers -> Manager books INITIAL with a doctor (within 1 day of check-in)
 * SCHEDULED --doctor starts and records result, books the next exam--> COMPLETED
 * SCHEDULED --day passes--> MISSED (manager and doctor notified, the manager books a make-up exam)
 * SCHEDULED --cancelled by the manager--> CANCELLED
 * A nurse or manager can call a doctor now (ADDITIONAL, any hour); it does not change the due date.
 * Next due date = date of the last COMPLETED exam + cycle, or the missed date when an exam was MISSED after it
 * (a make-up exam is due at once). Managers are reminded 3 days before a resident is due without a booking.
 * Exams are booked in working hours 07:00-17:00, outside the 11:30-13:00 lunch break, on any day of the week.
 * </pre>
 */
public final class ExamService {
    public static final int REMIND_DAYS = 3;
    /** The first exam must be booked within this many days after check-in. */
    public static final int INITIAL_EXAM_DAYS = 1;
    public static final LocalTime OPEN = LocalTime.of(7, 0);
    public static final LocalTime CLOSE = LocalTime.of(17, 0);
    public static final LocalTime LUNCH_START = LocalTime.of(11, 30);
    public static final LocalTime LUNCH_END = LocalTime.of(13, 0);
    /** One exam takes this long, so a doctor's exams must start at least this far apart. */
    public static final int EXAM_MINUTES =30;
    /** A started exam counts as in progress for at most this long, in case the doctor never records the result. */
    public static final int STARTED_HOURS = 2;
    /** Bookable start times: every 30 minutes in working hours, skipping exams that would run into lunch. */
    public static final List<LocalTime> SLOTS = slots();
    /** Order of the schedule list: the most urgent first. */
    private static final List<String> URGENCY = List.of("OVERDUE", "DUE_SOON", "NOT_DUE", "SCHEDULED");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("HH:mm");
    /** ADDITIONAL is an urgent exam called now; FOLLOW_UP is booked by the doctor at the end of an exam. */
    public static final Map<String, String> TYPES = Map.of(
            "INITIAL", "Khám ban đầu", "PERIODIC", "Khám định kỳ", "ADDITIONAL", "Khám gấp", "FOLLOW_UP", "Tái khám");

    private final ExamRepository exams = new ExamRepository();
    private final CareRepository care = new CareRepository();
    private final MedicationService medications = new MedicationService();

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
            data.put("doctors", exams.doctors(connection, now(), EXAM_MINUTES, STARTED_HOURS));
            data.put("exams", scheduled);
            data.put("requested", scheduled.stream().filter(exam -> List.of("FOLLOW_UP", "ADDITIONAL").contains(exam.get("type"))).count());
            data.put("recent", exams.recent(connection));
            data.put("now", now().toString());
            return data;
        });
    }

    /**
     * A resident's medical record for a doctor: every exam, newest first, and the full details of the chosen exam
     * (the latest completed one by default) with its readings in the 24 hours before and its prescription.
     */
    public Map<String, Object> record(Account doctor, int resident, Integer selected) throws SQLException {
        if (doctor.role() != Role.DOCTOR) {
            throw new SecurityException();
        }
        return transaction(connection -> {
            var patient = exams.patient(connection, resident);
            if (patient.isEmpty()) {
                throw new NoSuchElementException();
            }
            patient.put("age", Period.between(LocalDate.parse(patient.get("birth").toString()),
                    LocalDate.now(CenterTime.ZONE)).getYears());
            var history = exams.history(connection, resident);
            var data = new LinkedHashMap<String, Object>();
            data.put("patient", patient);
            data.put("history", history);
            Object id = selected != null ? selected : history.stream()
                    .filter(exam -> "COMPLETED".equals(exam.get("status"))).findFirst()
                    .or(() -> history.stream().findFirst()).map(exam -> exam.get("id")).orElse(null);
            if (id instanceof Integer exam) {
                var chosen = exams.record(connection, exam, resident);
                if (chosen.isEmpty()) {
                    throw new NoSuchElementException();
                }
                LocalDateTime at = toLocal(chosen.get("started") != null ? chosen.get("started") : chosen.get("scheduled"));
                var readings = care.healthBetween(connection, resident,
                        at.minusHours(CareService.READINGS_BEFORE_EXAM_HOURS), at);
                readings.forEach(reading -> reading.put("flagLabels", HealthThresholds.labels(reading)));
                data.put("exam", chosen);
                data.put("readings", readings);
                data.put("meds", medications.forExam(connection, exam));
                data.put("prescription", MedicationService.code(exam));
                data.put("medStatuses", MedicationService.STATUSES);
            }
            return data;
        });
    }

    /** Runs the time-based steps: marks past exams MISSED and reminds managers of exams coming due unbooked. */
    public void sweep() throws SQLException {
        transaction(connection -> {
            sweep(connection);
            return null;
        });
    }

    /**
     * The manager books an exam with the chosen doctor: the INITIAL exam until it is done, afterwards a make-up
     * PERIODIC exam for a resident left without a booking.
     */
    public int create(Account actor, int resident, LocalDateTime at, int doctor) throws SQLException {
        requireManager(actor);
        return transaction(connection -> {
            sweep(connection);
            var stay = stay(connection, resident);
            String type = exams.hasInitial(connection, resident, "COMPLETED") ? "PERIODIC" : "INITIAL";
            if (exams.hasPending(connection, resident, 0)) {
                throw new IllegalStateException(Message.EXAM_ALREADY_SCHEDULED);
            }
            checkTime(connection, stay, resident, type, at);
            checkDoctor(connection, doctor, at, 0);
            int id = exams.insertExam(connection, resident, doctor, at, type, null);
            String body = body(stay.get("name"), type, at) + " Người đặt: " + actor.fullName() + ".";
            notifyTeam(connection, Message.NOTICE_EXAM_NEW, body);
            exams.notifyUser(connection, doctor, Message.NOTICE_EXAM_NEW, body);
            return id;
        });
    }

    /** Doctors for the "call a doctor now" dialog, free ones first, with what keeps the others busy. */
    public List<Map<String, Object>> doctors() throws SQLException {
        return transaction(connection -> exams.doctors(connection, now(), EXAM_MINUTES, STARTED_HOURS));
    }

    /**
     * A nurse or manager calls a doctor to examine a resident now, at any hour, for example after abnormal readings.
     * The reason is saved as the symptoms, which the doctor can edit while examining.
     */
    public int callNow(Account actor, int resident, int doctor, String reason) throws SQLException {
        if (actor.role() != Role.MANAGER && !actor.isNurse()) {
            throw new SecurityException();
        }
        return transaction(connection -> {
            var stay = stay(connection, resident);
            if (!exams.lockDoctor(connection, doctor)) {
                throw new IllegalStateException(Message.EXAM_DOCTOR_INVALID);
            }
            if (exams.hasPendingOfType(connection, resident, "ADDITIONAL")) {
                throw new IllegalStateException(Message.EXAM_URGENT_PENDING);
            }
            LocalDateTime at = now();
            // Calling a busy doctor is allowed (they may know the resident best); the alert says what they are busy with.
            String busy = exams.doctors(connection, at, EXAM_MINUTES, STARTED_HOURS).stream()
                    .filter(row -> Integer.valueOf(doctor).equals(row.get("id")) && row.get("busyAt") != null)
                    .map(ExamService::busyNote)
                    .findFirst().orElse("");
            int id = exams.insertExam(connection, resident, doctor, at, "ADDITIONAL", reason);
            String body = Message.NOTICE_EXAM_URGENT_BODY.formatted(stay.get("name"), actor.fullName(), reason) + busy;
            exams.notifyUser(connection, doctor, Message.NOTICE_EXAM_URGENT, body);
            exams.notifyRole(connection, "Manager", "", Message.NOTICE_EXAM_URGENT, body);
            exams.notifyRole(connection, "Staff", "Nurse", Message.NOTICE_EXAM_URGENT, body);
            return id;
        });
    }

    /**
     * The doctor books the next exam (a follow-up) with themself while completing exam {@code source}, inside that
     * exam's transaction, and the follow-up remembers it. The same time rules as a scheduled exam apply.
     * When a next exam is already booked it is moved instead, so the resident never has two (say a doctor sees a
     * resident sooner after an urgent exam). The initial exam is never moved: the manager books it.
     */
    public void bookFollowUp(Connection connection, Account doctor, int resident, int source, LocalDateTime at,
                             String reason) throws SQLException {
        var stay = stay(connection, resident);
        var next = exams.nextExam(connection, resident, source);
        if ("INITIAL".equals(next.get("type"))) {
            throw new IllegalStateException(Message.EXAM_FOLLOW_UP_PENDING);
        }
        checkTime(connection, stay, resident, "FOLLOW_UP", at);
        checkDoctor(connection, doctor.id(), at, next.isEmpty() ? 0 : (Integer) next.get("id"));
        String body = body(stay.get("name"), "FOLLOW_UP", at) + " Người hẹn: " + doctor.fullName() + ". Lý do: " + reason;
        String title = Message.NOTICE_EXAM_NEW;
        if (next.isEmpty()) {
            exams.linkFollowUp(connection, exams.insertExam(connection, resident, doctor.id(), at, "FOLLOW_UP", reason), source);
        } else {
            if (!exams.rebookAsFollowUp(connection, (Integer) next.get("id"), source, at, doctor.id(), reason)) {
                throw new IllegalStateException(Message.EXAM_STARTED);
            }
            title = Message.NOTICE_EXAM_CHANGED;
            if (next.get("doctorId") instanceof Integer previous && previous != doctor.id()) {
                exams.notifyUser(connection, previous, Message.NOTICE_EXAM_CANCELLED,
                        body(stay.get("name"), next.get("type"), toLocal(next.get("scheduled"))));
            }
        }
        exams.notifyRole(connection, "Manager", "", title, body);
        exams.notifyRole(connection, "Staff", "Nurse", title, body);
    }

    /** The resident's next booked exam other than {@code exam}; while there is one, completing {@code exam} books none. */
    public Map<String, Object> nextExam(Connection connection, int resident, int exam) throws SQLException {
        return exams.nextExam(connection, resident, exam);
    }

    /** The suggested date of the next exam: one cycle from today. */
    public LocalDate nextDate(Connection connection) throws SQLException {
        LocalDate today = LocalDate.now(CenterTime.ZONE);
        return "WEEKLY".equals(exams.cycle(connection)) ? today.plusWeeks(1) : today.plusMonths(1);
    }

    /** The manager moves a pending exam (time and doctor). Returns false, changing nothing, when both are unchanged. */
    public boolean reschedule(Account actor, int id, LocalDateTime at, int doctor) throws SQLException {
        return transaction(connection -> {
            var exam = editable(connection, actor, id);
            String type = (String) exam.get("type");
            Integer previous = (Integer) exam.get("doctorId");
            if (toLocal(exam.get("scheduled")).equals(at) && previous != null && doctor == previous) {
                return false;
            }
            int resident = (Integer) exam.get("resident");
            checkTime(connection, stay(connection, resident), resident, type, at);
            checkDoctor(connection, doctor, at, id);
            exams.reschedule(connection, id, at, doctor);
            String body = body(exam.get("elderly"), type, at) + " Người sửa: " + actor.fullName() + ".";
            notifyTeam(connection, Message.NOTICE_EXAM_CHANGED, body);
            exams.notifyUser(connection, doctor, Message.NOTICE_EXAM_CHANGED, body);
            if (previous != null && previous != doctor) {
                exams.notifyUser(connection, previous, Message.NOTICE_EXAM_CANCELLED,
                        body(exam.get("elderly"), type, toLocal(exam.get("scheduled"))));
            }
            return true;
        });
    }

    /** The manager cancels a pending exam, for example while the resident is treated in hospital. */
    public void cancel(Account actor, int id) throws SQLException {
        transaction(connection -> {
            var exam = editable(connection, actor, id);
            exams.cancel(connection, id);
            String body = body(exam.get("elderly"), exam.get("type"), toLocal(exam.get("scheduled")))
                    + " Người hủy: " + actor.fullName() + ".";
            notifyTeam(connection, Message.NOTICE_EXAM_CANCELLED, body);
            if (exam.get("doctorId") instanceof Integer doctor) {
                exams.notifyUser(connection, doctor, Message.NOTICE_EXAM_CANCELLED, body);
            }
            return null;
        });
    }

    /** Managers follow the schedule and nurses measure the readings before each exam, so both hear of every change. */
    private void notifyTeam(Connection connection, String title, String body) throws SQLException {
        exams.notifyRole(connection, "Manager", "", title, body);
        exams.notifyRole(connection, "Staff", "Nurse", title, body);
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
     * enforce the initial deadline while it is still reachable. Overdue residents can book a make-up exam.
     */
    private void checkTime(Connection connection, Map<String, Object> stay, int resident, String type, LocalDateTime at)
            throws SQLException {
        if (at.isBefore(now())) {
            throw new IllegalArgumentException(Message.EXAM_TIME_PAST);
        }
        if (!inHours(at.toLocalTime())) {
            throw new IllegalArgumentException(Message.EXAM_OUTSIDE_HOURS.formatted(OPEN, CLOSE));
        }
        if (overLunch(at.toLocalTime())) {
            throw new IllegalArgumentException(Message.EXAM_LUNCH_BREAK.formatted(LUNCH_START, LUNCH_END));
        }
        // The form only offers SLOTS; a hand-made request with another minute is refused the same way.
        if (!SLOTS.contains(at.toLocalTime())) {
            throw new IllegalArgumentException(Message.EXAM_SLOT_INVALID.formatted(EXAM_MINUTES));
        }
        if (at.toLocalDate().isAfter(LocalDate.parse(stay.get("stayEnds").toString()))) {
            throw new IllegalArgumentException(Message.EXAM_AFTER_STAY);
        }
        if ("INITIAL".equals(type) && outsideInitialWindow(toLocal(stay.get("checkedIn")).toLocalDate(),
                now().toLocalDate(), at.toLocalDate())
                && !exams.hasInitial(connection, resident, "MISSED")) {
            throw new IllegalArgumentException(Message.EXAM_INITIAL_LATE.formatted(INITIAL_EXAM_DAYS));
        }
    }

    static boolean outsideInitialWindow(LocalDate checkIn, LocalDate today, LocalDate requested) {
        LocalDate due = checkIn.plusDays(INITIAL_EXAM_DAYS);
        return !today.isAfter(due) && requested.isAfter(due);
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

    /** A pending exam the manager may change, locked. */
    private Map<String, Object> editable(Connection connection, Account actor, int id) throws SQLException {
        requireManager(actor);
        var exam = exams.lockExam(connection, id);
        if (exam.isEmpty()) {
            throw new NoSuchElementException();
        }
        if (!"SCHEDULED".equals(exam.get("status"))) {
            throw new IllegalStateException(Message.EXAM_NOT_SCHEDULED);
        }
        if (exam.get("started") != null) {
            throw new IllegalStateException(Message.EXAM_STARTED);
        }
        return exam;
    }

    private static String busyNote(Map<String, Object> doctor) {
        String time = toLocal(doctor.get("busyAt")).format(HOUR);
        return switch ((String) doctor.get("busyType")) {
            case "STARTED" -> Message.NOTICE_EXAM_URGENT_EXAMINING.formatted(doctor.get("busyWith"), time);
            case "ADDITIONAL" -> Message.NOTICE_EXAM_URGENT_CALLED.formatted(doctor.get("busyWith"));
            default -> Message.NOTICE_EXAM_URGENT_BOOKED.formatted(doctor.get("busyWith"), time);
        };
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

    /** The whole exam must fit in working hours, so 16:30 is the last slot of the day. */
    private static boolean inHours(LocalTime start) {
        return !start.isBefore(OPEN) && !start.plusMinutes(EXAM_MINUTES).isAfter(CLOSE);
    }

    /** The whole exam must fit before or after lunch, so 11:00 is the last slot before the break. */
    private static boolean overLunch(LocalTime start) {
        return start.isBefore(LUNCH_END) && start.plusMinutes(EXAM_MINUTES).isAfter(LUNCH_START);
    }

    private static List<LocalTime> slots() {
        var slots = new ArrayList<LocalTime>();
        for (LocalTime start = OPEN; inHours(start); start = start.plusMinutes(EXAM_MINUTES)) {
            if (!overLunch(start)) {
                slots.add(start);
            }
        }
        return List.copyOf(slots);
    }

    /** The manager books INITIAL exams, doctors book PERIODIC ones. */
    private static void requireManager(Account account) {
        if (account.role() != Role.MANAGER) {
            throw new SecurityException();
        }
    }
}

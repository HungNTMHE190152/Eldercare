package com.eldercare.service;

import com.eldercare.constants.CenterTime;
import com.eldercare.constants.Message;
import com.eldercare.dto.PrescriptionDraft;
import com.eldercare.model.Account;
import com.eldercare.model.Role;
import com.eldercare.repository.MedicationRepository;
import com.eldercare.utils.Database;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;

import static com.eldercare.utils.Jdbc.transaction;

/**
 * Medication management after an exam.
 *
 * <pre>
 * Doctor prescribes at the exam -> CONFIRMED: the family is told to buy the medicine, nurses to expect it.
 *   The family may ask the doctor a question at any time; the doctor's answer is sent back to them.
 * Nurse receives medicine: checks name, strength, packaging and expiry against the prescription.
 *   rejected -> family notified to replace it
 *   accepted -> stock grows; the first accepted receipt creates the dose schedule -> ACTIVE
 * Nurse records each dose: GIVEN (stock goes down), REFUSED (reason required) or MISSED.
 *   due and not recorded -> the nurses on shift are reminded every 15 minutes (all nurses when no shift is set)
 *   pending 2 hours after its time -> MISSED
 *   3 refusals in a row -> doctor and family notified
 *   less than 3 days of medicine left -> family notified to buy more
 * Last day passed and no dose pending -> COMPLETED. A doctor can stop a prescription at a later exam -> STOPPED.
 * </pre>
 */
public final class MedicationService {
    public static final int MAX_DAYS = 30;
    public static final int MAX_CHRONIC_DAYS = 90;
    public static final int MISSED_AFTER_HOURS = 2;
    public static final int REFUSALS_TO_REPORT = 3;
    public static final int LOW_STOCK_DAYS = 3;
    public static final int MAX_TIMES_PER_DAY = 6;
    /** A dose shows as due this many minutes before its time, and as late this many minutes after. */
    public static final int DOSE_WINDOW_MINUTES = 30;
    /** A dose can be recorded at most this many hours before its time. */
    public static final int EARLY_DOSE_HOURS = 1;
    /** A due dose not recorded yet is reminded again this often, until it is recorded or becomes MISSED. */
    public static final int REMIND_EVERY_MINUTES = 15;
    /** Medicine names suggested in the prescription form, read once from medicines.txt (no table needed). */
    public static final List<String> SUGGESTED_NAMES = readNames("/medicines.txt");

    public static final Map<String, String> ROUTES = labels(
            "ORAL", "Uống", "SUBLINGUAL", "Ngậm dưới lưỡi", "INHALED", "Hít", "EYE", "Nhỏ mắt",
            "TOPICAL", "Bôi ngoài da", "INJECTION", "Tiêm", "OTHER", "Khác");
    public static final List<String> UNITS = List.of("viên", "gói", "ml", "ống", "giọt", "nhát xịt", "miếng dán", "lần");
    public static final Map<String, String> STATUSES = labels(
            "CONFIRMED", "Chờ gia đình mang thuốc", "ACTIVE", "Đang dùng", "COMPLETED", "Đã hết đợt", "STOPPED", "Đã ngưng");
    public static final Map<String, String> DOSE_STATUSES = labels(
            "PENDING", "Chưa cho uống", "GIVEN", "Đã uống", "REFUSED", "Từ chối", "MISSED", "Bỏ lỡ");

    private final MedicationRepository medications = new MedicationRepository();

    // ---- Doctor: prescribing at the exam ----

    /**
     * Saves the prescriptions written at an exam and stops the ones the doctor no longer wants. Every medicine must end by the
     * last day of the stay.
     * Runs inside the exam transaction. Returns one line per new and per stopped medicine, for the family notification.
     */
    public Prescribed prescribe(Connection connection, int exam, int resident, Object allergies, LocalDate stayEnds,
                                  List<PrescriptionDraft> drafts, List<Integer> stops, boolean allergyChecked)
            throws SQLException {
        LocalDate today = LocalDate.now(CenterTime.ZONE);
        var warnings = new ArrayList<String>();
        for (var draft : drafts) {
            check(draft, today);
            if (stayEnds != null && draft.ends().isAfter(stayEnds)) {
                throw new IllegalArgumentException(Message.MED_AFTER_STAY.formatted(draft.name(), stayEnds.format(DAY)));
            }
            String allergy = allergyMatch(allergies, draft.name());
            if (allergy != null) {
                warnings.add(Message.MED_ALLERGY_ITEM.formatted(draft.name(), allergy));
            }
        }
        if (!warnings.isEmpty() && !allergyChecked) {
            throw new IllegalArgumentException(Message.MED_ALLERGY_WARNING.formatted(String.join("; ", warnings)));
        }
        var stopped = new ArrayList<String>();
        for (int prescription : stops) {
            var row = medications.lockPrescription(connection, prescription);
            if (!medications.stop(connection, prescription, resident)) {
                throw new IllegalStateException(Message.MED_STOP_INVALID);
            }
            String name = row.get("name") + (row.get("strength") == null ? "" : " " + row.get("strength"));
            stopped.add(name);
            if ("CONFIRMED".equals(row.get("status")) || "ACTIVE".equals(row.get("status"))) {
                medications.notifyNurses(connection, Message.NOTICE_MED_STOPPED,
                        Message.NOTICE_MED_STOPPED_BODY.formatted(name, row.get("elderly")));
            }
        }
        var lines = new ArrayList<String>();
        for (var draft : drafts) {
            medications.insertPrescription(connection, exam, draft);
            lines.add(line(draft.name(), draft.strength(), draft.dose(), draft.unit(), draft.route(),
                    MedicationRepository.times(timesText(draft.times())), draft.starts(), draft.ends()));
        }
        if (!drafts.isEmpty()) {
            medications.notifyNurses(connection, Message.NOTICE_MED_NEW, Message.NOTICE_MED_NEW_BODY.formatted(
                    medications.residentName(connection, resident), String.join(", ", drafts.stream().map(PrescriptionDraft::name).toList())));
        }
        return new Prescribed(lines, stopped);
    }

    /** What an exam changed: new medicine lines and the names of medicines stopped. */
    public record Prescribed(List<String> added, List<String> stopped) {}

    /** Prescriptions shown on the exam page: those of this exam, and those the resident is still using. */
    public Map<String, Object> examData(Connection connection, int exam, int resident) throws SQLException {
        var data = new LinkedHashMap<String, Object>();
        data.put("examMeds", decorate(medications.forExam(connection, exam)));
        var current = medications.current(connection, resident);
        current.removeIf(row -> Integer.valueOf(exam).equals(row.get("exam")));
        data.put("currentMeds", decorate(current));
        data.put("routes", ROUTES);
        data.put("units", UNITS);
        data.put("medStatuses", STATUSES);
        return data;
    }

    /** Period, times, dose and start date rules of Circular 26/2025/TT-BYT used by the centre. */
    private static void check(PrescriptionDraft draft, LocalDate today) {
        if (!ROUTES.containsKey(draft.route()) || !UNITS.contains(draft.unit())) {
            throw new IllegalArgumentException(Message.MED_FIELD_INVALID.formatted(draft.name()));
        }
        if (draft.times().isEmpty() || draft.times().size() > MAX_TIMES_PER_DAY) {
            throw new IllegalArgumentException(Message.MED_TIMES_INVALID.formatted(draft.name(), MAX_TIMES_PER_DAY));
        }
        if (draft.starts().isBefore(today) || draft.ends().isBefore(draft.starts())) {
            throw new IllegalArgumentException(Message.MED_DATES_INVALID.formatted(draft.name()));
        }
        long days = ChronoUnit.DAYS.between(draft.starts(), draft.ends()) + 1;
        int max = draft.chronic() ? MAX_CHRONIC_DAYS : MAX_DAYS;
        if (days > max) {
            throw new IllegalArgumentException(Message.MED_TOO_LONG.formatted(draft.name(), max));
        }
    }

    /**
     * The allergy entry the medicine name matches, or null. Allergies are free text such as "Penicillin, hải sản";
     * a match is a word of 3 letters or more contained in the medicine name, or the name contained in it,
     * ignoring case and Vietnamese accents.
     */
    public static String allergyMatch(Object allergies, String medicine) {
        if (allergies == null || medicine == null) {
            return null;
        }
        String name = plain(medicine);
        for (String entry : allergies.toString().split("[,;\\n/]")) {
            String allergy = plain(entry);
            if (allergy.length() >= 3 && !NO_ALLERGY.contains(allergy) && (name.contains(allergy) || allergy.contains(name) && name.length() >= 3)) {
                return entry.strip();
            }
        }
        return null;
    }

    /** Words meaning "no known allergy". */
    private static final Set<String> NO_ALLERGY = Set.of("khong", "khong co", "chua ghi nhan", "none", "khong di ung");

    /** True when the allergy text names at least one allergy. */
    public static boolean hasAllergies(Object allergies) {
        if (allergies == null) {
            return false;
        }
        for (String entry : allergies.toString().split("[,;\\n/]")) {
            String allergy = plain(entry);
            if (allergy.length() >= 3 && !NO_ALLERGY.contains(allergy)) {
                return true;
            }
        }
        return false;
    }

    private static String plain(String text) {
        return Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replace('đ', 'd').replaceAll("^\\s*(di ung|dị ứng)\\s*", "").strip();
    }

    // ---- Pages ----

    /** The medication page of each role. Runs the time-based steps first. */
    public Map<String, Object> page(Account account) throws SQLException {
        return transaction(connection -> {
            sweep(connection);
            var data = new LinkedHashMap<String, Object>();
            data.put("medStatuses", STATUSES);
            data.put("doseStatuses", DOSE_STATUSES);
            data.put("routes", ROUTES);
            switch (account.role()) {
                case FAMILY -> data.put("orders", orders(medications.family(connection, account.id())));
                case DOCTOR -> data.put("orders", orders(medications.questions(connection, account.id())));
                case STAFF -> {
                    if (!account.isCareWorker()) {
                        throw new SecurityException();
                    }
                    LocalDateTime start = LocalDate.now(CenterTime.ZONE).atStartOfDay();
                    var doses = medications.doses(connection, start, start.plusDays(1));
                    LocalDateTime now = now();
                    for (var dose : doses) {
                        LocalDateTime at = ((Timestamp) dose.get("scheduled")).toLocalDateTime();
                        dose.put("due", !at.isAfter(now.plusMinutes(DOSE_WINDOW_MINUTES)));
                        dose.put("late", at.isBefore(now.minusMinutes(DOSE_WINDOW_MINUTES)));
                        dose.put("dosage", number(dose.get("dosage")));
                    }
                    data.put("doses", doses);
                    if (isNurse(account)) {
                        var stock = decorate(medications.stock(connection));
                        for (var item : stock) {
                            item.put("suppliers", medications.familyMembers(connection, (Integer) item.get("resident")));
                            item.put("receipts", medications.receipts(connection, (Integer) item.get("id")));
                        }
                        data.put("stock", stock);
                    }
                    data.put("nurse", isNurse(account));
                }
                default -> throw new SecurityException();
            }
            return data;
        });
    }

    /** Groups prescription rows by the exam they were written at: one "đơn thuốc" per exam. */
    private static List<Map<String, Object>> orders(List<Map<String, Object>> rows) {
        var orders = new LinkedHashMap<Object, Map<String, Object>>();
        for (var row : decorate(rows)) {
            var order = orders.computeIfAbsent(row.get("exam"), key -> {
                var created = new LinkedHashMap<String, Object>();
                for (String field : List.of("exam", "resident", "elderly", "doctor", "examined", "findings", "question", "answer")) {
                    created.put(field, row.get(field));
                }
                created.put("items", new ArrayList<Map<String, Object>>());
                created.put("status", row.get("status"));
                return created;
            });
            @SuppressWarnings("unchecked")
            var items = (List<Map<String, Object>>) order.get("items");
            items.add(row);
            // The order waits for medicine while any of its lines does.
            if ("CONFIRMED".equals(row.get("status"))) {
                order.put("status", row.get("status"));
            }
        }
        return new ArrayList<>(orders.values());
    }

    /** Adds the readable dose line, the stock left and how much is still needed to prescription rows. */
    private static List<Map<String, Object>> decorate(List<Map<String, Object>> rows) {
        LocalDateTime now = now();
        for (var row : rows) {
            BigDecimal dose = new BigDecimal(row.get("dosage").toString());
            var times = MedicationRepository.times(row.get("times"));
            LocalDate starts = LocalDate.parse(row.get("starts").toString());
            LocalDate ends = LocalDate.parse(row.get("ends").toString());
            row.put("line", line(null, null, dose, (String) row.get("unit"), (String) row.get("route"), times, starts, ends));
            row.put("dosage", number(dose));
            row.put("days", ChronoUnit.DAYS.between(starts, ends) + 1);
            BigDecimal stock = ((BigDecimal) row.get("received")).subtract((BigDecimal) row.get("used"));
            row.put("stock", number(stock));
            BigDecimal needed = dose.multiply(BigDecimal.valueOf(slots(times, starts, ends, now).size()));
            row.put("needed", number(needed));
            BigDecimal shortage = needed.subtract(stock);
            row.put("shortage", shortage.signum() > 0 ? number(shortage) : null);
        }
        return rows;
    }

    // ---- Family and doctor: questions about the prescription ----

    /** The family asks the doctor about a prescription still in use; one open question per prescription. */
    public void ask(Account family, int exam, String question) throws SQLException {
        requireRole(family, Role.FAMILY);
        transaction(connection -> {
            var order = familyOrder(connection, family, exam);
            if (medications.ask(connection, exam, question) == 0) {
                throw new IllegalStateException(Message.MED_NOT_WAITING);
            }
            if (order.getFirst().get("doctorId") instanceof Integer doctor) {
                medications.notifyUser(connection, doctor, Message.NOTICE_MED_QUESTION,
                        Message.NOTICE_MED_QUESTION_BODY.formatted(family.fullName(), order.getFirst().get("elderly"), question));
            }
            return null;
        });
    }

    /** The doctor who wrote the prescription answers the family's question. */
    public void answer(Account doctor, int exam, String answer) throws SQLException {
        requireRole(doctor, Role.DOCTOR);
        transaction(connection -> {
            var order = medications.lockOrder(connection, exam);
            if (order.isEmpty() || !Integer.valueOf(doctor.id()).equals(order.getFirst().get("doctorId"))) {
                throw new NoSuchElementException();
            }
            if (medications.answer(connection, exam, answer) == 0) {
                throw new IllegalStateException(Message.MED_NO_QUESTION);
            }
            medications.notifyFamily(connection, (Integer) order.getFirst().get("resident"), Message.NOTICE_MED_ANSWER,
                    Message.NOTICE_MED_ANSWER_BODY.formatted(doctor.fullName(), order.getFirst().get("elderly"), answer));
            return null;
        });
    }

    private List<Map<String, Object>> familyOrder(Connection connection, Account family, int exam) throws SQLException {
        var order = medications.lockOrder(connection, exam);
        if (order.isEmpty() || !medications.isVerifiedFamily(connection, family.id(), (Integer) order.getFirst().get("resident"))) {
            throw new NoSuchElementException();
        }
        return order;
    }

    // ---- Nurse: receiving medicine ----

    /**
     * Records medicine handed over by the family. Accepting needs every check ticked and an expiry date on or after
     * the last day of the prescription; otherwise the nurse rejects it with a reason and the family is notified.
     * The first accepted receipt creates the dose schedule. Returns the amount still missing, or null.
     */
    public String receive(Account nurse, int prescription, int supplier, BigDecimal quantity, LocalDate expiry,
                          boolean accept, Set<String> checks, String reason) throws SQLException {
        requireNurse(nurse);
        return transaction(connection -> {
            var item = medications.lockPrescription(connection, prescription);
            if (item.isEmpty()) {
                throw new NoSuchElementException();
            }
            if (!Set.of("CONFIRMED", "ACTIVE").contains(item.get("status"))) {
                throw new IllegalStateException(Message.MED_NOT_RECEIVABLE);
            }
            int resident = (Integer) item.get("resident");
            if (medications.familyMembers(connection, resident).stream().noneMatch(row -> row.get("id").equals(supplier))) {
                throw new IllegalArgumentException(Message.MED_SUPPLIER_INVALID);
            }
            LocalDate ends = LocalDate.parse(item.get("ends").toString());
            String label = item.get("name") + (item.get("strength") == null ? "" : " " + item.get("strength"));
            if (accept) {
                if (!checks.containsAll(Set.of("name", "strength", "package"))) {
                    throw new IllegalArgumentException(Message.MED_CHECKS_REQUIRED);
                }
                if (expiry.isBefore(ends)) {
                    throw new IllegalArgumentException(Message.MED_EXPIRES_EARLY.formatted(expiry.format(DAY), ends.format(DAY)));
                }
                medications.insertReceipt(connection, prescription, supplier, nurse.id(), quantity, expiry, "ACCEPTED", null);
                if ("CONFIRMED".equals(item.get("status"))) {
                    for (LocalDateTime at : slots(MedicationRepository.times(item.get("times")),
                            LocalDate.parse(item.get("starts").toString()), ends, now())) {
                        medications.insertSchedule(connection, prescription, at);
                    }
                    medications.activate(connection, prescription);
                }
                var updated = decorate(List.of(medications.lockPrescription(connection, prescription))).getFirst();
                Object shortage = updated.get("shortage");
                if (shortage != null) {
                    medications.notifyFamily(connection, resident, Message.NOTICE_MED_SHORT,
                            Message.NOTICE_MED_SHORT_BODY.formatted(label, item.get("elderly"), shortage, item.get("unit")));
                    return shortage + " " + item.get("unit");
                }
                return null;
            }
            if (reason == null) {
                throw new IllegalArgumentException(Message.MED_REASON_REQUIRED);
            }
            medications.insertReceipt(connection, prescription, supplier, nurse.id(), quantity, expiry, "REJECTED", reason);
            medications.notifyFamily(connection, resident, Message.NOTICE_MED_REJECTED,
                    Message.NOTICE_MED_REJECTED_BODY.formatted(label, item.get("elderly"), reason));
            return null;
        });
    }

    // ---- Nurse: administration record ----

    /** Records that the dose was given and takes it out of stock. Warns the family when less than 3 days are left. */
    public void give(Account nurse, int dose, String note) throws SQLException {
        record(nurse, dose, "GIVEN", note);
    }

    /** Records that the resident refused the dose. A reason is required; 3 refusals in a row are reported. */
    public void refuse(Account nurse, int dose, String reason) throws SQLException {
        if (reason == null) {
            throw new IllegalArgumentException(Message.MED_REASON_REQUIRED);
        }
        record(nurse, dose, "REFUSED", reason);
    }

    /** Records that the dose was not given, for example because the resident was away. */
    public void miss(Account nurse, int dose, String note) throws SQLException {
        record(nurse, dose, "MISSED", note);
    }

    private void record(Account nurse, int dose, String status, String note) throws SQLException {
        requireNurse(nurse);
        transaction(connection -> {
            var row = medications.lockDose(connection, dose);
            if (row.isEmpty()) {
                throw new NoSuchElementException();
            }
            if (!"PENDING".equals(row.get("status"))) {
                throw new IllegalStateException(Message.MED_DOSE_DONE);
            }
            LocalDateTime at = ((Timestamp) row.get("scheduled")).toLocalDateTime();
            if (at.isAfter(now().plusHours(EARLY_DOSE_HOURS))) {
                throw new IllegalStateException(Message.MED_DOSE_TOO_EARLY.formatted(EARLY_DOSE_HOURS));
            }
            int prescription = (Integer) row.get("prescription");
            var item = decorate(List.of(medications.lockPrescription(connection, prescription))).getFirst();
            BigDecimal amount = new BigDecimal(item.get("dosage").toString());
            boolean given = "GIVEN".equals(status);
            if (given && new BigDecimal(item.get("stock").toString()).compareTo(amount) < 0) {
                throw new IllegalStateException(Message.MED_OUT_OF_STOCK);
            }
            medications.recordDose(connection, dose, status, nurse.id(), given ? amount : BigDecimal.ZERO,
                    given ? item.get("dosage") + " " + item.get("unit") : null, note);
            int resident = (Integer) item.get("resident");
            String label = item.get("name") + (item.get("strength") == null ? "" : " " + item.get("strength"));
            if ("REFUSED".equals(status)) {
                var last = medications.lastOutcomes(connection, prescription, REFUSALS_TO_REPORT + 1);
                boolean streak = last.size() >= REFUSALS_TO_REPORT
                        && last.subList(0, REFUSALS_TO_REPORT).stream().allMatch("REFUSED"::equals)
                        && (last.size() == REFUSALS_TO_REPORT || !"REFUSED".equals(last.get(REFUSALS_TO_REPORT)));
                if (streak) {
                    String body = Message.NOTICE_MED_REFUSED_BODY.formatted(item.get("elderly"), REFUSALS_TO_REPORT, label, note);
                    if (item.get("doctorId") instanceof Integer doctor) {
                        medications.notifyUser(connection, doctor, Message.NOTICE_MED_REFUSED, body);
                    }
                    medications.notifyFamily(connection, resident, Message.NOTICE_MED_REFUSED, body);
                }
            }
            if (given) {
                lowStock(connection, prescription, resident, label);
            }
            return null;
        });
    }

    /**
     * Tells the family, once a day per medicine, to buy more when the stock lasts less than 3 days and does not cover
     * the rest of the course.
     */
    private void lowStock(Connection connection, int prescription, int resident, String label) throws SQLException {
        var item = decorate(List.of(medications.lockPrescription(connection, prescription))).getFirst();
        BigDecimal stock = new BigDecimal(item.get("stock").toString());
        BigDecimal perDay = new BigDecimal(item.get("dosage").toString())
                .multiply(BigDecimal.valueOf(MedicationRepository.times(item.get("times")).size()));
        int pending = medications.pendingDoses(connection, prescription);
        BigDecimal pendingNeed = new BigDecimal(item.get("dosage").toString()).multiply(BigDecimal.valueOf(pending));
        if (stock.compareTo(pendingNeed) >= 0 || stock.compareTo(perDay.multiply(BigDecimal.valueOf(LOW_STOCK_DAYS))) >= 0) {
            return;
        }
        String days = number(stock.divide(perDay, 1, RoundingMode.DOWN));
        String body = Message.NOTICE_MED_LOW_BODY.formatted(label, item.get("elderly"), item.get("stock"), item.get("unit"),
                days, number(pendingNeed.subtract(stock)), item.get("unit"));
        String start = body.substring(0, body.indexOf(" còn ") + 5);
        if (!medications.notifiedToday(connection, Message.NOTICE_MED_LOW, start)) {
            medications.notifyFamily(connection, resident, Message.NOTICE_MED_LOW, body);
        }
    }

    /** Run every few minutes by the reminder job: reminds the nurses on shift of each due dose not yet recorded. */
    public void remindDueDoses() throws SQLException {
        transaction(connection -> {
            sweep(connection);
            LocalDateTime now = now();
            for (var dose : medications.doses(connection, now.minusHours(MISSED_AFTER_HOURS), now.plusMinutes(1))) {
                if (!"PENDING".equals(dose.get("status"))) {
                    continue;
                }
                int resident = (Integer) dose.get("resident");
                String body = Message.NOTICE_DOSE_DUE_BODY.formatted(
                        ((Timestamp) dose.get("scheduled")).toLocalDateTime().toLocalTime(), dose.get("elderly"),
                        dose.get("room") == null ? "" : " (" + dose.get("room") + ")", dose.get("name"),
                        dose.get("strength") == null ? "" : " " + dose.get("strength"), number(dose.get("dosage")), dose.get("unit"));
                var nurses = medications.nursesOnShift(connection, resident, now);
                for (int nurse : nurses.isEmpty() ? medications.activeNurses(connection) : nurses) {
                    if (!medications.notifiedWithin(connection, nurse, body, REMIND_EVERY_MINUTES)) {
                        medications.notifyUser(connection, nurse, Message.NOTICE_DOSE_DUE, body);
                    }
                }
            }
            return null;
        });
    }

    private void sweep(Connection connection) throws SQLException {
        medications.sweep(connection, now().minusHours(MISSED_AFTER_HOURS), LocalDate.now(CenterTime.ZONE));
    }

    // ---- Helpers ----

    private static final java.time.format.DateTimeFormatter DAY = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** Dose times from the later of the first day and now, to the last day. */
    static List<LocalDateTime> slots(List<LocalTime> times, LocalDate starts, LocalDate ends, LocalDateTime now) {
        var slots = new ArrayList<LocalDateTime>();
        for (LocalDate day = starts.isBefore(now.toLocalDate()) ? now.toLocalDate() : starts; !day.isAfter(ends); day = day.plusDays(1)) {
            for (LocalTime time : times) {
                LocalDateTime at = day.atTime(time);
                if (!at.isBefore(now)) {
                    slots.add(at);
                }
            }
        }
        return slots;
    }

    /** "Amlodipin 5mg: 1 viên/lần, uống lúc 08:00, 20:00, từ 09/12 đến 08/01 (31 ngày)". Name and strength are optional. */
    private static String line(String name, String strength, BigDecimal dose, String unit, String route,
                               List<LocalTime> times, LocalDate starts, LocalDate ends) {
        String head = name == null ? "" : name + (strength == null ? "" : " " + strength) + ": ";
        return head + number(dose) + " " + unit + "/lần, " + ROUTES.getOrDefault(route, route).toLowerCase(Locale.ROOT)
                + " lúc " + timesText(times) + ", từ " + starts.format(DAY) + " đến " + ends.format(DAY)
                + " (" + (ChronoUnit.DAYS.between(starts, ends) + 1) + " ngày)";
    }

    private static String timesText(List<LocalTime> times) {
        return String.join(", ", times.stream().map(time -> time.toString()).toList());
    }

    private static String number(Object value) {
        return new BigDecimal(value.toString()).stripTrailingZeros().toPlainString();
    }

    private static LocalDateTime now() {
        return LocalDateTime.now(CenterTime.ZONE).truncatedTo(ChronoUnit.MINUTES);
    }

    public static boolean isNurse(Account account) {
        return account.isNurse();
    }

    private static void requireNurse(Account account) {
        if (!isNurse(account)) {
            throw new SecurityException();
        }
    }

    private static void requireRole(Account account, Role role) {
        if (account.role() != role) {
            throw new SecurityException();
        }
    }

    private static Map<String, String> labels(String... pairs) {
        var map = new LinkedHashMap<String, String>();
        for (int index = 0; index < pairs.length; index += 2) {
            map.put(pairs[index], pairs[index + 1]);
        }
        return java.util.Collections.unmodifiableMap(map);
    }

    /** Reads one name per line, skipping blank lines and # comments. */
    private static List<String> readNames(String resource) {
        try (var reader = new BufferedReader(new InputStreamReader(
                MedicationService.class.getResourceAsStream(resource), StandardCharsets.UTF_8))) {
            return reader.lines().map(String::strip).filter(line -> !line.isEmpty() && !line.startsWith("#")).toList();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}

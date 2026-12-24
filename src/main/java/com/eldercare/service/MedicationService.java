package com.eldercare.service;

import com.eldercare.constants.CenterTime;
import com.eldercare.constants.Message;
import com.eldercare.dto.PrescriptionDraft;
import com.eldercare.model.Account;
import com.eldercare.repository.MedicationRepository;
import com.eldercare.utils.Database;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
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
 * Doctor prescribes at the exam -> CONFIRMED: the family gets the prescription sheet to buy the medicine,
 *   nurses are told to expect it.
 * Nurse receives the medicine once: checks name, strength, amount for the whole course, packaging and expiry.
 *   rejected -> family notified to replace it
 *   accepted -> family notified; the dose schedule is created -> ACTIVE
 *   The centre does not keep a medicine stock: the family buys the whole course.
 * Nurse records each dose: GIVEN, REFUSED (reason required) or MISSED (reason required when manual).
 *   due and not recorded -> the nurses on shift are reminded every 15 minutes (all nurses when no shift is set)
 *   pending 2 hours after its time -> MISSED
 *   3 refusals or misses in a row -> doctor and family notified
 * Last day passed and no dose pending -> COMPLETED. Un-received CONFIRMED past EndDate -> EXPIRED.
 * A doctor can stop a prescription at a later exam -> STOPPED.
 * </pre>
 */
public final class MedicationService {
    public static final int MAX_DAYS = 30;
    public static final int MAX_CHRONIC_DAYS = 90;
    public static final int MISSED_AFTER_HOURS = 2;
    public static final int REFUSALS_TO_REPORT = 3;
    public static final int MAX_TIMES_PER_DAY = 6;
    /** What the nurse checks before accepting the family's medicine; the form shows one tick for each. */
    public static final Set<String> RECEIVE_CHECKS = Set.of("name", "strength", "amount", "package");
    /** A dose shows as due (and can be recorded) this many minutes before its time, and as late this many minutes after. */
    public static final int DOSE_WINDOW_MINUTES = 30;
    public static final int FAMILY_LOG_DAYS = 7;
    public static final int RECENT_RECEIPTS_DAYS = 30;
    /** A due dose not recorded yet is reminded again this often, until it is recorded or becomes MISSED. */
    public static final int REMIND_EVERY_MINUTES = 15;
    /** Medicine names suggested in the prescription form, read once from medicines.txt (no table needed). */
    public static final List<String> SUGGESTED_NAMES = readNames("/medicines.txt");

    public static final Map<String, String> ROUTES = labels(
            "ORAL", "Uống", "SUBLINGUAL", "Ngậm dưới lưỡi", "INHALED", "Hít", "EYE", "Nhỏ mắt",
            "TOPICAL", "Bôi ngoài da", "INJECTION", "Tiêm", "OTHER", "Khác");
    public static final List<String> UNITS = List.of("viên", "gói", "ml", "ống", "giọt", "nhát xịt", "miếng dán", "lần");
    public static final Map<String, String> STATUSES = labels(
            "CONFIRMED", "Chờ gia đình mang thuốc", "ACTIVE", "Đang dùng", "COMPLETED", "Đã hết đợt",
            "EXPIRED", "Hết hạn (chưa nhận)", "STOPPED", "Đã ngưng");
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

    /** Medicines the resident is still using from earlier exams: the ones a periodic exam must review. */
    public List<Integer> currentIds(Connection connection, int resident, int exam) throws SQLException {
        return medications.current(connection, resident).stream()
                .filter(row -> !Integer.valueOf(exam).equals(row.get("exam")))
                .map(row -> (Integer) row.get("id")).toList();
    }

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
        return page(account, null);
    }

    /** The medication page of each role, optionally viewing a specific date for staff dose schedule. */
    public Map<String, Object> page(Account account, LocalDate selectedDate) throws SQLException {
        return transaction(connection -> {
            sweep(connection);
            var data = new LinkedHashMap<String, Object>();
            data.put("medStatuses", STATUSES);
            data.put("doseStatuses", DOSE_STATUSES);
            data.put("routes", ROUTES);
            LocalDate today = LocalDate.now(CenterTime.ZONE);
            LocalDateTime now = now();
            switch (account.role()) {
                case FAMILY -> {
                    data.put("orders", orders(medications.family(connection, account.id())));
                    var familyDoses = medications.familyDoses(connection, account.id(),
                            today.minusDays(FAMILY_LOG_DAYS - 1L).atStartOfDay(), today.plusDays(1).atStartOfDay());
                    int givenCount = 0;
                    int refusedCount = 0;
                    int missedCount = 0;
                    int pendingCount = 0;
                    for (var dose : familyDoses) {
                        dose.put("dosage", number(dose.get("dosage")));
                        switch (String.valueOf(dose.get("status"))) {
                            case "GIVEN" -> givenCount++;
                            case "REFUSED" -> refusedCount++;
                            case "MISSED" -> missedCount++;
                            case "PENDING" -> pendingCount++;
                            default -> {}
                        }
                    }
                    data.put("familyDoses", familyDoses);
                    data.put("familyGivenCount", givenCount);
                    data.put("familyRefusedCount", refusedCount);
                    data.put("familyMissedCount", missedCount);
                    data.put("familyPendingCount", pendingCount);
                    data.put("familyLogDays", FAMILY_LOG_DAYS);
                }

                case STAFF -> {
                    if (!account.isCareWorker()) {
                        throw new SecurityException();
                    }
                    LocalDate viewDate = selectedDate == null ? today : selectedDate;
                    boolean viewingToday = viewDate.equals(today);
                    LocalDateTime start = viewDate.atStartOfDay();
                    var doses = viewingToday
                            ? medications.doses(connection, start, start.plusDays(1))
                            : medications.dosesForRange(connection, start, start.plusDays(1));
                    for (var dose : doses) {
                        LocalDateTime at = ((Timestamp) dose.get("scheduled")).toLocalDateTime();
                        dose.put("due", !at.isAfter(now.plusMinutes(DOSE_WINDOW_MINUTES)));
                        dose.put("late", at.isBefore(now.minusMinutes(DOSE_WINDOW_MINUTES)));
                        dose.put("otherDay", !at.toLocalDate().equals(viewDate));
                        dose.put("dosage", number(dose.get("dosage")));
                    }
                    int pendingDoseCount = (int) doses.stream()
                            .filter(dose -> "PENDING".equals(dose.get("status")))
                            .count();
                    data.put("doses", doses);
                    data.put("pendingDoseCount", pendingDoseCount);
                    data.put("selectedDate", viewDate.toString());
                    data.put("selectedDateLabel", viewDate.format(DAY));
                    data.put("isToday", viewingToday);
                    data.put("prevDate", viewDate.minusDays(1).toString());
                    data.put("nextDate", viewDate.plusDays(1).toString());
                    data.put("todayDate", today.toString());
                    if (isNurse(account)) {
                        var waiting = decorate(medications.toReceive(connection));
                        for (var item : waiting) {
                            item.put("suppliers", medications.familyMembers(connection, (Integer) item.get("resident")));
                            item.put("receipts", medications.receipts(connection, (Integer) item.get("id")));
                            var times = MedicationRepository.times(item.get("times"));
                            LocalDate starts = LocalDate.parse(item.get("starts").toString());
                            LocalDate ends = LocalDate.parse(item.get("ends").toString());
                            long totalSlots = ((Long) item.get("days")) * times.size();
                            int remainingSlots = slots(times, starts, ends, now).size();
                            BigDecimal doseAmt = new BigDecimal(item.get("dosage").toString());
                            item.put("totalSlots", totalSlots);
                            item.put("remainingSlots", remainingSlots);
                            item.put("remainingNeeded", number(doseAmt.multiply(BigDecimal.valueOf(remainingSlots))));
                            item.put("partialCourse", remainingSlots > 0 && remainingSlots < totalSlots);
                            item.put("noFutureDoses", remainingSlots == 0);
                        }
                        data.put("toReceive", waiting);
                        var recentReceipts = medications.recentReceipts(connection, RECENT_RECEIPTS_DAYS);
                        for (var receipt : recentReceipts) {
                            receipt.put("quantity", number(receipt.get("quantity")));
                        }
                        data.put("recentReceipts", recentReceipts);
                        data.put("recentReceiptsDays", RECENT_RECEIPTS_DAYS);
                    }
                    data.put("nurse", isNurse(account));
                }
                default -> throw new SecurityException();
            }
            return data;
        });
    }

    /** Groups prescription rows by the exam they were written at: one "đơn thuốc" per exam. */
    static List<Map<String, Object>> orders(List<Map<String, Object>> rows) {
        var orders = new LinkedHashMap<Object, Map<String, Object>>();
        for (var row : decorate(rows)) {
            var order = orders.computeIfAbsent(row.get("exam"), key -> {
                var created = new LinkedHashMap<String, Object>();
                for (String field : List.of("exam", "resident", "elderly", "doctor", "examined", "findings")) {
                    created.put(field, row.get(field));
                }
                created.put("items", new ArrayList<Map<String, Object>>());
                created.put("status", row.get("status"));
                return created;
            });
            @SuppressWarnings("unchecked")
            var items = (List<Map<String, Object>>) order.get("items");
            items.add(row);
            if (statusPriority(row.get("status")) > statusPriority(order.get("status"))) {
                order.put("status", row.get("status"));
            }
        }
        return new ArrayList<>(orders.values());
    }

    static int statusPriority(Object status) {
        if (status == null) {
            return -1;
        }
        return switch (status.toString()) {
            case "CONFIRMED" -> 4;
            case "ACTIVE" -> 3;
            case "COMPLETED" -> 2;
            case "EXPIRED" -> 1;
            case "STOPPED" -> 0;
            default -> -1;
        };
    }

    /** Adds the readable dose line and the amount the whole course needs to prescription rows. */
    private static List<Map<String, Object>> decorate(List<Map<String, Object>> rows) {
        for (var row : rows) {
            BigDecimal dose = new BigDecimal(row.get("dosage").toString());
            var times = MedicationRepository.times(row.get("times"));
            LocalDate starts = LocalDate.parse(row.get("starts").toString());
            LocalDate ends = LocalDate.parse(row.get("ends").toString());
            row.put("line", line(null, null, dose, (String) row.get("unit"), (String) row.get("route"), times, starts, ends));
            row.put("dosage", number(dose));
            long days = ChronoUnit.DAYS.between(starts, ends) + 1;
            row.put("days", days);
            row.put("perDay", times.size());
            row.put("needed", number(dose.multiply(BigDecimal.valueOf(days * times.size()))));
        }
        return rows;
    }

    // ---- Prescription sheet ----

    /** The printable code of the prescription written at an exam, such as DT-000123. */
    public static String code(int exam) {
        return "DT-%06d".formatted(exam);
    }

    /** The medicines written at an exam, with the dose line and the amount for the whole course. */
    public List<Map<String, Object>> forExam(Connection connection, int exam) throws SQLException {
        return decorate(medications.forExam(connection, exam));
    }

    /**
     * The prescription sheet of an exam, for the resident's verified family, every doctor and the nurses.
     * Contains the exam and resident details ("sheet") and the medicines ("items").
     */
    public Map<String, Object> prescription(Account account, int exam) throws SQLException {
        return transaction(connection -> {
            var sheet = medications.sheet(connection, exam);
            var items = decorate(medications.forExam(connection, exam));
            if (sheet.isEmpty() || items.isEmpty()) {
                throw new NoSuchElementException();
            }
            boolean allowed = switch (account.role()) {
                case FAMILY -> medications.isVerifiedFamily(connection, account.id(), (Integer) sheet.get("resident"));
                case DOCTOR -> true;
                default -> isNurse(account);
            };
            if (!allowed) {
                throw new SecurityException();
            }
            var data = new LinkedHashMap<String, Object>();
            data.put("sheet", sheet);
            data.put("items", items);
            data.put("code", code(exam));
            data.put("routes", ROUTES);
            return data;
        });
    }

    // ---- Nurse: receiving medicine ----

    /**
     * Records the medicine the family hands over for a prescription waiting for it. Accepting needs every check
     * ticked; it creates the dose schedule and tells the family. Rejecting needs a reason and asks the family to
     * replace the medicine.
     */
    public void receive(Account nurse, int prescription, int supplier, boolean accept, Set<String> checks, String reason)
            throws SQLException {
        requireNurse(nurse);
        transaction(connection -> {
            var item = medications.lockPrescription(connection, prescription);
            if (item.isEmpty()) {
                throw new NoSuchElementException();
            }
            if ("EXPIRED".equals(item.get("status"))) {
                throw new IllegalStateException(Message.MED_EXPIRED);
            }
            if (!"CONFIRMED".equals(item.get("status"))) {
                throw new IllegalStateException(Message.MED_NOT_RECEIVABLE);
            }
            int resident = (Integer) item.get("resident");
            if (medications.familyMembers(connection, resident).stream().noneMatch(row -> row.get("id").equals(supplier))) {
                throw new IllegalArgumentException(Message.MED_SUPPLIER_INVALID);
            }
            LocalDate today = LocalDate.now(CenterTime.ZONE);
            LocalDate starts = LocalDate.parse(item.get("starts").toString());
            LocalDate ends = LocalDate.parse(item.get("ends").toString());
            String label = item.get("name") + (item.get("strength") == null ? "" : " " + item.get("strength"));
            var doseSlots = slots(MedicationRepository.times(item.get("times")), starts, ends, now());
            BigDecimal doseAmt = new BigDecimal(item.get("dosage").toString());
            BigDecimal fullCourse = new BigDecimal(decorate(List.of(item)).getFirst().get("needed").toString());
            BigDecimal receiptQty = doseSlots.isEmpty()
                    ? fullCourse
                    : doseAmt.multiply(BigDecimal.valueOf(doseSlots.size()));
            if (accept) {
                if (ends.isBefore(today)) {
                    throw new IllegalStateException(Message.MED_EXPIRED);
                }
                if (doseSlots.isEmpty()) {
                    throw new IllegalStateException(Message.MED_NO_FUTURE_DOSES);
                }
                if (!checks.containsAll(RECEIVE_CHECKS)) {
                    throw new IllegalArgumentException(Message.MED_CHECKS_REQUIRED);
                }
                medications.insertReceipt(connection, prescription, supplier, nurse.id(), receiptQty, ends, "ACCEPTED", null);
                for (LocalDateTime at : doseSlots) {
                    medications.insertSchedule(connection, prescription, at);
                }
                medications.activate(connection, prescription);
                String family = medications.familyMembers(connection, resident).stream()
                        .filter(row -> row.get("id").equals(supplier)).findFirst().orElseThrow().get("name").toString();
                medications.notifyFamily(connection, resident, Message.NOTICE_MED_RECEIVED,
                        Message.NOTICE_MED_RECEIVED_BODY.formatted(nurse.fullName(), label, item.get("elderly"), family));
                return null;
            }
            if (reason == null) {
                throw new IllegalArgumentException(Message.MED_REASON_REQUIRED);
            }
            medications.insertReceipt(connection, prescription, supplier, nurse.id(), receiptQty, ends, "REJECTED", reason);
            medications.notifyFamily(connection, resident, Message.NOTICE_MED_REJECTED,
                    Message.NOTICE_MED_REJECTED_BODY.formatted(label, item.get("elderly"), reason));
            return null;
        });
    }

    // ---- Nurse: administration record ----

    /** Records that the dose was given. */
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

    /** Records that the dose was not given (for example, resident was away). Reason is required. */
    public void miss(Account nurse, int dose, String reason) throws SQLException {
        if (reason == null) {
            throw new IllegalArgumentException(Message.MED_REASON_REQUIRED);
        }
        record(nurse, dose, "MISSED", reason);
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
            if (at.isAfter(now().plusMinutes(DOSE_WINDOW_MINUTES))) {
                throw new IllegalStateException(Message.MED_DOSE_TOO_EARLY.formatted(DOSE_WINDOW_MINUTES));
            }
            int prescription = (Integer) row.get("prescription");
            var item = decorate(List.of(medications.lockPrescription(connection, prescription))).getFirst();
            BigDecimal amount = new BigDecimal(item.get("dosage").toString());
            boolean given = "GIVEN".equals(status);
            medications.recordDose(connection, dose, status, nurse.id(), given ? amount : BigDecimal.ZERO,
                    given ? item.get("dosage") + " " + item.get("unit") : null, note);
            if ("REFUSED".equals(status) || "MISSED".equals(status)) {
                notifyNotTakenStreak(connection, item, 1, note);
            }
            return null;
        });
    }

    /** True when the latest outcomes form a fresh >=3 not-taken streak that did not already exist before this batch. */
    static boolean hitNotTakenStreak(List<String> latestNewestFirst, int newlyRecordedCount) {
        if (latestNewestFirst.size() < REFUSALS_TO_REPORT) {
            return false;
        }
        for (int i = 0; i < REFUSALS_TO_REPORT; i++) {
            if (!isNotTaken(latestNewestFirst.get(i))) {
                return false;
            }
        }
        int priorStart = Math.max(1, newlyRecordedCount);
        if (latestNewestFirst.size() < priorStart + REFUSALS_TO_REPORT) {
            return true;
        }
        for (int i = priorStart; i < priorStart + REFUSALS_TO_REPORT; i++) {
            if (!isNotTaken(latestNewestFirst.get(i))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isNotTaken(String status) {
        return "REFUSED".equals(status) || "MISSED".equals(status);
    }

    private void notifyNotTakenStreak(Connection connection, Map<String, Object> item, int newlyRecordedCount, String latestNote)
            throws SQLException {
        int prescription = (Integer) item.get("id");
        int fetch = REFUSALS_TO_REPORT + Math.min(20, Math.max(1, newlyRecordedCount));
        var last = medications.lastOutcomes(connection, prescription, fetch);
        if (!hitNotTakenStreak(last, newlyRecordedCount)) {
            return;
        }
        var top = last.subList(0, REFUSALS_TO_REPORT);
        boolean allRefused = top.stream().allMatch("REFUSED"::equals);
        boolean allMissed = top.stream().allMatch("MISSED"::equals);
        String title = allRefused ? Message.NOTICE_MED_REFUSED
                : allMissed ? Message.NOTICE_MED_MISSED : Message.NOTICE_MED_NOT_TAKEN;
        String template = allRefused ? Message.NOTICE_MED_REFUSED_BODY
                : allMissed ? Message.NOTICE_MED_MISSED_BODY : Message.NOTICE_MED_NOT_TAKEN_BODY;
        String label = item.get("name") + (item.get("strength") == null ? "" : " " + item.get("strength"));
        String noteText = latestNote == null ? Message.MED_AUTO_MISSED_NOTE : latestNote;
        String body = template.formatted(item.get("elderly"), REFUSALS_TO_REPORT, label, noteText);
        if (item.get("doctorId") instanceof Integer doctor) {
            medications.notifyUser(connection, doctor, title, body);
        }
        medications.notifyFamily(connection, (Integer) item.get("resident"), title, body);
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
        LocalDate today = LocalDate.now(CenterTime.ZONE);
        LocalDateTime current = now();
        var autoMissed = medications.sweep(connection, current.minusHours(MISSED_AFTER_HOURS),
                today, Message.MED_AUTO_MISSED_NOTE);
        for (int prescription : medications.expireEnded(connection, today)) {
            notifyExpired(connection, prescription);
        }
        for (var ending : medications.confirmedEndingOn(connection, today)) {
            var times = MedicationRepository.times(ending.get("times"));
            LocalDate starts = LocalDate.parse(ending.get("starts").toString());
            LocalDate ends = LocalDate.parse(ending.get("ends").toString());
            int prescription = ((Number) ending.get("id")).intValue();
            if (slots(times, starts, ends, current).isEmpty() && medications.expirePrescription(connection, prescription)) {
                notifyExpired(connection, prescription);
            }
        }
        for (int prescription : medications.waitingStarted(connection, today)) {
            var item = medications.lockPrescription(connection, prescription);
            String body = Message.NOTICE_MED_BRING_BODY.formatted(label(item), item.get("elderly"), date(item.get("starts")));
            if (!medications.notified(connection, body)) {
                medications.notifyFamily(connection, (Integer) item.get("resident"), Message.NOTICE_MED_BRING, body);
            }
        }
        if (!autoMissed.isEmpty()) {
            var counts = new LinkedHashMap<Integer, Integer>();
            for (int prescription : autoMissed) {
                counts.merge(prescription, 1, Integer::sum);
            }
            for (var entry : counts.entrySet()) {
                var item = medications.lockPrescription(connection, entry.getKey());
                if (!item.isEmpty()) {
                    notifyNotTakenStreak(connection, item, entry.getValue(), Message.MED_AUTO_MISSED_NOTE);
                }
            }
        }
    }

    /** Tells the family and the prescribing doctor that a course lapsed because the medicine never arrived. */
    private void notifyExpired(Connection connection, int prescription) throws SQLException {
        var item = medications.lockPrescription(connection, prescription);
        String body = Message.NOTICE_MED_EXPIRED_BODY.formatted(label(item), item.get("elderly"), date(item.get("ends")));
        medications.notifyFamily(connection, (Integer) item.get("resident"), Message.NOTICE_MED_EXPIRED, body);
        if (item.get("doctorId") instanceof Integer doctor) {
            medications.notifyUser(connection, doctor, Message.NOTICE_MED_EXPIRED, body);
        }
    }

    // ---- Helpers ----

    private static String label(Map<String, Object> item) {
        return item.get("name") + (item.get("strength") == null ? "" : " " + item.get("strength"));
    }

    private static String date(Object day) {
        return LocalDate.parse(day.toString()).format(DAY);
    }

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

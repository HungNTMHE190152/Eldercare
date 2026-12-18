package com.eldercare.service;

import com.eldercare.constants.CenterTime;
import com.eldercare.constants.Message;
import com.eldercare.model.Account;
import com.eldercare.repository.HealthRepository;
import com.eldercare.utils.SpreadsheetReader;

import java.io.IOException;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.eldercare.utils.Jdbc.transaction;

/**
 * Health measurements entered by nurses before an exam (business flow steps 2-3).
 *
 * <pre>
 * Nurse uploads a .csv or .xlsx file (template columns below), or enters one measurement by hand.
 * Every row is checked: resident staying at the centre, name matching the code, time not in the future and
 * at most 24 hours old, values in a plausible range, systolic above diastolic, no duplicate measurement.
 * One wrong row -> nothing is saved and every error is listed; the nurse fixes the file and uploads it again.
 * All rows valid -> all are saved. Values outside the warning thresholds are sent at once to the doctor of the
 * resident's next exam (or to every doctor when none is scheduled), as RESTORE2 advises.
 * </pre>
 */
public final class HealthService {
    public static final int MAX_MEGABYTES = 1;
    public static final int MAX_BYTES = MAX_MEGABYTES * 1024 * 1024;
    public static final int MAX_ROWS = 500;
    public static final int MAX_AGE_HOURS = 24;
    /** Measuring devices may run a few minutes fast; a reading this far in the future is still accepted. */
    private static final int CLOCK_TOLERANCE_MINUTES = 5;
    public static final String MANUAL_SOURCE = "Nhập tay";

    /**
     * Measurement columns in file order: key, column name, minimum and maximum. The limits are the extremes reported in
     * living people, not normal ranges: they only catch typing mistakes, so a dangerous reading is saved and alerted
     * (HealthThresholds), never refused. Heart: elderly clinical range 30–140 bpm. Pressure: elderly clinical range
     * 70–200 / 40–120 mmHg. Temperature: clinical thermometer range 32–43 °C. Glucose: recovery after 13 mg/dL, hyperosmolar state survived at 2420 mg/dL.
     */
    private static final List<Field> FIELDS = List.of(
            new Field("heart", "Nhịp tim", "lần/phút", 30, 140),
            new Field("systolic", "Huyết áp tâm thu", "mmHg", 70, 200),
            new Field("diastolic", "Huyết áp tâm trương", "mmHg", 40, 120),
            new Field("spo", "SpO2", "%", 85, 100),
            new Field("temperature", "Nhiệt độ", "°C", 32, 43),
            new Field("glucose", "Đường huyết", "mg/dL", 40, 400));
    public static final List<String> HEADER = List.of("Mã cư dân", "Họ tên", "Thời điểm đo (dd/MM/yyyy HH:mm)",
            "Nhịp tim (lần/phút)", "Huyết áp tâm thu (mmHg)", "Huyết áp tâm trương (mmHg)", "SpO2 (%)",
            "Nhiệt độ (°C)", "Đường huyết (mg/dL)");
    private static final List<DateTimeFormatter> TIME_FORMATS = List.of(
            DateTimeFormatter.ofPattern("d/M/yyyy H:mm"), DateTimeFormatter.ofPattern("d/M/yyyy H:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd H:mm"), DateTimeFormatter.ofPattern("yyyy-MM-dd H:mm:ss"),
            DateTimeFormatter.ISO_LOCAL_DATE_TIME);
    private static final DateTimeFormatter SHOWN = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private record Field(String key, String label, String unit, int min, int max) {}

    /** The accepted range of every measurement, for the help text on the upload page. */
    public static String limits() {
        var parts = new ArrayList<String>();
        for (Field field : FIELDS) {
            parts.add("%s %d–%d %s".formatted(field.label(), field.min(), field.max(), field.unit()));
        }
        return String.join(" · ", parts);
    }

    private record Reading(int line, int resident, LocalDateTime measured, Map<String, BigDecimal> values) {}

    /** The rows that failed, each as "Dòng 5, cột SpO2: 140 vượt quá 100". Nothing was saved. */
    public static final class RowErrors extends IllegalArgumentException {
        private final List<String> errors;

        RowErrors(List<String> errors) {
            super(Message.HEALTH_FILE_ERRORS.formatted(errors.size()));
            this.errors = List.copyOf(errors);
        }

        public List<String> errors() { return errors; }
    }

    private final HealthRepository health = new HealthRepository();

    /** Residents for the manual form and the latest measurements, with values outside the thresholds flagged. */
    public Map<String, Object> page() throws SQLException {
        return transaction(connection -> {
            var recent = health.recent(connection);
            for (var reading : recent) {
                reading.put("flags", HealthThresholds.flags(reading));
                reading.put("flagLabels", HealthThresholds.labels(reading));
                reading.replaceAll((key, value) -> value instanceof BigDecimal number
                        ? number.stripTrailingZeros().toPlainString() : value);
            }
            var data = new LinkedHashMap<String, Object>();
            data.put("residents", health.residents(connection));
            data.put("recent", recent);
            data.put("header", HEADER);
            return data;
        });
    }

    /** CSV template: the header and one row per resident with the code and name filled in. */
    public String template() throws SQLException {
        var text = new StringBuilder("﻿").append(String.join(",", HEADER)).append("\r\n");
        for (var resident : transaction(health::residents)) {
            text.append(resident.get("id")).append(",\"").append(String.valueOf(resident.get("name")).replace("\"", "\"\""))
                    .append("\",,,,,,,\r\n");
        }
        return text.toString();
    }

    /** Checks every row of the file and saves all of them, or none. Returns how many readings were saved and flagged. */
    public int[] importFile(Account nurse, String fileName, byte[] content) throws SQLException {
        requireNurse(nurse);
        String name = fileName == null ? "" : fileName.replaceAll(".*[/\\\\]", "").strip();
        String lower = name.toLowerCase(Locale.ROOT);
        if (!lower.endsWith(".csv") && !lower.endsWith(".xlsx")) {
            throw new IllegalArgumentException(Message.HEALTH_FILE_TYPE);
        }
        if (content.length == 0 || content.length > MAX_BYTES) {
            throw new IllegalArgumentException(Message.HEALTH_FILE_SIZE.formatted(MAX_MEGABYTES));
        }
        List<List<String>> rows;
        try {
            rows = SpreadsheetReader.read(name, content);
        } catch (IOException | RuntimeException exception) {
            throw new IllegalArgumentException(Message.HEALTH_FILE_UNREADABLE);
        }
        if (rows.isEmpty() || rows.getFirst().size() < HEADER.size() || !plain(cell(rows.getFirst(), 0)).startsWith("ma")) {
            throw new IllegalArgumentException(Message.HEALTH_FILE_HEADER);
        }
        var data = new ArrayList<List<String>>();
        var lines = new ArrayList<Integer>();
        for (int index = 1; index < rows.size(); index++) {
            var row = rows.get(index);
            boolean blank = true;
            for (int column = 2; column < HEADER.size(); column++) {
                blank &= cell(row, column).isEmpty();
            }
            if (!blank) {
                data.add(row);
                lines.add(index + 1);
            }
        }
        if (data.isEmpty()) {
            throw new IllegalArgumentException(Message.HEALTH_FILE_EMPTY);
        }
        if (data.size() > MAX_ROWS) {
            throw new IllegalArgumentException(Message.HEALTH_FILE_ROWS.formatted(MAX_ROWS));
        }
        String source = name.length() > 255 ? name.substring(name.length() - 255) : name;
        return save(nurse, data, lines, source);
    }

    /** One measurement entered by hand, with the same checks as a file row. */
    public int[] record(Account nurse, String resident, String measured, List<String> values) throws SQLException {
        requireNurse(nurse);
        var row = new ArrayList<String>();
        row.add(resident);
        row.add("");
        row.add(measured.replace('T', ' '));
        row.addAll(values);
        return save(nurse, List.of(row), List.of(0), MANUAL_SOURCE);
    }

    private int[] save(Account nurse, List<List<String>> data, List<Integer> lines, String source) throws SQLException {
        return transaction(connection -> {
            var residents = new LinkedHashMap<Integer, String>();
            for (var row : health.residents(connection)) {
                residents.put((Integer) row.get("id"), (String) row.get("name"));
            }
            LocalDateTime now = LocalDateTime.now(CenterTime.ZONE).truncatedTo(ChronoUnit.MINUTES);
            var errors = new ArrayList<String>();
            var readings = new ArrayList<Reading>();
            var seen = new HashSet<String>();
            for (int index = 0; index < data.size(); index++) {
                var row = data.get(index);
                int line = lines.get(index);
                String where = line == 0 ? "" : Message.HEALTH_ROW.formatted(line);
                int before = errors.size();
                Integer resident = null;
                try {
                    resident = Integer.parseInt(cell(row, 0));
                } catch (NumberFormatException exception) {
                    errors.add(where + Message.HEALTH_BAD_RESIDENT.formatted(cell(row, 0)));
                }
                if (resident != null && !residents.containsKey(resident)) {
                    errors.add(where + Message.HEALTH_NOT_STAYING.formatted(resident));
                    resident = null;
                }
                if (resident != null && !cell(row, 1).isEmpty() && !plain(cell(row, 1)).equals(plain(residents.get(resident)))) {
                    errors.add(where + Message.HEALTH_NAME_MISMATCH.formatted(cell(row, 1), resident, residents.get(resident)));
                }
                LocalDateTime measured = time(cell(row, 2));
                if (measured == null) {
                    errors.add(where + Message.HEALTH_BAD_TIME.formatted(cell(row, 2)));
                } else if (measured.isAfter(now.plusMinutes(CLOCK_TOLERANCE_MINUTES))) {
                    errors.add(where + Message.HEALTH_FUTURE_TIME.formatted(measured.format(SHOWN)));
                } else if (measured.isBefore(now.minusHours(MAX_AGE_HOURS))) {
                    errors.add(where + Message.HEALTH_OLD_TIME.formatted(measured.format(SHOWN), MAX_AGE_HOURS));
                }
                var values = new LinkedHashMap<String, BigDecimal>();
                for (int column = 0; column < FIELDS.size(); column++) {
                    Field field = FIELDS.get(column);
                    String text = cell(row, column + 3).replace(',', '.');
                    if (text.isEmpty()) {
                        continue;
                    }
                    BigDecimal value;
                    try {
                        value = new BigDecimal(text);
                    } catch (NumberFormatException exception) {
                        errors.add(where + Message.HEALTH_NOT_NUMBER.formatted(field.label(), cell(row, column + 3)));
                        continue;
                    }
                    if (value.compareTo(BigDecimal.valueOf(field.min())) < 0) {
                        errors.add(where + Message.HEALTH_TOO_LOW.formatted(field.label(), plainNumber(value), field.min()));
                    } else if (value.compareTo(BigDecimal.valueOf(field.max())) > 0) {
                        errors.add(where + Message.HEALTH_TOO_HIGH.formatted(field.label(), plainNumber(value), field.max()));
                    } else if (value.scale() > 1) {
                        errors.add(where + Message.HEALTH_TOO_PRECISE.formatted(field.label(), plainNumber(value)));
                    } else {
                        values.put(field.key(), value);
                    }
                }
                if (values.isEmpty() && errors.size() == before) {
                    errors.add(where + Message.HEALTH_NO_VALUE);
                }
                // A blood pressure is one reading of two numbers; half of it means nothing to the doctor.
                if (values.containsKey("systolic") != values.containsKey("diastolic")) {
                    errors.add(where + Message.HEALTH_PRESSURE_PAIR);
                } else if (values.containsKey("systolic")
                        && values.get("systolic").compareTo(values.get("diastolic")) <= 0) {
                    errors.add(where + Message.HEALTH_PRESSURE_ORDER);
                }
                if (resident != null && measured != null) {
                    if (!seen.add(resident + "|" + measured)) {
                        errors.add(where + Message.HEALTH_DUPLICATE_FILE.formatted(residents.get(resident), measured.format(SHOWN)));
                    } else if (health.exists(connection, resident, measured)) {
                        errors.add(where + Message.HEALTH_DUPLICATE_SAVED.formatted(residents.get(resident), measured.format(SHOWN)));
                    }
                }
                if (errors.size() == before) {
                    readings.add(new Reading(line, resident, measured, values));
                }
            }
            if (!errors.isEmpty()) {
                throw new RowErrors(errors);
            }
            var alerts = new LinkedHashMap<Integer, List<String>>();
            for (var reading : readings) {
                health.insert(connection, reading.resident(), nurse.id(), reading.values(), reading.measured(), source);
                var flags = HealthThresholds.flags(new LinkedHashMap<String, Object>(reading.values()));
                if (!flags.isEmpty()) {
                    var parts = new ArrayList<String>();
                    for (Field field : FIELDS) {
                        if (flags.containsKey(field.key())) {
                            parts.add(field.label() + " " + plainNumber(reading.values().get(field.key())) + " " + field.unit());
                        }
                    }
                    alerts.computeIfAbsent(reading.resident(), key -> new ArrayList<>())
                            .add(String.join(", ", parts) + " lúc " + reading.measured().format(SHOWN));
                }
            }
            for (var alert : alerts.entrySet()) {
                String body = Message.NOTICE_HEALTH_ALERT_BODY.formatted(residents.get(alert.getKey()), nurse.fullName(),
                        String.join("\n- ", alert.getValue()));
                Integer doctor = health.nextExamDoctor(connection, alert.getKey());
                if (doctor != null) {
                    health.notifyUser(connection, doctor, Message.NOTICE_HEALTH_ALERT, body);
                } else {
                    health.notifyDoctors(connection, Message.NOTICE_HEALTH_ALERT, body);
                }
            }
            return new int[] {readings.size(), alerts.size()};
        });
    }

    /** dd/MM/yyyy HH:mm, yyyy-MM-dd HH:mm, or an Excel date serial number such as 46365.5. Null when unreadable. */
    private static LocalDateTime time(String text) {
        if (text.isEmpty()) {
            return null;
        }
        for (var format : TIME_FORMATS) {
            try {
                return LocalDateTime.parse(text, format).truncatedTo(ChronoUnit.MINUTES);
            } catch (DateTimeParseException ignored) {
                // Try the next format.
            }
        }
        try {
            double serial = Double.parseDouble(text);
            if (serial > 30000 && serial < 80000) {
                long minutes = Math.round(serial * 24 * 60);
                return LocalDate.of(1899, 12, 30).atStartOfDay().plusMinutes(minutes);
            }
        } catch (NumberFormatException ignored) {
            // Not a serial number either.
        }
        return null;
    }

    private static String cell(List<String> row, int column) {
        return column < row.size() && row.get(column) != null ? row.get(column).strip() : "";
    }

    private static String plain(String text) {
        return Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replace('đ', 'd').replaceAll("\\s+", " ").strip();
    }

    private static String plainNumber(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private static void requireNurse(Account account) {
        if (!MedicationService.isNurse(account)) {
            throw new SecurityException();
        }
    }
}

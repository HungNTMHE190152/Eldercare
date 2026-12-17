package com.eldercare.service;

import com.eldercare.dto.EquipmentDetails;
import com.eldercare.model.Account;
import com.eldercare.model.Role;
import com.eldercare.repository.EquipmentRepository;
import com.eldercare.utils.SpreadsheetReader;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Validates a complete equipment spreadsheet before writing any rows. */
public final class EquipmentImportService {
    public static final int MAX_BYTES = 2 * 1024 * 1024;
    public static final int MAX_ROWS = 500;
    private static final List<String> TEMPLATE_HEADERS = List.of(
            "Tên thiết bị", "Nhóm thiết bị", "Hãng", "Model", "Số serial", "Ngày mua", "Hạn bảo hành");

    private static final List<String> REQUIRED_HEADERS = List.of(
            "tenthietbi", "nhomthietbi", "hang", "model", "soserial", "ngaymua", "hanbaohanh");
    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            DateTimeFormatter.ofPattern("d/M/uuuu"), DateTimeFormatter.ofPattern("d-M-uuuu"),
            DateTimeFormatter.ISO_LOCAL_DATE);
    private static final Pattern HEADER_SEPARATORS = Pattern.compile("[^a-z0-9]+");

    private final EquipmentRepository equipment;

    public EquipmentImportService(EquipmentRepository equipment) {
        this.equipment = Objects.requireNonNull(equipment);
    }

    /** Minimal, dependency-free .xlsx workbook with the expected import columns. */
    public static byte[] xlsxTemplate() {
        StringBuilder header = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                .append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData><row r=\"1\">");
        for (int index = 0; index < TEMPLATE_HEADERS.size(); index++) {
            header.append("<c r=\"").append((char) ('A' + index)).append("1\" t=\"inlineStr\"><is><t>")
                    .append(xml(TEMPLATE_HEADERS.get(index))).append("</t></is></c>");
        }
        header.append("</row></sheetData></worksheet>");
        try (var output = new ByteArrayOutputStream(); var zip = new ZipOutputStream(output, StandardCharsets.UTF_8)) {
            entry(zip, "[Content_Types].xml", """
                    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                      <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                      <Default Extension="xml" ContentType="application/xml"/>
                      <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                      <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
                    </Types>
                    """);
            entry(zip, "_rels/.rels", """
                    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                      <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
                    </Relationships>
                    """);
            entry(zip, "xl/workbook.xml", """
                    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                      <sheets><sheet name="Danh sách thiết bị" sheetId="1" r:id="rId1"/></sheets>
                    </workbook>
                    """);
            entry(zip, "xl/_rels/workbook.xml.rels", """
                    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                      <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
                    </Relationships>
                    """);
            entry(zip, "xl/worksheets/sheet1.xml", header.toString());
            zip.finish();
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Không tạo được file mẫu thiết bị.", exception);
        }
    }

    private static void entry(ZipOutputStream zip, String name, String contents) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(contents.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static String xml(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }

    public int importFile(Account actor, String fileName, byte[] content) throws SQLException {
        if (actor.role() != Role.MANAGER) {
            throw new SecurityException();
        }
        String safeName = fileName == null ? "" : fileName.replaceAll(".*[/\\\\]", "").strip();
        String lowerName = safeName.toLowerCase(Locale.ROOT);
        if (!lowerName.endsWith(".xlsx") && !lowerName.endsWith(".csv")) {
            throw new IllegalArgumentException("Chỉ nhận file Excel (.xlsx) hoặc CSV.");
        }
        if (content == null || content.length == 0 || content.length > MAX_BYTES) {
            throw new IllegalArgumentException("File thiết bị phải có dữ liệu và không vượt quá 2 MB.");
        }

        List<List<String>> rows;
        try {
            rows = SpreadsheetReader.read(safeName, content);
        } catch (IOException | RuntimeException exception) {
            throw new IllegalArgumentException("Không đọc được file. Hãy dùng file .xlsx hoặc CSV theo mẫu.");
        }
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("File Excel chưa có dòng tiêu đề.");
        }

        Map<String, Integer> columns = columns(rows.getFirst());
        var items = new ArrayList<EquipmentDetails>();
        var errors = new ArrayList<String>();
        var serials = new HashSet<String>();
        int dataRows = 0;
        for (int index = 1; index < rows.size(); index++) {
            List<String> row = rows.get(index);
            if (row.stream().allMatch(value -> clean(value).isEmpty())) {
                continue;
            }
            dataRows++;
            if (dataRows > MAX_ROWS) {
                throw new IllegalArgumentException("File vượt quá giới hạn " + MAX_ROWS + " thiết bị.");
            }
            int line = index + 1;
            String name = cell(row, columns, "tenthietbi");
            String category = cell(row, columns, "nhomthietbi");
            String manufacturer = cell(row, columns, "hang");
            String model = cell(row, columns, "model");
            String serial = cell(row, columns, "soserial");
            LocalDate purchaseDate = parseDate(cell(row, columns, "ngaymua"), line, "Ngày mua", errors);
            LocalDate warrantyExpiry = parseDate(cell(row, columns, "hanbaohanh"), line, "Hạn bảo hành", errors);

            if (name.isEmpty()) errors.add("Dòng " + line + ": thiếu tên thiết bị.");
            else if (name.length() > 149) errors.add("Dòng " + line + ": tên thiết bị phải dưới 150 ký tự.");
            if (category.isEmpty()) errors.add("Dòng " + line + ": thiếu nhóm thiết bị.");
            else if (category.length() > 80) errors.add("Dòng " + line + ": nhóm thiết bị vượt quá 80 ký tự.");
            if (manufacturer.length() > 120) errors.add("Dòng " + line + ": hãng vượt quá 120 ký tự.");
            if (model.length() > 120) errors.add("Dòng " + line + ": model vượt quá 120 ký tự.");
            if (serial.length() > 100) errors.add("Dòng " + line + ": số serial vượt quá 100 ký tự.");
            if (!serial.isEmpty() && !serials.add(serial.toLowerCase(Locale.ROOT))) {
                errors.add("Dòng " + line + ": số serial bị lặp trong file.");
            }
            if (purchaseDate != null && warrantyExpiry != null && warrantyExpiry.isBefore(purchaseDate)) {
                errors.add("Dòng " + line + ": hạn bảo hành trước ngày mua.");
            }

            if (!name.isEmpty() && name.length() <= 149 && !category.isEmpty() && category.length() <= 80
                    && manufacturer.length() <= 120 && model.length() <= 120 && serial.length() <= 100
                    && (purchaseDate == null || warrantyExpiry == null || !warrantyExpiry.isBefore(purchaseDate))) {
                items.add(new EquipmentDetails(name, category, emptyToNull(manufacturer), emptyToNull(model),
                        emptyToNull(serial), purchaseDate, warrantyExpiry, null, null, "AVAILABLE"));
            }
        }

        if (!errors.isEmpty()) {
            int shown = Math.min(errors.size(), 20);
            String details = String.join("\n", errors.subList(0, shown));
            if (errors.size() > shown) details += "\n... và " + (errors.size() - shown) + " lỗi khác.";
            throw new IllegalArgumentException("File chưa được nhập do có lỗi:\n" + details);
        }
        if (items.isEmpty()) {
            throw new IllegalArgumentException("File không có dòng thiết bị nào để nhập.");
        }
        return equipment.importBatch(actor, items);
    }

    private static Map<String, Integer> columns(List<String> header) {
        var found = new HashMap<String, Integer>();
        for (int index = 0; index < header.size(); index++) {
            found.put(canonicalHeader(header.get(index)), index);
        }
        var missing = new ArrayList<String>();
        for (String expected : REQUIRED_HEADERS) {
            if (!found.containsKey(expected)) missing.add(expected);
        }
        if (!missing.isEmpty()) {
            throw new IllegalArgumentException("Sai tiêu đề file. Hãy tải và dùng đúng mẫu Excel thiết bị.");
        }
        return found;
    }

    private static LocalDate parseDate(String value, int line, String label, List<String> errors) {
        if (value.isEmpty()) return null;
        try {
            if (value.matches("[0-9]+(?:\\.[0-9]+)?")) {
                long excelDays = new BigDecimal(value).setScale(0, RoundingMode.FLOOR).longValueExact();
                if (excelDays < 1 || excelDays > 2_958_465) throw new DateTimeParseException("out of range", value, 0);
                return LocalDate.of(1899, 12, 30).plusDays(excelDays);
            }
            for (DateTimeFormatter format : DATE_FORMATS) {
                try {
                    return LocalDate.parse(value, format);
                } catch (DateTimeParseException ignored) {
                    // Try the next accepted date format.
                }
            }
        } catch (ArithmeticException | DateTimeParseException ignored) {
            // Report the spreadsheet line and field below.
        }
        errors.add("Dòng " + line + ": " + label + " không hợp lệ (dùng YYYY-MM-DD hoặc dd/MM/yyyy).");
        return null;
    }

    private static String cell(List<String> row, Map<String, Integer> columns, String column) {
        int index = columns.get(column);
        return index < row.size() ? clean(row.get(index)) : "";
    }

    private static String clean(String value) {
        return value == null ? "" : value.strip();
    }

    private static String emptyToNull(String value) {
        return value.isEmpty() ? null : value;
    }

    private static String normalizeHeader(String value) {
        String ascii = Normalizer.normalize(clean(value).toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replace('đ', 'd').replace('Đ', 'd').replaceAll("\\p{M}+", "");
        return HEADER_SEPARATORS.matcher(ascii).replaceAll("");
    }

    private static String canonicalHeader(String value) {
        return switch (normalizeHeader(value)) {
            case "hangsanxuat", "nhasanxuat", "manufacturer", "brand" -> "hang";
            case "modelthietbi" -> "model";
            case "serial", "maserial", "serialnumber" -> "soserial";
            case "ngaynhap", "ngaymua" -> "ngaymua";
            case "baohanhden", "warranty", "warrantyexpiry" -> "hanbaohanh";
            case "status" -> "trangthai";
            case "equipmentname", "name" -> "tenthietbi";
            case "category" -> "nhomthietbi";
            default -> normalizeHeader(value);
        };
    }

    private static String normalize(String value) {
        return normalizeHeader(value);
    }

}

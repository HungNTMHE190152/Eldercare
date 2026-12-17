package com.eldercare.utils;

import com.eldercare.constants.Message;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import net.sourceforge.tess4j.Tesseract;
import net.sourceforge.tess4j.TesseractException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.form.PDAcroForm;
import org.apache.pdfbox.pdmodel.interactive.form.PDCheckBox;
import org.apache.pdfbox.pdmodel.interactive.form.PDField;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extracts structured resident profile, medical history, and baseline vitals from Vietnamese health certificates
 * (Mau 03 - Giay kham suc khoe, discharge summaries, or lab images) using Apache PDFBox for machine-generated PDFs
 * and offline Tesseract OCR (Vietnamese + English) for images and scanned PDFs.
 */
public final class MedicalFormParser {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int MAX_OCR_PDF_PAGES = 4;
    private static final float OCR_RENDER_DPI = 250f;
    private static final List<String> TESSDATA_FILES = List.of("vie.traineddata", "eng.traineddata");
    private static final Object TESSDATA_LOCK = new Object();
    private static volatile Path cachedTessdataDir;
    private static final Pattern TWELVE_DIGITS = Pattern.compile("\\b([0-9]{12})\\b");
    private static final Pattern DMY_DATE = Pattern.compile("([0-3]?[0-9])\\s*[/\\-.]\\s*(0?[1-9]|1[0-2])\\s*[/\\-.]\\s*((?:19|20)[0-9]{2})");
    private static final Pattern ISO_DATE = Pattern.compile("((?:19|20)[0-9]{2})\\s*[-/]\\s*(0?[1-9]|1[0-2])\\s*[-/]\\s*([0-3]?[0-9])");
    private static final Pattern PULSE = Pattern.compile("(?i)Mach\\s*[:=\\s]*([0-9]{2,3})");
    private static final Pattern GLUCOSE = Pattern.compile("(?i)(?:Duong\\s*mau|Duong\\s*huyet|Glucose)[^:\\r\\n]{0,28}?[:=\\s]+([0-9]+(?:[.,][0-9]+)?)\\s*(mmol\\s*/\\s*l|mg\\s*/\\s*dl)?");
    private static final Pattern HEIGHT_CM = Pattern.compile("(?i)Chieu\\s*cao\\s*[:=\\s]*([0-9]{2,3}(?:[.,][0-9]+)?)");
    private static final Pattern WEIGHT_KG = Pattern.compile("(?i)Can\\s*nang\\s*[:=\\s]*([0-9]{2,3}(?:[.,][0-9]+)?)");

    public record Vitals(
            BigDecimal heartRate,
            BigDecimal systolicBp,
            BigDecimal diastolicBp,
            BigDecimal bloodGlucose,
            BigDecimal heightCm,
            BigDecimal weightKg
    ) {
        public boolean hasHealthRecordMetrics() {
            return heartRate != null || systolicBp != null || diastolicBp != null || bloodGlucose != null;
        }

        public String summary() {
            var parts = new ArrayList<String>();
            if (heartRate != null) {
                parts.add("Mạch " + stripTrailingZeros(heartRate) + " lần/phút");
            }
            if (systolicBp != null && diastolicBp != null) {
                parts.add("Huyết áp " + stripTrailingZeros(systolicBp) + "/" + stripTrailingZeros(diastolicBp) + " mmHg");
            }
            if (bloodGlucose != null) {
                parts.add("Đường huyết " + stripTrailingZeros(bloodGlucose) + " mg/dL");
            }
            if (heightCm != null) {
                parts.add("Cao " + stripTrailingZeros(heightCm) + " cm");
            }
            if (weightKg != null) {
                parts.add("Nặng " + stripTrailingZeros(weightKg) + " kg");
            }
            return String.join(" · ", parts);
        }

        public Map<String, BigDecimal> toHealthValues() {
            var map = new LinkedHashMap<String, BigDecimal>();
            if (heartRate != null) map.put("heart", heartRate);
            if (systolicBp != null) map.put("systolic", systolicBp);
            if (diastolicBp != null) map.put("diastolic", diastolicBp);
            if (bloodGlucose != null) map.put("glucose", bloodGlucose);
            return map;
        }
    }

    public record ExtractedMedicalProfile(
            String fullName,
            String citizenId,
            String dateOfBirth,
            String gender,
            String address,
            String history,
            String allergies,
            String care,
            Vitals vitals,
            String vitalsSummary,
            String extractorUsed,
            String notice
    ) {
        public Map<String, Object> toMap() {
            var out = new LinkedHashMap<String, Object>();
            out.put("fullName", fullName);
            out.put("citizenId", citizenId);
            out.put("dateOfBirth", dateOfBirth);
            out.put("gender", gender);
            out.put("address", address);
            out.put("history", history);
            out.put("allergies", allergies);
            out.put("care", care);
            out.put("vitalsSummary", vitalsSummary);
            out.put("extractorUsed", extractorUsed);
            out.put("notice", notice);
            var v = new LinkedHashMap<String, Object>();
            if (vitals != null) {
                v.put("heartRate", vitals.heartRate());
                v.put("systolicBp", vitals.systolicBp());
                v.put("diastolicBp", vitals.diastolicBp());
                v.put("bloodGlucose", vitals.bloodGlucose());
                v.put("heightCm", vitals.heightCm());
                v.put("weightKg", vitals.weightKg());
            }
            out.put("vitals", v);
            return out;
        }
    }

    public ExtractedMedicalProfile parse(byte[] bytes) throws IOException {
        if (bytes == null || bytes.length == 0 || bytes.length > AdmissionDocuments.MAX_SIZE) {
            throw new IllegalArgumentException(Message.PDF_ONLY.formatted(AdmissionDocuments.MAX_MEGABYTES));
        }
        String ext = AdmissionDocuments.detectExtension(bytes);
        if (ext == null) {
            throw new IllegalArgumentException(Message.PDF_ONLY.formatted(AdmissionDocuments.MAX_MEGABYTES));
        }
        if (".pdf".equals(ext)) {
            return readPdf(bytes, true);
        }
        return ocrImageBytes(bytes, ext);
    }

    private ExtractedMedicalProfile ocrImageBytes(byte[] imageBytes, String ext) throws IOException {
        BufferedImage img = ImageIO.read(new ByteArrayInputStream(imageBytes));
        if (img == null) {
            throw new IllegalStateException("Không đọc được định dạng ảnh " + ext.toUpperCase(Locale.ROOT)
                    + " cho OCR. Vui lòng chuyển sang JPG, PNG hoặc PDF.");
        }
        BufferedImage prepared = normalizeForOcr(img);
        try {
            String text = newTesseract().doOCR(prepared);
            return extractFromText(text, "TESSERACT_OCR");
        } catch (TesseractException ex) {
            throw new IOException("Lỗi OCR khi đọc ảnh: " + ex.getMessage(), ex);
        }
    }

    private static BufferedImage normalizeForOcr(BufferedImage src) {
        int w = src.getWidth();
        int h = src.getHeight();
        // Upscale low-resolution photos slightly so Vietnamese diacritics read cleanly in Tesseract.
        double scale = w < 1200 ? Math.min(2.0, 1400.0 / Math.max(1, w)) : 1.0;
        int targetW = Math.max(1, (int) Math.round(w * scale));
        int targetH = Math.max(1, (int) Math.round(h * scale));
        if (scale == 1.0 && src.getType() == BufferedImage.TYPE_INT_RGB) {
            return src;
        }
        BufferedImage out = new BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING, java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(java.awt.Color.WHITE);
        g.fillRect(0, 0, targetW, targetH);
        g.drawImage(src, 0, 0, targetW, targetH, null);
        g.dispose();
        return out;
    }

    private static Tesseract newTesseract() throws IOException {
        Path tessdataDir = resolveTessdataDir();
        Tesseract t = new Tesseract();
        t.setDatapath(tessdataDir.toString());
        t.setLanguage("vie+eng");
        t.setPageSegMode(3);
        return t;
    }

    private static Path resolveTessdataDir() throws IOException {
        Path cached = cachedTessdataDir;
        if (cached != null && hasRequiredTessdata(cached)) {
            return cached;
        }
        synchronized (TESSDATA_LOCK) {
            if (cachedTessdataDir != null && hasRequiredTessdata(cachedTessdataDir)) {
                return cachedTessdataDir;
            }
            for (String envVar : List.of("ELDERCARE_TESSDATA_DIR", "TESSDATA_PREFIX")) {
                String raw = System.getenv(envVar);
                if (raw != null && !raw.isBlank()) {
                    Path candidate = Path.of(raw.trim());
                    if (hasRequiredTessdata(candidate)) {
                        cachedTessdataDir = candidate;
                        return candidate;
                    }
                }
            }
            Path targetDir = Path.of(System.getProperty("java.io.tmpdir"), "eldercare-tessdata");
            Files.createDirectories(targetDir);
            for (String file : TESSDATA_FILES) {
                Path dest = targetDir.resolve(file);
                if (!Files.isRegularFile(dest) || Files.size(dest) == 0L) {
                    try (InputStream in = MedicalFormParser.class.getClassLoader()
                            .getResourceAsStream("tessdata/" + file)) {
                        if (in == null) {
                            throw new IOException("Thiếu model OCR tessdata/" + file + " trong tài nguyên ứng dụng.");
                        }
                        Files.copy(in, dest, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
            cachedTessdataDir = targetDir;
            return targetDir;
        }
    }

    private static boolean hasRequiredTessdata(Path dir) {
        if (!Files.isDirectory(dir)) {
            return false;
        }
        for (String file : TESSDATA_FILES) {
            if (!Files.isRegularFile(dir.resolve(file))) {
                return false;
            }
        }
        return true;
    }

    public static ExtractedMedicalProfile parseWithPdfBox(byte[] pdfBytes) throws IOException {
        return readPdf(pdfBytes, false);
    }

    private static ExtractedMedicalProfile readPdf(byte[] pdfBytes, boolean allowOcr) throws IOException {
        var acroValues = new LinkedHashMap<String, String>();
        StringBuilder combined = new StringBuilder();
        int scanned = 0;
        boolean skipped = false;
        try (PDDocument doc = Loader.loadPDF(pdfBytes)) {
            PDAcroForm form = doc.getDocumentCatalog().getAcroForm();
            if (form != null) {
                for (PDField field : form.getFieldTree()) {
                    String name = field.getFullyQualifiedName();
                    if (field instanceof PDCheckBox cb) {
                        if (cb.isChecked()) {
                            acroValues.put(name, "Có");
                        }
                    } else {
                        String val = cleanValue(field.getValueAsString());
                        if (!val.isEmpty()) {
                            acroValues.put(name, val);
                        }
                    }
                }
            }
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            String textLayer = stripper.getText(doc);
            boolean imageOnly = textLayer.isBlank();
            combined.append(textLayer).append('\n');
            PDFRenderer renderer = new PDFRenderer(doc);
            Tesseract ocr = null;
            for (int index = 0; allowOcr && index < doc.getNumberOfPages(); index++) {
                // Read the text layer once, then look for pages containing a scan,
                // including pages with a selectable number or a short header.
                var page = doc.getPage(index);
                var resources = page.getResources();
                if (resources == null) continue;
                boolean scan = false;
                for (var name : resources.getXObjectNames()) {
                    if (resources.getXObject(name) instanceof org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject img
                            && (Math.max(img.getWidth(), img.getHeight()) >= 800 || imageOnly)) {
                        scan = true;
                        break;
                    }
                }
                if (!scan) continue;
                if (scanned >= MAX_OCR_PDF_PAGES) {
                    skipped = true;
                    continue;
                }
                if (ocr == null) ocr = newTesseract();
                var box = page.getCropBox();
                float dpi = Math.min(OCR_RENDER_DPI, 72f * 3600 / Math.max(box.getWidth(), box.getHeight()));
                BufferedImage image = renderer.renderImageWithDPI(index, dpi, ImageType.RGB);
                try {
                    combined.append(ocr.doOCR(image)).append('\n');
                    scanned++;
                } catch (TesseractException ex) {
                    throw new IOException("Không đọc được trang " + (index + 1), ex);
                } finally {
                    image.flush();
                }
            }
        }
        acroValues.forEach((k, v) -> combined.append(k).append(": ").append(v).append('\n'));
        var result = extractFromText(combined.toString(), scanned == 0 ? "PDFBOX_TEXT" : "TESSERACT_OCR");
        if (!skipped) return result;
        return new ExtractedMedicalProfile(result.fullName(), result.citizenId(), result.dateOfBirth(), result.gender(),
                result.address(), result.history(), result.allergies(), result.care(), result.vitals(), result.vitalsSummary(),
                result.extractorUsed(), "Chỉ quét " + MAX_OCR_PDF_PAGES + " trang ảnh đầu tiên. Hãy kiểm tra các trang còn lại. " + result.notice());
    }

    public static ExtractedMedicalProfile extractFromText(String rawText) {
        return extractFromText(rawText, "PDFBOX_TEXT");
    }

    public static ExtractedMedicalProfile extractFromText(String rawText, String extractorUsed) {
        String text = rawText == null ? "" : rawText.replace('\u00A0', ' ');
        String[] origLines = text.split("\\R");
        String[] asciiLines = new String[origLines.length];
        for (int i = 0; i < origLines.length; i++) {
            asciiLines[i] = stripAccents(origLines[i]);
        }
        String asciiText = String.join("\n", asciiLines);

        String fullName = matchAfterAsciiLabel(origLines, asciiLines, "^\\s*(?:1\\.?\\s*)?Ho\\s+va\\s+ten[^:]*:");
        String dobLine = matchAfterAsciiLabel(origLines, asciiLines, "^\\s*(?:3\\.?\\s*)?Ngay(?:\\s+thang\\s+nam)?\\s+sinh\\s*:");
        String dob = normalizeDate(dobLine.replaceAll("(?i)\\(Tu[ổo]i.*", ""));
        String cccdLine = matchAfterAsciiLabel(origLines, asciiLines, "^\\s*(?:4\\.?\\s*)?So\\s+CCCD[^:]*:");
        String citizenId = extractCccd(cccdLine);
        if (citizenId.isEmpty()) {
            citizenId = extractCccd(text);
        }
        String genderLine = matchAfterAsciiLabel(origLines, asciiLines, "^\\s*(?:2\\.?\\s*)?Gi[od]i\\s+tinh\\s*:");
        String gender = detectCheckedGender(genderLine);
        String address = cleanAddressLine(matchAfterAsciiLabel(origLines, asciiLines, "^\\s*(?:10\\.?\\s*)?Noi\\s+o\\s+hien\\s+tai\\s*:"));
        String bloodType = cleanValue(matchAfterLabel(asciiText, "(?im)(?:9\\.?\\s*)?Nhom\\s+mau\\s*:\\s*([^(\\r\\n]+)"));
        String familyHistory = matchAfterAsciiLabel(origLines, asciiLines, "Neu\\s+[“\"']?co[”\"']?,\\s*de\\s+nghi\\s+ghi\\s+cu\\s+the\\s+ten\\s+benh\\s*:");
        if (familyHistory.isEmpty()) {
            familyHistory = matchAfterAsciiLabel(origLines, asciiLines, "^\\s*Tien\\s+su\\s+gia\\s+dinh\\s*:");
        }

        var diseases = extractCheckedDiseases(text);
        String meds = extractMedicationSection(text);
        String allergies = matchAfterAsciiLabel(origLines, asciiLines, "^\\s*(?:[-*]\\s*)?Di\\s+ung[^:]*:")
                .replaceAll("(?iu)^d[ịi]\\s*[ứu]ng\\s*", "");
        String careNotes = matchAfterAsciiLabel(origLines, asciiLines, "^\\s*(?:Ghi\\s*chu|Luu\\s*y)\\s*cham\\s*soc\\s*:");
        String conclusion = cleanValue(matchAfterAsciiLabel(origLines, asciiLines, "(?:1\\.?\\s*)?Tinh\\s+trang\\s+suc\\s+khoe[^:]*:"));
        String healthClass = cleanValue(matchAfterAsciiLabel(origLines, asciiLines, "(?:2\\.?\\s*)?Phan\\s+loai\\s+suc\\s+khoe[^:]*:"));
        String fullConclusion = !conclusion.isEmpty() && !healthClass.isEmpty()
                ? conclusion + " · Phân loại: " + healthClass
                : !conclusion.isEmpty() ? conclusion
                : !healthClass.isEmpty() ? "Phân loại: " + healthClass : "";

        BigDecimal hr = extractSingleNumber(asciiText, PULSE, 20, 250, 0);
        BigDecimal[] bp = extractBloodPressure(asciiText);
        BigDecimal glu = extractGlucose(asciiText);
        BigDecimal h = extractSingleNumber(asciiText, HEIGHT_CM, 60, 240, 1);
        BigDecimal w = extractSingleNumber(asciiText, WEIGHT_KG, 15, 250, 1);
        Vitals vitals = new Vitals(hr, bp[0], bp[1], glu, h, w);

        String history = composeMedicalHistory(bloodType, familyHistory, diseases, meds, "", fullConclusion);
        String vitalsSummary = vitals.summary();
        String care = joinNonBlank(careNotes, meds.isEmpty() ? "" : "Thuốc đang dùng: " + meds);

        boolean hasAnyData = !fullName.isEmpty() || !dob.isEmpty() || !citizenId.isEmpty()
                || !history.isEmpty() || !vitalsSummary.isEmpty() || !allergies.isEmpty() || !care.isEmpty()
                || !address.isEmpty() || !gender.isEmpty();
        boolean isOcr = "TESSERACT_OCR".equals(extractorUsed);
        String notice;
        if (!hasAnyData) {
            notice = isOcr
                    ? "Đã quét bằng Tesseract OCR nhưng không nhận diện được trường điền sẵn (do ảnh mờ hoặc chữ viết tay). Vui lòng nhập trực tiếp bên dưới."
                    : "Không phát hiện dữ liệu text điền sẵn trong file PDF. Vui lòng nhập trực tiếp bên dưới.";
        } else {
            notice = isOcr
                    ? "Đã quét tự động bằng OCR Tiếng Việt (Tesseract). Vui lòng kiểm tra lại chính tả và chỉ số trước khi gửi."
                    : "Đã trích xuất tự động nội dung PDF. Vui lòng kiểm tra lại và bổ sung nếu có.";
        }
        if (glu == null && GLUCOSE.matcher(asciiText).find()) {
            notice += " Không xác định được giá trị hoặc đơn vị đường huyết. Hãy đối chiếu bản gốc.";
        }
        return new ExtractedMedicalProfile(
                fullName, citizenId, dob, gender, address, history, allergies, care,
                vitals, vitalsSummary, extractorUsed, notice);
    }

    private static String composeMedicalHistory(
            String bloodType,
            String familyHistory,
            List<String> diseases,
            String currentMeds,
            String clinicalSummary,
            String conclusion
    ) {
        var lines = new ArrayList<String>();
        if (!bloodType.isEmpty()) {
            lines.add("Nhóm máu: " + bloodType);
        }
        if (!familyHistory.isEmpty()) {
            lines.add("Tiền sử gia đình: " + familyHistory);
        }
        if (diseases != null && !diseases.isEmpty()) {
            lines.add("Tiền sử bệnh bản thân: " + String.join(", ", diseases));
        }
        if (!currentMeds.isEmpty()) {
            lines.add("Đang điều trị / thuốc: " + currentMeds);
        }
        if (!clinicalSummary.isEmpty()) {
            lines.add("Lâm sàng / cận lâm sàng: " + clinicalSummary);
        }
        if (!conclusion.isEmpty()) {
            lines.add("Kết luận sức khỏe: " + conclusion);
        }
        return String.join("\n", lines);
    }

    private static String matchAfterLabel(String text, String pattern) {
        Matcher m = Pattern.compile(pattern).matcher(text);
        return m.find() ? cleanValue(m.group(1)) : "";
    }

    private static String matchAfterAsciiLabel(String[] origLines, String[] asciiLines, String asciiLabelPattern) {
        Pattern p = Pattern.compile("(?i)" + asciiLabelPattern);
        for (int i = 0; i < asciiLines.length; i++) {
            Matcher m = p.matcher(asciiLines[i]);
            if (m.find()) {
                int end = m.end();
                String orig = origLines[i];
                String rawValue = end <= orig.length() ? orig.substring(end) : "";
                String cleaned = cleanValue(rawValue);
                if (!cleaned.isEmpty()) {
                    return cleaned;
                }
            }
        }
        return "";
    }

    private static String stripAccents(String input) {
        if (input == null || input.isEmpty()) {
            return "";
        }
        String decomposed = Normalizer.normalize(input, Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{M}", "")
                .replace('đ', 'd')
                .replace('Đ', 'D');
    }

    private static String cleanValue(String raw) {
        if (raw == null) {
            return "";
        }
        String s = raw.replaceAll("[\\.…_\\-]{3,}", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (s.equalsIgnoreCase("null") || s.equalsIgnoreCase("n/a") || s.equals(";") || s.equals(":")) {
            return "";
        }
        return s.replaceAll("^[,;:.\\s]+|[,;:.\\s]+$", "").trim();
    }

    private static String cleanAddressLine(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String cleaned = raw
                .replaceAll("(?i)Tỉnh/\\s*thành\\s*:", "")
                .replaceAll("(?i)phường/\\s*xã\\s*:", ", ")
                .replaceAll("(?i)số nhà/\\s*thôn/\\s*xóm\\s*:?", ", ")
                .replaceAll("[\\.…_]{2,}", " ")
                .replaceAll("\\s*,\\s*,+", ", ")
                .replaceAll("\\s+", " ")
                .replaceAll("^[\\s,;]+|[\\s,;]+$", "");
        return cleaned.length() <= 2 ? "" : cleaned;
    }

    private static String detectCheckedGender(String line) {
        if (line == null || line.isBlank()) {
            return "";
        }
        if (line.matches(".*(?:[✓✔☑☒]|\\[[xX✓✔]\\])\\s*Nam.*") || line.matches(".*Nam\\s*(?:[✓✔☑☒]|\\[[xX✓✔]\\]).*")) {
            return "Nam";
        }
        if (line.matches(".*(?:[✓✔☑☒]|\\[[xX✓✔]\\])\\s*N[ữữ].*") || line.matches(".*N[ữữ]\\s*(?:[✓✔☑☒]|\\[[xX✓✔]\\]).*")) {
            return "Nữ";
        }
        boolean hasNam = line.matches("(?iu).*\\bNam\\b.*");
        boolean hasNu = line.matches("(?iu).*\\bN[ữữ]\\b.*");
        if (hasNam && !hasNu) {
            return "Nam";
        }
        if (hasNu && !hasNam) {
            return "Nữ";
        }
        return "";
    }

    private static List<String> extractCheckedDiseases(String text) {
        var found = new ArrayList<String>();
        Pattern p = Pattern.compile("(?m)^\\s*(?:[1-9]|1[0-9]|2[0-2])\\.?\\s+(.+?)\\s+(?:[✓✔☑☒xX]|\\[[xX✓✔]\\])(?:\\s*C[óo])?\\s+(?:□|☐||\\[\\s*\\])");
        Matcher m = p.matcher(text);
        while (m.find()) {
            String item = cleanValue(m.group(1));
            if (!item.isEmpty()) {
                found.add(item);
            }
        }
        return found;
    }

    private static String extractMedicationSection(String text) {
        Matcher m = Pattern.compile("(?is)liệt kê tên bệnh, các thuốc đang dùng và liều lượng\\)\\s*:\\s*([^\\n\\r]*(?:\\r?\\n[^\\n\\r]+){0,2})").matcher(text);
        if (m.find()) {
            String block = m.group(1);
            int cut = block.toLowerCase(Locale.ROOT).indexOf("b) tiền sử thai sản");
            if (cut >= 0) {
                block = block.substring(0, cut);
            }
            return cleanValue(block);
        }
        return matchAfterLabel(text, "(?im)^\\s*(?:Thu[ốo]c\\s+đang\\s+(?:d[ùu]ng|đi[ềe]u\\s+tr[ịi])|Đang\\s+đi[ềe]u\\s+tr[ịi](?:\\s*/\\s*thu[ốo]c)?)\\s*:\\s*(.+)$");
    }

    private static BigDecimal extractSingleNumber(String text, Pattern pattern, double min, double max, int scale) {
        Matcher m = pattern.matcher(text);
        if (!m.find()) {
            return null;
        }
        return parseBounded(m.group(1), min, max, scale);
    }

    private static BigDecimal[] extractBloodPressure(String text) {
        Matcher m = Pattern.compile("(?i)Huyet\\s*ap\\s*[:=\\s]*([0-9]{2,3})\\s*/\\s*([0-9]{2,3})").matcher(text);
        if (!m.find()) {
            return new BigDecimal[]{null, null};
        }
        BigDecimal sys = parseBounded(m.group(1), 50, 280, 0);
        BigDecimal dia = parseBounded(m.group(2), 25, 180, 0);
        if (sys == null || dia == null || sys.compareTo(dia) <= 0) {
            return new BigDecimal[]{null, null};
        }
        return new BigDecimal[]{sys, dia};
    }

    private static BigDecimal extractGlucose(String text) {
        Matcher m = GLUCOSE.matcher(text);
        if (!m.find()) {
            return null;
        }
        if (m.group(2) == null) return null; // Never infer the unit from the magnitude.
        if (m.group(1).length() > 16) return null;
        BigDecimal raw = new BigDecimal(m.group(1).replace(',', '.'));
        if (raw.signum() <= 0 || raw.compareTo(BigDecimal.valueOf(900)) > 0) return null;
        if (m.group(2).toLowerCase(Locale.ROOT).contains("mmol")) {
            raw = raw.multiply(new BigDecimal("18.0182"));
        }
        var normalized = raw.setScale(1, RoundingMode.HALF_UP);
        return normalized.signum() > 0 && normalized.compareTo(BigDecimal.valueOf(900)) <= 0 ? normalized : null;
    }

    private static BigDecimal boundedDecimal(JsonNode node, double min, double max, int scale) {
        if (node == null || node.isMissingNode() || node.isNull() || !node.isNumber()) {
            return null;
        }
        double val = node.asDouble();
        if (Double.isNaN(val) || val < min || val > max) {
            return null;
        }
        return BigDecimal.valueOf(val).setScale(scale, RoundingMode.HALF_UP);
    }

    private static BigDecimal parseBounded(String num, double min, double max, int scale) {
        try {
            double v = Double.parseDouble(num.trim().replace(',', '.'));
            if (v < min || v > max) {
                return null;
            }
            return BigDecimal.valueOf(v).setScale(scale, RoundingMode.HALF_UP);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static String normalizeGender(String raw) {
        String s = cleanValue(raw).toLowerCase(Locale.ROOT);
        if (s.equals("nam") || s.equals("male") || s.equals("m")) {
            return "Nam";
        }
        if (s.equals("nữ") || s.equals("nu") || s.equals("female") || s.equals("f")) {
            return "Nữ";
        }
        if (s.contains("khác")) {
            return "Khác";
        }
        return "";
    }

    private static String normalizeDate(String raw) {
        String s = cleanValue(raw);
        if (s.isEmpty()) {
            return "";
        }
        Matcher iso = ISO_DATE.matcher(s);
        if (iso.find()) {
            return validateIso(iso.group(1), iso.group(2), iso.group(3));
        }
        Matcher dmy = DMY_DATE.matcher(s);
        if (dmy.find()) {
            return validateIso(dmy.group(3), dmy.group(2), dmy.group(1));
        }
        return "";
    }

    private static String validateIso(String y, String m, String d) {
        try {
            var date = LocalDate.of(Integer.parseInt(y), Integer.parseInt(m), Integer.parseInt(d));
            return date.format(DateTimeFormatter.ISO_LOCAL_DATE);
        } catch (RuntimeException ignored) {
            return "";
        }
    }

    private static String extractCccd(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        for (String line : raw.split("\\R")) {
            Matcher exact = TWELVE_DIGITS.matcher(line);
            if (exact.find()) {
                return exact.group(1);
            }
            Matcher grouped = TWELVE_DIGITS.matcher(line.replaceAll("[ \\t]+", ""));
            if (grouped.find()) {
                return grouped.group(1);
            }
        }
        return "";
    }

    private static String joinNonBlank(String a, String b) {
        if (a.isEmpty()) return b;
        if (b.isEmpty()) return a;
        return a + "\n" + b;
    }

    public static Vitals parseVitalsJson(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            JsonNode node = MAPPER.readTree(json);
            if (!node.isObject()) {
                return null;
            }
            return new Vitals(
                    boundedDecimal(node.path("heartRate"), 20, 250, 0),
                    boundedDecimal(node.path("systolicBp"), 50, 280, 0),
                    boundedDecimal(node.path("diastolicBp"), 25, 180, 0),
                    boundedDecimal(node.path("bloodGlucose"), 0.1, 900, 1), // already in mg/dL
                    boundedDecimal(node.path("heightCm"), 60, 240, 1),
                    boundedDecimal(node.path("weightKg"), 15, 250, 1)
            );
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }

    private static String stripTrailingZeros(BigDecimal val) {
        return val.stripTrailingZeros().toPlainString();
    }
}

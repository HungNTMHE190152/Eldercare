package com.eldercare.utils;

import com.eldercare.constants.Message;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.form.PDAcroForm;
import org.apache.pdfbox.pdmodel.interactive.form.PDCheckBox;
import org.apache.pdfbox.pdmodel.interactive.form.PDField;
import org.apache.pdfbox.text.PDFTextStripper;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extracts structured resident profile, medical history, and baseline vitals from Vietnamese health certificates
 * (Mau 03 - Giay kham suc khoe, discharge summaries, or lab images) using Gemini Vision with an offline
 * Apache PDFBox fallback for machine-generated PDFs.
 */
public final class MedicalFormParser {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(12))
            .build();
    private static final String DEFAULT_MODEL = "gemini-2.5-flash";
    private static final Pattern TWELVE_DIGITS = Pattern.compile("\\b([0-9]{12})\\b");
    private static final Pattern DMY_DATE = Pattern.compile("([0-3]?[0-9])\\s*[/\\-.]\\s*(0?[1-9]|1[0-2])\\s*[/\\-.]\\s*((?:19|20)[0-9]{2})");
    private static final Pattern ISO_DATE = Pattern.compile("((?:19|20)[0-9]{2})\\s*[-/]\\s*(0?[1-9]|1[0-2])\\s*[-/]\\s*([0-3]?[0-9])");
    private static final Pattern PULSE = Pattern.compile("(?iu)M[aạ]ch\\s*[:\\s]*([0-9]{2,3})");
    private static final Pattern GLUCOSE = Pattern.compile("(?iu)(?:Đường\\s*máu|Đường\\s*huyết|Glucose)\\s*[:\\s]*([0-9]+(?:[.,][0-9]+)?)\\s*(mmol\\s*/\\s*l|mg\\s*/\\s*dl)?");
    private static final Pattern HEIGHT_CM = Pattern.compile("(?iu)Chiều\\s*cao\\s*[:\\s]*([0-9]{2,3}(?:[.,][0-9]+)?)");
    private static final Pattern WEIGHT_KG = Pattern.compile("(?iu)Cân\\s*nặng\\s*[:\\s]*([0-9]{2,3}(?:[.,][0-9]+)?)");

    private static final String GEMINI_PROMPT = """
            Bạn là trợ lý trích xuất dữ liệu y tế tiếng Việt cho viện dưỡng lão ElderCare.
            Hãy đọc kỹ tài liệu (Giấy khám sức khỏe Mẫu số 03, giấy ra viện, đơn thuốc hoặc phiếu xét nghiệm — kể cả bản scan, chữ viết tay hoặc dấu tích ô vuông Có/Không).
            Quy tắc:
            1. Chỉ trích xuất thông tin thực sự xuất hiện và đọc được; trường nào bỏ trống hoặc toàn dấu chấm `...` thì để chuỗi rỗng `""` hoặc `null`. KHÔNG tự bịa dữ liệu.
            2. Với bảng Tiền sử bản thân (22 bệnh/tình trạng) và Tiền sử gia đình: chỉ liệt kê những bệnh có ô "Có" được đánh dấu (tích ✓, X, khoanh tròn, gạch chéo). Bỏ qua các mục đánh dấu "Không" hoặc không đánh dấu.
            3. `dateOfBirth`: chuẩn hóa về dạng `yyyy-MM-dd` (ví dụ `1948-05-12`), nếu không rõ trả `""`.
            4. `gender`: chỉ chọn đúng một trong `"Nam"`, `"Nữ"`, `"Khác"`, hoặc `""`.
            5. `citizenId`: đúng 12 chữ số liền nhau (bỏ khoảng trắng/dấu gạch), nếu không đủ 12 số trả `""`.
            6. `bloodGlucoseMgDl`: nếu giấy ghi đơn vị mmol/L (hoặc số nhỏ hơn 30), hãy quy đổi sang mg/dL bằng cách nhân 18.0. Chỉ trả số thực hoặc `null`.
            7. Trả về đúng JSON theo schema đã cấu hình.
            """;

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
        String mimeType = AdmissionDocuments.contentType("doc" + ext);
        String apiKey = geminiApiKey();
        String model = env("GEMINI_MODEL", "ELDERCARE_GEMINI_MODEL");
        if (model.isEmpty()) {
            model = DEFAULT_MODEL;
        }

        if (!apiKey.isEmpty()) {
            try {
                return parseWithGemini(bytes, mimeType, apiKey, model);
            } catch (IOException | InterruptedException | RuntimeException ex) {
                if (ex instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                if (".pdf".equals(ext)) {
                    var fallback = parseWithPdfBox(bytes);
                    String note = "Gemini AI tạm thời không phản hồi (" + ex.getMessage() + "). Đã chuyển sang đọc text từ PDF bằng PDFBox.";
                    return new ExtractedMedicalProfile(
                            fallback.fullName(), fallback.citizenId(), fallback.dateOfBirth(),
                            fallback.gender(), fallback.address(), fallback.history(),
                            fallback.allergies(), fallback.care(), fallback.vitals(),
                            fallback.vitalsSummary(), fallback.extractorUsed(), note);
                }
                throw new IllegalStateException("Không thể đọc dữ liệu từ ảnh bằng Gemini AI: " + ex.getMessage());
            }
        }

        if (!".pdf".equals(ext)) {
            throw new IllegalStateException(
                    "Đọc tự động từ ảnh (JPG/PNG/WEBP) cần cấu hình GEMINI_API_KEY trong file .env. Bạn vẫn có thể đính kèm ảnh và nhập thông tin bên dưới.");
        }
        return parseWithPdfBox(bytes);
    }

    private ExtractedMedicalProfile parseWithGemini(byte[] bytes, String mimeType, String apiKey, String model)
            throws IOException, InterruptedException {
        String bodyJson = buildGeminiRequestBody(Base64.getEncoder().encodeToString(bytes), mimeType);
        String url = "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent";
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(45))
                .header("Content-Type", "application/json; charset=UTF-8")
                .header("x-goog-api-key", apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(bodyJson))
                .build();
        HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new IOException("HTTP " + resp.statusCode());
        }
        JsonNode root = MAPPER.readTree(resp.body());
        JsonNode textNode = root.path("candidates").path(0).path("content").path("parts").path(0).path("text");
        if (textNode.isMissingNode() || textNode.asText("").isBlank()) {
            throw new IOException("Gemini không trả về nội dung JSON.");
        }
        String rawJson = stripCodeFences(textNode.asText());
        JsonNode parsed = MAPPER.readTree(rawJson);
        return mapGeminiJson(parsed);
    }

    public static ExtractedMedicalProfile mapGeminiJson(JsonNode node) {
        String fullName = cleanValue(node.path("fullName").asText(""));
        String gender = normalizeGender(node.path("gender").asText(""));
        String dob = normalizeDate(node.path("dateOfBirth").asText(""));
        String citizenId = extractCccd(node.path("citizenId").asText(""));
        String address = cleanValue(node.path("address").asText(""));
        String bloodType = cleanValue(node.path("bloodType").asText(""));
        String familyHistory = cleanValue(node.path("familyHistory").asText(""));
        var diseases = new ArrayList<String>();
        if (node.path("personalDiseases").isArray()) {
            for (JsonNode d : node.path("personalDiseases")) {
                String item = cleanValue(d.asText(""));
                if (!item.isEmpty()) {
                    diseases.add(item);
                }
            }
        }
        String meds = cleanValue(node.path("currentMedications").asText(""));
        String allergies = cleanValue(node.path("allergies").asText(""));
        String clinicalSummary = cleanValue(node.path("clinicalSummary").asText(""));
        String conclusion = cleanValue(node.path("conclusion").asText(""));
        String notes = cleanValue(node.path("notes").asText(""));

        JsonNode v = node.path("vitals");
        Vitals vitals = new Vitals(
                boundedDecimal(v.path("heartRate"), 20, 250, 0),
                boundedDecimal(v.path("systolicBp"), 50, 280, 0),
                boundedDecimal(v.path("diastolicBp"), 25, 180, 0),
                normalizeGlucose(v.path("bloodGlucoseMgDl")),
                boundedDecimal(v.path("heightCm"), 60, 240, 1),
                boundedDecimal(v.path("weightKg"), 15, 250, 1)
        );
        String history = composeMedicalHistory(bloodType, familyHistory, diseases, meds, clinicalSummary, conclusion, vitals);
        String care = joinNonBlank(notes, meds.isEmpty() ? "" : "Thuốc đang dùng: " + meds);
        String vitalsSummary = vitals.summary();
        String notice = vitalsSummary.isEmpty() && history.isEmpty() && fullName.isEmpty()
                ? "Đã quét tệp bằng Gemini AI nhưng không phát hiện dữ liệu điền sẵn."
                : "Đã trích xuất tự động bằng Gemini Vision. Vui lòng kiểm tra lại các trường trước khi gửi hồ sơ.";
        return new ExtractedMedicalProfile(
                fullName, citizenId, dob, gender, address, history, allergies, care,
                vitals, vitalsSummary, "GEMINI_VISION", notice);
    }

    public static ExtractedMedicalProfile parseWithPdfBox(byte[] pdfBytes) throws IOException {
        var acroValues = new LinkedHashMap<String, String>();
        String rawText;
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
            rawText = stripper.getText(doc);
        }
        String combinedText = rawText == null ? "" : rawText;
        if (!acroValues.isEmpty()) {
            var sb = new StringBuilder(combinedText).append('\n');
            acroValues.forEach((k, v) -> sb.append(k).append(": ").append(v).append('\n'));
            combinedText = sb.toString();
        }
        return extractFromText(combinedText);
    }

    public static ExtractedMedicalProfile extractFromText(String rawText) {
        String text = rawText == null ? "" : rawText.replace('\u00A0', ' ');
        String fullName = matchAfterLabel(text, "(?im)^\\s*1\\.\\s*H[ọo]\\s+v[àa]\\s+t[êe]n[^:]*:\\s*(.+)$");
        String dobLine = matchAfterLabel(text, "(?im)^\\s*3\\.\\s*Ng[àa]y\\s+th[áa]ng\\s+n[ăa]m\\s+sinh\\s*:\\s*(.+)$");
        String dob = normalizeDate(dobLine.replaceAll("(?i)\\(Tuổi.*", ""));
        String cccdLine = matchAfterLabel(text, "(?im)^\\s*4\\.\\s*S[ốo]\\s+CCCD[^:]*:\\s*(.+)$");
        String citizenId = extractCccd(cccdLine);
        if (citizenId.isEmpty()) {
            citizenId = extractCccd(text);
        }
        String genderLine = matchAfterLabel(text, "(?im)^\\s*2\\.\\s*Gi[ớo]i\\s+t[íi]nh\\s*:\\s*(.+)$");
        String gender = detectCheckedGender(genderLine);
        String address = cleanAddressLine(matchAfterLabel(text, "(?im)^\\s*10\\.\\s*N[ơo]i\\s+[ởo]\\s+hi[ệe]n\\s+t[ạa]i\\s*:\\s*(.+)$"));
        String bloodType = cleanValue(matchAfterLabel(text, "(?im)9\\.\\s*Nh[óo]m\\s+m[áa]u\\s*:\\s*([^(\\r\\n]+)"));
        String familyHistory = cleanValue(matchAfterLabel(text, "(?im)N[ếe]u\\s+[“\"]?c[óo][”\"]?,\\s*đ[ềe]\\s+ngh[ịi]\\s+ghi\\s+c[ụu]\\s+th[ểe]\\s+t[êe]n\\s+b[ệe]nh\\s*:\\s*(.+)$"));

        var diseases = extractCheckedDiseases(text);
        String meds = extractMedicationSection(text);
        String conclusion = cleanValue(matchAfterLabel(text, "(?im)1\\.\\s*T[ìi]nh\\s+tr[ạa]ng\\s+s[ứu]c\\s+kh[ỏo]e[^:]*:\\s*(.+)$"));
        String healthClass = cleanValue(matchAfterLabel(text, "(?im)2\\.\\s*Ph[âa]n\\s+lo[ạa]i\\s+s[ứu]c\\s+kh[ỏo]e[^:]*:\\s*(.+)$"));
        String fullConclusion = joinNonBlank(conclusion, healthClass.isEmpty() ? "" : "Phân loại: " + healthClass);

        BigDecimal hr = extractSingleNumber(text, PULSE, 20, 250, 0);
        BigDecimal[] bp = extractBloodPressure(text);
        BigDecimal glu = extractGlucose(text);
        BigDecimal h = extractSingleNumber(text, HEIGHT_CM, 60, 240, 1);
        BigDecimal w = extractSingleNumber(text, WEIGHT_KG, 15, 250, 1);
        Vitals vitals = new Vitals(hr, bp[0], bp[1], glu, h, w);

        String history = composeMedicalHistory(bloodType, familyHistory, diseases, meds, "", fullConclusion, vitals);
        String vitalsSummary = vitals.summary();
        String care = meds.isEmpty() ? "" : "Thuốc đang dùng: " + meds;

        boolean hasAnyData = !fullName.isEmpty() || !dob.isEmpty() || !citizenId.isEmpty()
                || !history.isEmpty() || !vitalsSummary.isEmpty();
        String strippedMeaningful = cleanValue(text).replaceAll("\\s+", "");
        String notice;
        if (strippedMeaningful.length() < 40) {
            notice = "File PDF này là bản scan/ảnh không có lớp chữ. Hãy cấu hình GEMINI_API_KEY trong file .env để đọc bản scan & dấu tích tự động, hoặc điền trực tiếp bên dưới.";
        } else if (!hasAnyData) {
            notice = "Đã đọc được mẫu PDF (PDFBox) nhưng chưa thấy dữ liệu điền sẵn (nếu điền bằng viết tay/scan, hãy cấu hình GEMINI_API_KEY trong .env để AI đọc).";
        } else {
            notice = "Đã trích xuất nội dung có text từ PDF (PDFBox). Vui lòng kiểm tra lại và bổ sung phần viết tay (nếu có).";
        }
        return new ExtractedMedicalProfile(
                fullName, citizenId, dob, gender, address, history, "", care,
                vitals, vitalsSummary, "PDFBOX_TEXT", notice);
    }

    private static String composeMedicalHistory(
            String bloodType,
            String familyHistory,
            List<String> diseases,
            String currentMeds,
            String clinicalSummary,
            String conclusion,
            Vitals vitals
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
        String vs = vitals != null ? vitals.summary() : "";
        if (!vs.isEmpty()) {
            lines.add("Thể lực & chỉ số lúc nhập: " + vs);
        }
        if (!clinicalSummary.isEmpty()) {
            lines.add("Lâm sàng / cận lâm sàng: " + clinicalSummary);
        }
        if (!conclusion.isEmpty()) {
            lines.add("Kết luận sức khỏe: " + conclusion);
        }
        return String.join("\n", lines);
    }

    private static String buildGeminiRequestBody(String base64Data, String mimeType) throws IOException {
        ObjectNode root = MAPPER.createObjectNode();
        ArrayNode contents = root.putArray("contents");
        ObjectNode userTurn = contents.addObject();
        ArrayNode parts = userTurn.putArray("parts");
        parts.addObject().put("text", GEMINI_PROMPT);
        ObjectNode inlineData = parts.addObject().putObject("inlineData");
        inlineData.put("mimeType", mimeType);
        inlineData.put("data", base64Data);

        ObjectNode genConfig = root.putObject("generationConfig");
        genConfig.put("temperature", 0);
        genConfig.put("responseMimeType", "application/json");
        ObjectNode schema = genConfig.putObject("responseSchema");
        schema.put("type", "OBJECT");
        ObjectNode props = schema.putObject("properties");
        props.putObject("fullName").put("type", "STRING");
        props.putObject("gender").put("type", "STRING");
        props.putObject("dateOfBirth").put("type", "STRING");
        props.putObject("citizenId").put("type", "STRING");
        props.putObject("address").put("type", "STRING");
        props.putObject("bloodType").put("type", "STRING");
        props.putObject("familyHistory").put("type", "STRING");
        ObjectNode diseasesProp = props.putObject("personalDiseases");
        diseasesProp.put("type", "ARRAY");
        diseasesProp.putObject("items").put("type", "STRING");
        props.putObject("currentMedications").put("type", "STRING");
        props.putObject("allergies").put("type", "STRING");
        ObjectNode vitalsProp = props.putObject("vitals");
        vitalsProp.put("type", "OBJECT");
        ObjectNode vp = vitalsProp.putObject("properties");
        vp.putObject("heartRate").put("type", "NUMBER").put("nullable", true);
        vp.putObject("systolicBp").put("type", "NUMBER").put("nullable", true);
        vp.putObject("diastolicBp").put("type", "NUMBER").put("nullable", true);
        vp.putObject("bloodGlucoseMgDl").put("type", "NUMBER").put("nullable", true);
        vp.putObject("heightCm").put("type", "NUMBER").put("nullable", true);
        vp.putObject("weightKg").put("type", "NUMBER").put("nullable", true);
        props.putObject("clinicalSummary").put("type", "STRING");
        props.putObject("conclusion").put("type", "STRING");
        props.putObject("notes").put("type", "STRING");

        return MAPPER.writeValueAsString(root);
    }

    private static String stripCodeFences(String text) {
        String s = text.trim();
        if (s.startsWith("```")) {
            s = s.replaceFirst("^```[a-zA-Z]*\\s*", "");
            s = s.replaceFirst("\\s*```$", "");
        }
        return s.trim();
    }

    private static String matchAfterLabel(String text, String pattern) {
        Matcher m = Pattern.compile(pattern).matcher(text);
        return m.find() ? cleanValue(m.group(1)) : "";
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
        if (line.matches(".*[✓✔☑☒Xx]\\s*Nam.*") || line.matches(".*Nam\\s*[✓✔☑☒].*")) {
            return "Nam";
        }
        if (line.matches(".*[✓✔☑☒Xx]\\s*N[ữữ].*") || line.matches(".*N[ữữ]\\s*[✓✔☑☒].*")) {
            return "Nữ";
        }
        String lower = line.toLowerCase(Locale.ROOT).replace("□", "").replace("nam", "").replace("nữ", "").trim();
        if (lower.isEmpty()) {
            return "";
        }
        return "";
    }

    private static List<String> extractCheckedDiseases(String text) {
        var found = new ArrayList<String>();
        Pattern p = Pattern.compile("(?m)^\\s*(?:[1-9]|1[0-9]|2[0-2])\\s+(.+?)\\s+[✓✔☑☒xX]\\s+(?:□||\\[\\s*\\])");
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
        if (!m.find()) {
            return "";
        }
        String block = m.group(1);
        int cut = block.toLowerCase(Locale.ROOT).indexOf("b) tiền sử thai sản");
        if (cut >= 0) {
            block = block.substring(0, cut);
        }
        return cleanValue(block);
    }

    private static BigDecimal extractSingleNumber(String text, Pattern pattern, double min, double max, int scale) {
        Matcher m = pattern.matcher(text);
        if (!m.find()) {
            return null;
        }
        return parseBounded(m.group(1), min, max, scale);
    }

    private static BigDecimal[] extractBloodPressure(String text) {
        Matcher m = Pattern.compile("(?iu)Huyết\\s*áp\\s*[:\\s]*([0-9]{2,3})\\s*/\\s*([0-9]{2,3})").matcher(text);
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
        BigDecimal raw = parseBounded(m.group(1), 1, 900, 1);
        if (raw == null) {
            return null;
        }
        String unit = m.group(2) != null ? m.group(2).toLowerCase(Locale.ROOT) : "";
        if (unit.contains("mmol") || raw.doubleValue() < 30.0) {
            return BigDecimal.valueOf(raw.doubleValue() * 18.0182).setScale(1, RoundingMode.HALF_UP);
        }
        return raw;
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

    private static BigDecimal normalizeGlucose(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull() || !node.isNumber()) {
            return null;
        }
        double val = node.asDouble();
        if (Double.isNaN(val) || val <= 0) {
            return null;
        }
        if (val < 30.0) {
            val = val * 18.0182;
        }
        if (val < 20 || val > 800) {
            return null;
        }
        return BigDecimal.valueOf(val).setScale(1, RoundingMode.HALF_UP);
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
        Matcher m = TWELVE_DIGITS.matcher(raw.replaceAll("\\s+", ""));
        return m.find() ? m.group(1) : "";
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
                    normalizeGlucose(node.path("bloodGlucose")),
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

    private static String geminiApiKey() {
        return env("GEMINI_API_KEY", "ELDERCARE_GEMINI_API_KEY");
    }

    private static String env(String primary, String fallback) {
        String val = System.getenv(primary);
        if (val != null && !val.isBlank()) {
            return val.trim();
        }
        String fb = System.getenv(fallback);
        return fb != null ? fb.trim() : "";
    }
}

package com.eldercare.service;

import com.eldercare.constants.Constants;
import com.eldercare.controller.AdmissionServlet;
import com.eldercare.utils.AdmissionDocuments;
import com.eldercare.utils.AdmissionPdfDocuments;
import com.eldercare.utils.MedicalFormParser;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AdmissionWorkflowTest {
    @Test
    void mapsAllAdmissionStatusesToStagesAndNextActorLabels() {
        assertEquals(1, AdmissionService.workflowStage("PENDING"));
        assertEquals(1, AdmissionService.workflowStage("NEEDS_DOCUMENTS"));
        assertEquals(1, AdmissionService.workflowStage("UNDER_REVIEW"));
        assertEquals(1, AdmissionService.workflowStage("REJECTED"));
        assertEquals(2, AdmissionService.workflowStage("APPROVED"));
        assertEquals(3, AdmissionService.workflowStage("ROOM_SELECTED"));
        assertEquals(3, AdmissionService.workflowStage("WAITING_CONTRACT_APPROVAL"));
        assertEquals(3, AdmissionService.workflowStage("CONTRACT_CHANGES"));
        assertEquals(4, AdmissionService.workflowStage("WAITING_CONFIRMATION"));
        assertEquals(4, AdmissionService.workflowStage("CONFIRMED"));
        assertEquals(5, AdmissionService.workflowStage("ADMITTED"));
        assertEquals(0, AdmissionService.workflowStage("CANCELLED"));
        assertEquals(0, AdmissionService.workflowStage(null));

        for (String status : Constants.ADMISSION_STATUS_LABELS.keySet()) {
            String label = AdmissionService.nextActorLabel(status);
            assertNotNull(label, "Missing nextActorLabel for " + status);
            assertFalse(label.isBlank(), "Blank nextActorLabel for " + status);
            assertNotEquals(status, label, "Fallback label used for known status " + status);
        }

        assertEquals(List.of(1, 2, 3, 4, 5), List.of(
                AdmissionService.workflowStage("PENDING"),
                AdmissionService.workflowStage("APPROVED"),
                AdmissionService.workflowStage("ROOM_SELECTED"),
                AdmissionService.workflowStage("CONFIRMED"),
                AdmissionService.workflowStage("ADMITTED")
        ));
    }

    @Test
    void buildsCompactPageNumbersWithEllipsis() {
        assertEquals(List.of(1), AdmissionServlet.buildPageNumbers(1, 1));
        assertEquals(List.of(1, 2, 3, 4, 5), AdmissionServlet.buildPageNumbers(3, 5));
        assertEquals(List.of(1, 2, 3, 4, 0, 12), AdmissionServlet.buildPageNumbers(1, 12));
        assertEquals(List.of(1, 0, 5, 6, 7, 0, 12), AdmissionServlet.buildPageNumbers(6, 12));
        assertEquals(List.of(1, 0, 9, 10, 11, 12), AdmissionServlet.buildPageNumbers(12, 12));
    }

    @Test
    void calculatesTenPercentVatRoundedToWholeVnd() {
        assertEquals(0, AdmissionPaymentService.vatAmount(java.math.BigDecimal.ZERO).intValue());
        assertEquals(1_400_000, AdmissionPaymentService.vatAmount(java.math.BigDecimal.valueOf(14_000_000)).intValue());
        assertEquals(1_520_000, AdmissionPaymentService.vatAmount(java.math.BigDecimal.valueOf(15_200_000)).intValue());
        assertEquals(16_720_000, AdmissionPaymentService.totalWithVat(
                java.math.BigDecimal.valueOf(14_000_000), java.math.BigDecimal.valueOf(1_200_000)).intValue());
        assertEquals(500_001, AdmissionPaymentService.vatAmount(java.math.BigDecimal.valueOf(5_000_005)).intValue());
    }

    @Test
    void computesMonthBasedStayTermsAndLabels() {
        var jan31 = java.time.LocalDate.of(2026, 1, 31);
        assertEquals(java.time.LocalDate.of(2026, 2, 28), AdmissionService.computeEndDate(jan31, 1));
        assertEquals(java.time.LocalDate.of(2027, 1, 31), AdmissionService.computeEndDate(jan31, 12));
        assertEquals("1 tháng", AdmissionService.formatStayDuration(jan31, java.time.LocalDate.of(2026, 2, 28)));
        assertEquals("3 tháng", AdmissionService.formatStayDuration(
                java.time.LocalDate.of(2026, 12, 11), java.time.LocalDate.of(2027, 3, 11)));
        assertEquals("1 năm", AdmissionService.formatStayDuration(jan31, java.time.LocalDate.of(2027, 1, 31)));
        assertEquals("45 ngày", AdmissionService.formatStayDuration(jan31, jan31.plusDays(45)));
        assertThrows(IllegalArgumentException.class, () -> AdmissionService.computeEndDate(jan31, 4));
    }

    @Test
    void detectsSupportedPdfAndImageDocumentsByMagicBytes() {
        assertEquals(".pdf", AdmissionDocuments.detectExtension("%PDF-1.7\n".getBytes()));
        assertEquals(".png", AdmissionDocuments.detectExtension(new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A}));
        assertEquals(".jpg", AdmissionDocuments.detectExtension(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0}));
        assertEquals(".webp", AdmissionDocuments.detectExtension("RIFF1234WEBP".getBytes()));
        assertNull(AdmissionDocuments.detectExtension("<html>not-allowed</html>".getBytes()));
        assertEquals("image/png", AdmissionDocuments.contentType("abc.png"));
        assertTrue(AdmissionDocuments.isImage("abc.jpg"));
        assertFalse(AdmissionDocuments.isImage("abc.pdf"));
    }

    @Test
    void extractsFieldsAndConvertsGlucoseFromMau03MedicalForm() {
        String sampleText = """
                GIẤY KHÁM SỨC KHỎE VÀ KHÁM SỨC KHỎE ĐỊNH KỲ
                1. Họ và tên (viết chữ in hoa): NGUYỄN VĂN MINH
                2. Giới tính: ☑ Nam □ Nữ
                3. Ngày tháng năm sinh: 14/05/1946 (Tuổi: 80)
                4. Số CCCD/Hộ chiếu/Mã định danh: 001046012345
                9. Nhóm máu: O+ (nếu có)
                10. Nơi ở hiện tại: Tỉnh/ thành: Hà Nội phường/ xã: Hoàn Kiếm số nhà/ thôn/ xóm: 15 Hàng Bài;
                7 Tăng huyết áp ✓ □
                I. KHÁM THỂ LỰC
                - Chiều cao: 165 cm; - Cân nặng: 62 kg; - Chỉ số BMI: 22.7
                - Mạch: 78 lần/phút; - Huyết áp: 140/85 mmHg
                - Sinh hóa máu: Đường máu: 6.0 mmol/L
                1. Tình trạng sức khỏe; mắc các bệnh, tật (nếu có): Tăng huyết áp độ I ổn định
                2. Phân loại sức khỏe (theo quy định của Bộ Y tế): Loại II
                """;
        var extracted = MedicalFormParser.extractFromText(sampleText);
        assertEquals("NGUYỄN VĂN MINH", extracted.fullName());
        assertEquals("Nam", extracted.gender());
        assertEquals("1946-05-14", extracted.dateOfBirth());
        assertEquals("001046012345", extracted.citizenId());
        assertTrue(extracted.address().contains("Hà Nội"));
        assertTrue(extracted.history().contains("Tăng huyết áp"));
        assertEquals(78, extracted.vitals().heartRate().intValue());
        assertEquals(140, extracted.vitals().systolicBp().intValue());
        assertEquals(85, extracted.vitals().diastolicBp().intValue());
        assertTrue(extracted.vitals().bloodGlucose().doubleValue() > 107.0);

        var parsedBack = MedicalFormParser.parseVitalsJson("""
                {"heartRate":78,"systolicBp":140,"diastolicBp":85,"bloodGlucose":108.1}
                """);
        assertNotNull(parsedBack);
        assertTrue(parsedBack.hasHealthRecordMetrics());
        assertEquals(140, parsedBack.systolicBp().intValue());
    }

    @Test
    void generatesReadableContractAndInvoicePdfs() throws Exception {
        Map<String, Object> contract = Map.ofEntries(
                Map.entry("code", "EC-11223344-AABB"),
                Map.entry("shortCode", "EC112233-AABB"),
                Map.entry("startDateVi", "15/12/2026"),
                Map.entry("endDateVi", "15/06/2027"),
                Map.entry("roomFee", new BigDecimal("8000000")),
                Map.entry("careFee", new BigDecimal("2000000")),
                Map.entry("subtotal", new BigDecimal("10000000")),
                Map.entry("vatFee", new BigDecimal("1000000")),
                Map.entry("totalWithVat", new BigDecimal("11000000")),
                Map.entry("terms", "1. Bên A cung cấp chăm sóc toàn diện 24/7.\n2. Thanh toán chu kỳ 30 ngày đúng hạn.")
        );
        Map<String, Object> entry = Map.ofEntries(
                Map.entry("id", 42),
                Map.entry("status", "CONFIRMED"),
                Map.entry("elderly", "Nguyễn Văn Minh"),
                Map.entry("elderlyCccd", "001046012345"),
                Map.entry("birthVi", "14/05/1946"),
                Map.entry("gender", "Nam"),
                Map.entry("address", "15 Hàng Bài, Hà Nội"),
                Map.entry("familyClean", "Nguyễn Thị Lan"),
                Map.entry("familyCccd", "001180009999"),
                Map.entry("relationship", "Con gái"),
                Map.entry("phone", "0901234567"),
                Map.entry("email", "family@eldercare.demo"),
                Map.entry("room", "101"),
                Map.entry("bed", "A1"),
                Map.entry("building", "Tòa A"),
                Map.entry("floor", 1),
                Map.entry("roomTypeVi", "Phòng tiêu chuẩn · Đơn (1 giường)"),
                Map.entry("stayDurationVi", "6 tháng"),
                Map.entry("startsVi", "15/12/2026"),
                Map.entry("endsVi", "15/06/2027"),
                Map.entry("services", List.of(Map.of("labelVi", "Chăm sóc sinh hoạt hằng ngày", "price", new BigDecimal("2000000")))),
                Map.entry("contract", contract)
        );
        byte[] contractBytes = AdmissionPdfDocuments.contractPdf(entry);
        assertEquals(".pdf", AdmissionDocuments.detectExtension(contractBytes));
        try (PDDocument doc = Loader.loadPDF(contractBytes)) {
            String text = new PDFTextStripper().getText(doc);
            assertTrue(text.contains("EC112233-AABB"));
            assertTrue(text.contains("001046012345"));
            assertTrue(text.contains("11.000.000"));
        }

        Map<String, Object> invoice = Map.ofEntries(
                Map.entry("code", "IN-99887766-CCDD"),
                Map.entry("shortCode", "IN998877-CCDD"),
                Map.entry("paymentCode", "EC000042"),
                Map.entry("roomFee", new BigDecimal("8000000")),
                Map.entry("careFee", new BigDecimal("2000000")),
                Map.entry("vatFee", new BigDecimal("1000000")),
                Map.entry("total", new BigDecimal("11000000")),
                Map.entry("verified", new BigDecimal("11000000")),
                Map.entry("balance", BigDecimal.ZERO),
                Map.entry("paid", true)
        );
        List<Map<String, Object>> txs = List.of(Map.of(
                "code", "SEPAYPG-TXN01",
                "method", "BANK_TRANSFER",
                "gatewayName", "Cổng SePay",
                "amount", new BigDecimal("11000000"),
                "verified", "2026-12-13 21:00:00"
        ));
        byte[] invoiceBytes = AdmissionPdfDocuments.invoicePdf(entry, invoice, txs);
        assertEquals(".pdf", AdmissionDocuments.detectExtension(invoiceBytes));
        try (PDDocument doc = Loader.loadPDF(invoiceBytes)) {
            String text = new PDFTextStripper().getText(doc);
            assertTrue(text.contains("EC000042"));
            assertTrue(text.contains("SEPAYPG-TXN01"));
            assertTrue(text.contains("11.000.000"));
        }
    }
}

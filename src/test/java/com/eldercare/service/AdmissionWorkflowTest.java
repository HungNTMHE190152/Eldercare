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
                - Sinh hóa máu: Đường máu lúc đói: 6.0 mmol/L
                Dị ứng: Penicillin và tôm cua.
                Thuốc đang điều trị: Amlodipine 5mg sáng 1 viên.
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
        assertTrue(extracted.allergies().contains("Penicillin"));
        assertTrue(extracted.care().contains("Amlodipine"));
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
    void glucoseHasExplicitUnitsAndIsConvertedExactlyOnce() {
        var low = MedicalFormParser.extractFromText("Glucose: 25 mg/dL");
        assertEquals(new BigDecimal("25.0"),low.vitals().bloodGlucose());
        assertFalse(low.history().contains("25 mg/dL"));
        var converted = MedicalFormParser.extractFromText("Đường huyết: 1,5 mmol/L");
        assertEquals(new BigDecimal("27.0"),converted.vitals().bloodGlucose());
        assertEquals(converted.vitals().bloodGlucose(),
                MedicalFormParser.parseVitalsJson("{\"bloodGlucose\":27.0}").bloodGlucose());
        assertNull(MedicalFormParser.extractFromText("Glucose: 5.7").vitals().bloodGlucose());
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
                Map.entry("starts", java.time.LocalDate.of(2026,12,31)),
                Map.entry("ends", java.time.LocalDate.of(2027,1,31)),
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
            assertTrue(text.contains("HÓA ĐƠN GIÁ TRỊ GIA TĂNG"));
            assertTrue(text.contains("EC000042"));
            assertTrue(text.contains("31/12/2026"));
            assertTrue(text.contains("31/01/2027"));
            assertTrue(text.contains("SEPAYPG-TXN01"));
            assertTrue(text.contains("11.000.000"));
            assertTrue(text.contains("Mười một triệu đồng chẵn"));
            assertTrue(text.contains("ĐÃ THU ĐỦ TIỀN"));
        }
    }

    @Test
    void groupsFacilityScaleHierarchyAcrossBuildingsFloorsRooms() {
        var beds = List.<Map<String, Object>>of(
                Map.of("building", "Tòa A", "floor", 1, "room", "A101", "bed", "G1", "status", "AVAILABLE", "roomTypeId", 1, "roomTierLine", "Phòng tiêu chuẩn", "roomBedLine", "Đơn (1 giường)"),
                Map.of("building", "Tòa A", "floor", 2, "room", "A201", "bed", "G1", "status", "OCCUPIED", "roomTypeId", 2, "roomTierLine", "Phòng tiêu chuẩn", "roomBedLine", "Đôi (2 giường)"),
                Map.of("building", "Tòa A", "floor", 2, "room", "A201", "bed", "G2", "status", "AVAILABLE", "roomTypeId", 2, "roomTierLine", "Phòng tiêu chuẩn", "roomBedLine", "Đôi (2 giường)"),
                Map.of("building", "Tòa B", "floor", 1, "room", "B101", "bed", "G1", "status", "RESERVED", "roomTypeId", 3, "roomTierLine", "Phòng hạng sang", "roomBedLine", "Đơn (1 giường)")
        );
        var scale = AdmissionService.scaleSummary(beds);
        assertEquals(2, scale.get("buildingCount"));
        assertEquals(6, scale.get("floorCount"));
        assertEquals(3, scale.get("roomCount"));
        assertEquals(4, scale.get("bedCount"));

        var service = new AdmissionService();
        assertThrows(IllegalArgumentException.class, () -> service.addBed("Tòa C", 1, "C101", "G1", 1));
        assertThrows(IllegalArgumentException.class, () -> service.addBed("Tòa A", 4, "A401", "G1", 1));
        assertThrows(IllegalArgumentException.class, () -> service.addBed("Tòa B", 0, "B001", "G1", 1));
    }

    @Test
    void computesProratedUpgradeQuoteAndVatCorrectly() {
        var anchor = java.time.LocalDate.of(2026, 12, 1);
        var stayEnd = java.time.LocalDate.of(2027, 6, 1);
        var cur = BigDecimal.valueOf(8_000_000);
        var tgt = BigDecimal.valueOf(14_000_000);

        // December has 31 days.
        var qDay0 = AdmissionService.computeUpgradeQuote(cur, tgt, anchor, stayEnd, anchor);
        assertEquals(0, qDay0.usedDays());
        assertEquals(31, qDay0.remainingDays());
        assertEquals(0, BigDecimal.valueOf(6_000_000).compareTo(qDay0.proratedRoomFee()));
        assertEquals(0, BigDecimal.valueOf(600_000).compareTo(qDay0.vatFee()));
        assertEquals(0, BigDecimal.valueOf(6_600_000).compareTo(qDay0.totalDue()));

        // 21 days remain, out of 31.
        var qDay10 = AdmissionService.computeUpgradeQuote(cur, tgt, anchor, stayEnd, anchor.plusDays(10));
        assertEquals(10, qDay10.usedDays());
        assertEquals(21, qDay10.remainingDays());
        assertEquals(0, BigDecimal.valueOf(4_064_516).compareTo(qDay10.proratedRoomFee()));
        assertEquals(0, BigDecimal.valueOf(406_452).compareTo(qDay10.vatFee()));
        assertEquals(0, BigDecimal.valueOf(4_470_968).compareTo(qDay10.totalDue()));

        // Four days into January, only five days left before expiry.
        var nearEnd = anchor.plusDays(40);
        var qClamped = AdmissionService.computeUpgradeQuote(cur, tgt, anchor, nearEnd, anchor.plusDays(35));
        assertEquals(4, qClamped.usedDays());
        assertEquals(5, qClamped.remainingDays());
        assertEquals(0, BigDecimal.valueOf(967_742).compareTo(qClamped.proratedRoomFee()));
        assertEquals(0, BigDecimal.valueOf(96_774).compareTo(qClamped.vatFee()));
        assertEquals(0, BigDecimal.valueOf(1_064_516).compareTo(qClamped.totalDue()));

        // Equal prices remain eligible, even when the stored scales differ.
        var qSame = AdmissionService.computeUpgradeQuote(cur, cur.setScale(2), anchor, stayEnd, anchor.plusDays(10));
        assertThrows(IllegalStateException.class, () ->
                AdmissionService.computeUpgradeQuote(tgt, cur, anchor, stayEnd, anchor.plusDays(10)));
        assertEquals(0, BigDecimal.ZERO.compareTo(qSame.totalDue()));
    }

    @Test
    void generatesTransferUpgradeVatInvoicePdf() throws Exception {
        Map<String, Object> entry = Map.ofEntries(
                Map.entry("id", 77),
                Map.entry("elderly", "Trần Thị Hoa"),
                Map.entry("elderlyCccd", "001143333444"),
                Map.entry("familyClean", "Nguyễn Thị Lan"),
                Map.entry("familyCccd", "001088777666"),
                Map.entry("phone", "0912345678"),
                Map.entry("roomTypeVi", "Phòng tiêu chuẩn · Đơn (1 giường)"),
                Map.entry("building", "Tòa A"),
                Map.entry("floor", 1),
                Map.entry("room", "A101"),
                Map.entry("bed", "G1"),
                Map.entry("contract", Map.of("shortCode", "EC-77AABB")),
                Map.entry("openTransfer", Map.of("targetRoomTypeName", "Phòng hạng sang · Đơn (1 giường)"))
        );
        Map<String, Object> invoice = Map.of(
                "code", "TRF-99-AABBCCDD",
                "shortCode", "TRF-99-AABBCCDD",
                "paymentCode", "EC000099",
                "roomFee", new BigDecimal("4000000"),
                "careFee", BigDecimal.ZERO,
                "vatFee", new BigDecimal("400000"),
                "total", new BigDecimal("4400000"),
                "verified", BigDecimal.ZERO,
                "balance", new BigDecimal("4400000"),
                "paid", false
        );
        byte[] pdfBytes = AdmissionPdfDocuments.invoicePdf(entry, invoice, List.of());
        assertEquals(".pdf", AdmissionDocuments.detectExtension(pdfBytes));
        try (PDDocument doc = Loader.loadPDF(pdfBytes)) {
            String text = new PDFTextStripper().getText(doc);
            assertTrue(text.contains("TRF-99-AABBCCDD"));
            assertTrue(text.contains("Chênh lệch nâng cấp phòng"));
            assertTrue(text.contains("4.400.000"));
        }
    }

    @Test
    void extractsMedicalProfileFromPngImageUsingTesseractOcr() throws Exception {
        var img = new java.awt.image.BufferedImage(1400, 620, java.awt.image.BufferedImage.TYPE_INT_RGB);
        var g = img.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING, java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(java.awt.Color.WHITE);
        g.fillRect(0, 0, 1400, 620);
        g.setColor(java.awt.Color.BLACK);
        g.setFont(new java.awt.Font("Arial", java.awt.Font.PLAIN, 28));
        String[] lines = {
                "1. Họ và tên: NGUYỄN VĂN HÙNG",
                "2. Giới tính: [x] Nam",
                "3. Ngày tháng năm sinh: 12/04/1948",
                "4. Số CCCD: 001048099888",
                "9. Nhóm máu: A+",
                "10. Nơi ở hiện tại: 25 Trần Hưng Đạo, Hà Nội",
                "Mạch: 74 lần/phút",
                "Huyết áp: 135/85 mmHg",
                "Đường huyết: 108 mg/dL",
                "Dị ứng: Penicillin"
        };
        for (int i = 0; i < lines.length; i++) {
            g.drawString(lines[i], 48, 65 + i * 52);
        }
        g.dispose();

        var baos = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(img, "png", baos);

        var result = new MedicalFormParser().parse(baos.toByteArray());
        assertEquals("TESSERACT_OCR", result.extractorUsed());
        assertEquals("001048099888", result.citizenId());
        assertEquals("1948-04-12", result.dateOfBirth());
        assertEquals("Nam", result.gender());
        assertEquals(74, result.vitals().heartRate().intValue());
        assertEquals(135, result.vitals().systolicBp().intValue());
        assertEquals(85, result.vitals().diastolicBp().intValue());

        // A selectable first page must not hide measurements on a scanned second page.
        try (var doc = new PDDocument(); var pdf = new java.io.ByteArrayOutputStream()) {
            var first = new org.apache.pdfbox.pdmodel.PDPage();
            doc.addPage(first);
            try (var content = new org.apache.pdfbox.pdmodel.PDPageContentStream(doc,first)) {
                content.beginText();
                content.setFont(new org.apache.pdfbox.pdmodel.font.PDType1Font(
                        org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName.HELVETICA), 12);
                content.newLineAtOffset(40,700);
                content.showText("CCCD: 001048099888");
                content.endText();
            }
            var second = new org.apache.pdfbox.pdmodel.PDPage(new org.apache.pdfbox.pdmodel.common.PDRectangle(403,179));
            doc.addPage(second);
            try (var content = new org.apache.pdfbox.pdmodel.PDPageContentStream(doc,second)) {
                content.drawImage(org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory.createFromImage(doc,img),0,0,403,179);
            }
            doc.save(pdf);
            var mixed = new MedicalFormParser().parse(pdf.toByteArray());
            assertEquals("001048099888", mixed.citizenId());
            assertEquals(74,mixed.vitals().heartRate().intValue());
        }
    }

    @Test
    void validatesNewAdmissionEnrollmentFieldsAndAgeBounds() {
        var today = java.time.LocalDate.of(2026, 12, 17);
        var valid = new com.eldercare.dto.AdmissionEnrollment(
                "Nguyễn Văn Hùng", "001046012345", java.time.LocalDate.of(1946, 5, 14),
                "Nam", "15 Hàng Bài, Hoàn Kiếm, Hà Nội", "", "", "Con trai", "001182067890", "",
                today, today.plusMonths(3), "", 1, null, java.util.Set.of(), "proof.pdf", "medical.pdf");
        assertDoesNotThrow(() -> AdmissionService.validateEnrollment(valid, today));

        assertThrows(IllegalArgumentException.class, () -> AdmissionService.validateEnrollment(
                new com.eldercare.dto.AdmissionEnrollment(
                        "Nguyễn Văn 123", valid.elderlyCccd(), valid.birth(), valid.gender(), valid.address(),
                        "", "", valid.relationship(), valid.familyCccd(), "",
                        valid.starts(), valid.ends(), "", 1, null, java.util.Set.of(), "p.pdf", "m.pdf"), today));
        assertThrows(IllegalArgumentException.class, () -> AdmissionService.validateEnrollment(
                new com.eldercare.dto.AdmissionEnrollment(
                        "Nguyễn Văn @", valid.elderlyCccd(), valid.birth(), valid.gender(), valid.address(),
                        "", "", valid.relationship(), valid.familyCccd(), "",
                        valid.starts(), valid.ends(), "", 1, null, java.util.Set.of(), "p.pdf", "m.pdf"), today));
        assertDoesNotThrow(() -> AdmissionService.validateEnrollment(
                new com.eldercare.dto.AdmissionEnrollment(
                        valid.name(), valid.elderlyCccd(), today.minusYears(50), valid.gender(), valid.address(),
                        "", "", valid.relationship(), valid.familyCccd(), "",
                        valid.starts(), valid.ends(), "", 1, null, java.util.Set.of(), "p.pdf", "m.pdf"), today));
        assertThrows(IllegalArgumentException.class, () -> AdmissionService.validateEnrollment(
                new com.eldercare.dto.AdmissionEnrollment(
                        valid.name(), valid.elderlyCccd(), today.minusYears(49), valid.gender(), valid.address(),
                        "", "", valid.relationship(), valid.familyCccd(), "",
                        valid.starts(), valid.ends(), "", 1, null, java.util.Set.of(), "p.pdf", "m.pdf"), today));
        assertThrows(IllegalArgumentException.class, () -> AdmissionService.validateEnrollment(
                new com.eldercare.dto.AdmissionEnrollment(
                        valid.name(), valid.elderlyCccd(), valid.birth(), valid.gender(), valid.address(),
                        "", "", valid.relationship(), valid.familyCccd(), "",
                        today.plusMonths(18), today.plusMonths(21), "", 1, null, java.util.Set.of(), "p.pdf", "m.pdf"), today));

        var selfForm = new com.eldercare.dto.AdmissionEnrollment(
                valid.name(), valid.elderlyCccd(), valid.birth(), valid.gender(), valid.address(),
                "", "", "Bản thân", valid.elderlyCccd(), "Tự đăng ký trực tiếp",
                valid.starts(), valid.ends(), "", 1, null, java.util.Set.of(), "p.pdf", "m.pdf");
        assertThrows(IllegalArgumentException.class, () -> AdmissionService.validateEnrollment(selfForm, today, false));
        assertDoesNotThrow(() -> AdmissionService.validateEnrollment(selfForm, today, true));
        String selfTerms = AdmissionService.buildStandardContractTerms(java.util.Map.of(
                "elderly", "Trần Văn Phúc",
                "elderlyCccd", "079046001234",
                "family", "Trần Văn Phúc",
                "relationship", "Bản thân"));
        assertTrue(selfTerms.contains("Cư dân tự đăng ký lưu trú: Trần Văn Phúc"));
    }
}

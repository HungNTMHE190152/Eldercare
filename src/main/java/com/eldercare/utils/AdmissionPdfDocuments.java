package com.eldercare.utils;

import jakarta.servlet.http.HttpServletResponse;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.font.PDType1Font;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.text.Normalizer;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Generates formal Vietnamese A4 PDFs for admission contracts and initial invoices/receipts using PDFBox.
 */
public final class AdmissionPdfDocuments {
    private static final float PAGE_W = PDRectangle.A4.getWidth();
    private static final float PAGE_H = PDRectangle.A4.getHeight();
    private static final float MARGIN = 42f;
    private static final float CONTENT_W = PAGE_W - MARGIN * 2;
    private static final float BOTTOM_LIMIT = 56f;

    private static final Color BRAND_DARK = new Color(20, 83, 45);
    private static final Color BRAND_SOFT = new Color(238, 245, 239);
    private static final Color BRAND_MINT = new Color(236, 253, 245);
    private static final Color VAT_RED = new Color(185, 28, 28);
    private static final Color VAT_RED_BG = new Color(254, 242, 242);
    private static final Color INK = new Color(15, 23, 42);
    private static final Color MUTED = new Color(71, 85, 105);
    private static final Color LINE = new Color(203, 213, 225);
    private static final Color ROW_ALT = new Color(248, 250, 252);
    private static final Color BADGE_GREEN_BG = new Color(220, 252, 231);
    private static final Color BADGE_GREEN_FG = new Color(22, 101, 52);
    private static final Color BADGE_AMBER_BG = new Color(254, 243, 199);
    private static final Color BADGE_AMBER_FG = new Color(146, 64, 14);

    private static final List<Path> REGULAR_FONT_PATHS = List.of(
            Path.of("C:/Windows/Fonts/arial.ttf"),
            Path.of("C:/Windows/Fonts/segoeui.ttf"),
            Path.of("C:/Windows/Fonts/tahoma.ttf"),
            Path.of("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf")
    );
    private static final List<Path> BOLD_FONT_PATHS = List.of(
            Path.of("C:/Windows/Fonts/arialbd.ttf"),
            Path.of("C:/Windows/Fonts/segoeuib.ttf"),
            Path.of("C:/Windows/Fonts/tahomabd.ttf"),
            Path.of("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf")
    );
    private static final List<Path> ITALIC_FONT_PATHS = List.of(
            Path.of("C:/Windows/Fonts/ariali.ttf"),
            Path.of("C:/Windows/Fonts/segoeuii.ttf"),
            Path.of("/usr/share/fonts/truetype/dejavu/DejaVuSans-Oblique.ttf")
    );

    private static final DateTimeFormatter DT_FORMAT = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");
    private static final Locale VI_LOCALE = Locale.forLanguageTag("vi-VN");

    @SuppressWarnings("unchecked")
    public static boolean writeContractPdfResponse(
            HttpServletResponse response,
            Map<String, Object> entry,
            String filename,
            String method,
            boolean asAttachment
    ) throws IOException {
        Map<String, Object> contract = asMap(entry.get("contract"));
        if (contract.isEmpty() && !"ROOM_SELECTED".equals(str(entry.get("status")))) {
            return false;
        }
        writeHttpResponse(response, contractPdf(entry), filename, method, asAttachment);
        return true;
    }

    public static boolean writeInvoicePdfResponse(
            HttpServletResponse response,
            Map<String, Object> entry,
            String filename,
            String method,
            boolean asAttachment
    ) throws IOException {
        return writeInvoicePdfResponse(response, entry, filename, method, asAttachment, false);
    }

    @SuppressWarnings("unchecked")
    public static boolean writeInvoicePdfResponse(
            HttpServletResponse response,
            Map<String, Object> entry,
            String filename,
            String method,
            boolean asAttachment,
            boolean transfer
    ) throws IOException {
        Map<String, Object> invoice = asMap(entry.get(transfer ? "transferPayment" : "initialPayment"));
        if (invoice.isEmpty() || Boolean.TRUE.equals(invoice.get("conflict"))) {
            return false;
        }
        Object txRaw = entry.get(transfer ? "transferPaymentTransactions" : "paymentTransactions");
        List<Map<String, Object>> txs = txRaw instanceof List<?> l
                ? (List<Map<String, Object>>) (List<?>) l : List.of();
        writeHttpResponse(response, invoicePdf(entry, invoice, txs), filename, method, asAttachment);
        return true;
    }

    public static void writeHttpResponse(
            HttpServletResponse response,
            byte[] pdf,
            String filename,
            String method,
            boolean asAttachment
    ) throws IOException {
        response.setContentType("application/pdf");
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("X-Frame-Options", "SAMEORIGIN");
        String disposition = asAttachment ? "attachment" : "inline";
        response.setHeader("Content-Disposition", disposition + "; filename=\"" + filename + "\"");
        response.setContentLength(pdf.length);
        if (!"HEAD".equals(method)) {
            response.getOutputStream().write(pdf);
        }
    }

    private AdmissionPdfDocuments() {}

    @SuppressWarnings("unchecked")
    public static byte[] contractPdf(Map<String, Object> entry) throws IOException {
        Map<String, Object> contract = asMap(entry.get("contract"));
        List<Map<String, Object>> services = entry.get("services") instanceof List<?> list
                ? (List<Map<String, Object>>) list : List.of();
        String contractCode = firstNonBlank(contract.get("shortCode"), contract.get("code"), "Bản xem trước");
        String statusLabel = contract.isEmpty() ? "Bản xem trước PDF" : contractStatusLabel(str(entry.get("status")));
        boolean isConfirmed = "CONFIRMED".equals(entry.get("status")) || "ADMITTED".equals(entry.get("status"))
                || contract.get("confirmedAt") != null;

        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PdfWriter w = new PdfWriter(doc, "HỢP ĐỒNG LƯU TRÚ · MÃ " + contractCode);
            w.drawBanner("ELDERCARE CENTER · VIỆN DƯỠNG LÃO & CHĂM SÓC SỨC KHỎE", "HỢP ĐỒNG #" + contractCode);
            w.drawTitleBlock(
                    "HỢP ĐỒNG DỊCH VỤ CHĂM SÓC & LƯU TRÚ",
                    "Hồ sơ " + firstNonBlank(entry.get("admissionCode"), "#" + str(entry.get("id"))) + " · Hiệu lực: "
                            + firstNonBlank(contract.get("startDateVi"), entry.get("startsVi"), "—")
                            + " -> " + firstNonBlank(contract.get("endDateVi"), entry.get("endsVi"), "—"),
                    statusLabel, isConfirmed);

            boolean selfRegistered = "Bản thân".equals(str(entry.get("relationship")));
            w.drawSectionHeader("I. THÔNG TIN CÁC BÊN & NGƯỜI CAO TUỔI THỤ HƯỞNG");
            List<String[]> partyRows = List.of(
                    new String[]{"Bên A (Đơn vị cung cấp)", "ElderCare Center · Trung tâm Chăm sóc Người cao tuổi"},
                    new String[]{selfRegistered ? "Bên B (Cư dân tự đăng ký)" : "Bên B (Đại diện gia đình)",
                            firstNonBlank(entry.get("familyClean"), entry.get("family"), "—")
                            + (selfRegistered ? " · Hình thức: Tự đăng ký" : suffix(" · Quan hệ: ", str(entry.get("relationship"))))},
                    new String[]{"CCCD / Liên hệ Bên B", firstNonBlank(entry.get("familyCccd"), "Chưa cập nhật")
                            + suffix(" · SĐT: ", str(entry.get("phone")))
                            + suffix(" · Email: ", str(entry.get("email")))},
                    new String[]{"Người cao tuổi lưu trú", firstNonBlank(entry.get("elderly"), "—")
                            + suffix(" · CCCD: ", firstNonBlank(entry.get("elderlyCccd"), "—"))},
                    new String[]{"Ngày sinh & Giới tính", firstNonBlank(entry.get("birthVi"), entry.get("birth"), "—")
                            + " · " + firstNonBlank(entry.get("gender"), "—")},
                    new String[]{"Địa chỉ thường trú / hiện tại", firstNonBlank(entry.get("address"), "—")},
                    new String[]{"Phòng & Giường bố trí", formatBedSummary(entry)},
                    new String[]{"Loại phòng & Thời hạn", firstNonBlank(entry.get("roomTypeVi"), entry.get("roomType"), "—")
                            + suffix(" · ", firstNonBlank(entry.get("stayDurationVi"),
                            str(entry.get("stayDays")).isEmpty() ? "" : str(entry.get("stayDays")) + " ngày"))}
            );
            w.drawKeyValueBox(partyRows);

            w.drawSectionHeader("II. CHI PHÍ DỊCH VỤ HÀNG THÁNG");
            List<String[]> feeRows = new ArrayList<>();
            feeRows.add(new String[]{"Tiền phòng · " + firstNonBlank(entry.get("roomTypeVi"), entry.get("roomType"), "Tiêu chuẩn"),
                    formatMoney(contract.get("roomFee"), entry.get("roomMonthlyPrice"))});
            for (var sv : services) {
                feeRows.add(new String[]{"Dịch vụ · " + firstNonBlank(sv.get("labelVi"), sv.get("label"), "Dịch vụ chăm sóc"),
                        formatMoney(sv.get("price"), BigDecimal.ZERO)});
            }
            if (services.isEmpty() && decimal(contract.get("careFee"), BigDecimal.ZERO).signum() > 0) {
                feeRows.add(new String[]{"Phí dịch vụ chăm sóc kèm theo", formatMoney(contract.get("careFee"), BigDecimal.ZERO)});
            }
            feeRows.add(new String[]{"Tạm tính (chưa bao gồm VAT)", formatMoney(contract.get("subtotal"), entry.get("subtotalMonthly"))});
            feeRows.add(new String[]{"Thuế giá trị gia tăng (VAT 10%)", formatMoney(contract.get("vatFee"), entry.get("vatMonthly"))});
            w.drawAmountTable(feeRows, "TỔNG CỘNG / THÁNG (ĐÃ GỒM VAT)",
                    formatMoney(contract.get("totalWithVat"), entry.get("totalWithVatMonthly")));

            String terms = firstNonBlank(contract.get("terms"), entry.get("autoContractTerms"), "Chưa có điều khoản chi tiết.");
            w.drawSectionHeader("III. ĐIỀU KHOẢN & CAM KẾT THỰC HIỆN");
            w.drawParagraphBox(terms);

            if (contract.get("confirmedAt") != null) {
                w.drawNoticeLine((selfRegistered ? "Xác nhận điện tử từ cư dân lúc: " : "Xác nhận điện tử từ đại diện gia đình lúc: ")
                        + formatDateTime(contract.get("confirmedAt")));
            }

            w.drawSignatures(
                    selfRegistered ? "CƯ DÂN TỰ ĐĂNG KÝ (BÊN B)" : "ĐẠI DIỆN GIA ĐÌNH (BÊN B)",
                    firstNonBlank(entry.get("familyClean"), entry.get("family"), ""),
                    isConfirmed ? "Đã xác nhận trên hệ thống" : "(Ký và ghi rõ họ tên)",
                    "ĐẠI DIỆN ELDERCARE CENTER (BÊN A)",
                    "Ban Quản lý Trung tâm ElderCare",
                    "(Ký, đóng dấu và ghi rõ họ tên)"
            );

            w.finish(doc, out);
            return out.toByteArray();
        }
    }

    @SuppressWarnings("unchecked")
    public static byte[] invoicePdf(
            Map<String, Object> entry,
            Map<String, Object> invoice,
            List<Map<String, Object>> transactions
    ) throws IOException {
        String invCode = firstNonBlank(invoice.get("shortCode"), invoice.get("code"), "Chưa có mã");
        String contractCode = firstNonBlank(asMap(entry.get("contract")).get("shortCode"), entry.get("contractShortCode"), "—");
        boolean paid = Boolean.TRUE.equals(invoice.get("paid"));

        BigDecimal roomFee = decimal(invoice.get("roomFee"), BigDecimal.ZERO);
        BigDecimal careFee = decimal(invoice.get("careFee"), BigDecimal.ZERO);
        BigDecimal vatFee = decimal(invoice.get("vatFee"), BigDecimal.ZERO);
        BigDecimal subtotal = roomFee.add(careFee);
        BigDecimal total = decimal(invoice.get("total"), subtotal.add(vatFee));
        BigDecimal verified = decimal(invoice.get("verified"), BigDecimal.ZERO);
        BigDecimal balance = decimal(invoice.get("balance"), total.subtract(verified));
        if (balance.signum() < 0) {
            balance = BigDecimal.ZERO;
        }
        String issueDateText = invoiceDatePhrase(invoice.getOrDefault("issued",invoice.get("lastVerified")));
        boolean isTransferInvoice = str(invoice.get("code")).startsWith("TRF-");
        String periodStart = invoice.get("starts") != null ? shortDateOnly(invoice.get("starts"))
                : firstNonBlank(entry.get("startsVi"), str(entry.get("starts")), "—");
        String periodEnd = invoice.get("ends") != null ? shortDateOnly(invoice.get("ends")) : "";
        String cyclePeriod = (isTransferInvoice ? "Nâng hạng phòng" :
                "MONTHLY".equals(invoice.get("kind")) ? "Định kỳ" : "Chu kỳ đầu")
                + " · Từ " + periodStart + (periodEnd.isEmpty() ? "" : " đến trước " + periodEnd);

        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PdfWriter w = new PdfWriter(doc, "HÓA ĐƠN GTGT #" + invCode);
            w.drawVatInvoiceHeader(invCode, str(entry.get("id")), issueDateText, paid);

            List<String[]> buyerRows = List.of(
                    new String[]{"Đại diện thanh toán (Ông/Bà)",
                            firstNonBlank(entry.get("familyClean"), entry.get("family"), "—")
                                    + suffix(" · CCCD: ", str(entry.get("familyCccd")))
                                    + suffix(" · SĐT: ", str(entry.get("phone")))},
                    new String[]{"Người cao tuổi thụ hưởng",
                            firstNonBlank(entry.get("elderly"), "—")
                                    + suffix(" · CCCD: ", firstNonBlank(entry.get("elderlyCccd"), "—"))},
                    new String[]{"Hợp đồng & Vị trí lưu trú",
                            "HĐ #" + contractCode + (invoice.containsKey("kind") ? "" : " · " + formatBedSummary(entry))},
                    new String[]{"Kỳ lưu trú & Mã thanh toán",
                            cyclePeriod + suffix(" · Mã SePay: ", str(invoice.get("paymentCode")))}
            );
            w.drawBuyerCard(buyerRows);

            List<String[]> items = buildInvoiceItemRows(entry, invoice, roomFee, careFee);
            w.drawVatItemsTable(items, subtotal, vatFee, total);

            w.drawInvoiceKpis(
                    formatMoney(total, BigDecimal.ZERO),
                    formatMoney(verified, BigDecimal.ZERO),
                    formatMoney(balance, BigDecimal.ZERO),
                    paid);

            w.drawSectionHeader("BẢNG KÊ GIAO DỊCH THANH TOÁN ĐÃ XÁC MINH");
            if (transactions == null || transactions.isEmpty()) {
                w.drawNoticeLine("Chưa ghi nhận giao dịch thanh toán được xác minh cho hóa đơn này.");
            } else {
                List<String[]> txRows = new ArrayList<>();
                for (int i = 0; i < transactions.size(); i++) {
                    var tx = transactions.get(i);
                    txRows.add(new String[]{
                            String.valueOf(i + 1),
                            firstNonBlank(tx.get("code"), tx.get("gatewayCode"), "—"),
                            paymentMethodLabel(tx),
                            firstNonBlank(formatDateTime(tx.get("verified")), "—"),
                            formatMoney(tx.get("amount"), BigDecimal.ZERO)
                    });
                }
                w.drawTransactionTable(txRows, formatMoney(verified, BigDecimal.ZERO));
            }

            w.drawInvoiceSignatures(
                    firstNonBlank(entry.get("familyClean"), entry.get("family"), ""),
                    paid ? shortDateOnly(invoice.get("lastVerified")) : null,
                    firstNonBlank(invoice.get("code"), invCode));

            w.finish(doc, out);
            return out.toByteArray();
        }
    }

    @SuppressWarnings("unchecked")
    private static List<String[]> buildInvoiceItemRows(
            Map<String, Object> entry,
            Map<String, Object> invoice,
            BigDecimal roomFee,
            BigDecimal careFee
    ) {
        var rows = new ArrayList<String[]>();
        int idx = 1;
        boolean isTransfer = str(invoice.get("code")).startsWith("TRF-");
        String roomLabel;
        String unit;
        if (isTransfer) {
            Map<String, Object> tr = asMap(entry.get("openTransfer"));
            if (tr.isEmpty()) {
                tr = asMap(entry.get("transfer"));
            }
            String targetType = firstNonBlank(tr.get("targetRoomTypeName"), "");
            roomLabel = "Chênh lệch nâng cấp phòng" + (targetType.isBlank() ? "" : " -> " + targetType);
            unit = "Đợt";
        } else {
            roomLabel = "Tiền phòng lưu trú · " + firstNonBlank(entry.get("roomTypeVi"), entry.get("roomType"), "Tiêu chuẩn");
            unit = "Tháng";
        }
        String roomAmt = formatMoney(roomFee, BigDecimal.ZERO);
        rows.add(new String[]{String.valueOf(idx++), roomLabel, unit, "1", roomAmt, roomAmt});

        if (careFee.signum() > 0) {
            List<Map<String, Object>> services = entry.get("services") instanceof List<?> l
                    ? (List<Map<String, Object>>) (List<?>) l : List.of();
            BigDecimal serviceSum = BigDecimal.ZERO;
            for (var sv : services) {
                serviceSum = serviceSum.add(decimal(sv.get("price"), BigDecimal.ZERO));
            }
            if (!services.isEmpty() && serviceSum.compareTo(careFee) == 0) {
                for (var sv : services) {
                    BigDecimal p = decimal(sv.get("price"), BigDecimal.ZERO);
                    String amt = formatMoney(p, BigDecimal.ZERO);
                    rows.add(new String[]{
                            String.valueOf(idx++),
                            "Dịch vụ · " + firstNonBlank(sv.get("labelVi"), sv.get("label"), "Chăm sóc kèm theo"),
                            "Tháng", "1", amt, amt
                    });
                }
            } else {
                String careAmt = formatMoney(careFee, BigDecimal.ZERO);
                rows.add(new String[]{String.valueOf(idx), "Dịch vụ chăm sóc sức khỏe kèm theo", "Tháng", "1", careAmt, careAmt});
            }
        }
        return rows;
    }

    private static final class PdfWriter {
        private final PDDocument doc;
        private final PDFont regular;
        private final PDFont bold;
        private final PDFont italic;
        private final boolean unicodeFont;
        private final String footerLabel;
        private PDPageContentStream cs;
        private float y;
        private int pageNumber;

        PdfWriter(PDDocument doc, String footerLabel) throws IOException {
            this.doc = doc;
            this.footerLabel = footerLabel;
            FontPair pair = loadFonts(doc);
            this.regular = pair.regular();
            this.bold = pair.bold();
            this.italic = pair.italic();
            this.unicodeFont = pair.unicode();
            openNewPage();
        }

        private void openNewPage() throws IOException {
            if (cs != null) {
                cs.close();
            }
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            pageNumber++;
            cs = new PDPageContentStream(doc, page);
            y = PAGE_H - MARGIN;
            drawFooter(pageNumber);
        }

        private void ensureSpace(float heightNeeded) throws IOException {
            if (y - heightNeeded < BOTTOM_LIMIT) {
                openNewPage();
            }
        }

        private void drawFooter(int num) throws IOException {
            float lineY = 36f;
            cs.setStrokingColor(LINE);
            cs.setLineWidth(0.6f);
            cs.moveTo(MARGIN, lineY + 10f);
            cs.lineTo(PAGE_W - MARGIN, lineY + 10f);
            cs.stroke();
            writeText(regular, 8f, MUTED, MARGIN, lineY - 2f, footerLabel + " · ElderCare Center");
            String pg = "Trang " + num;
            float pw = textWidth(regular, 8f, pg);
            writeText(regular, 8f, MUTED, PAGE_W - MARGIN - pw, lineY - 2f, pg);
        }

        void drawBanner(String leftText, String rightText) throws IOException {
            float barH = 30f;
            ensureSpace(barH + 10f);
            fillRect(MARGIN, y - barH, CONTENT_W, barH, BRAND_DARK);
            writeText(bold, 9.2f, Color.WHITE, MARGIN + 12f, y - 19f, leftText);
            float rw = textWidth(bold, 9.2f, rightText);
            writeText(bold, 9.2f, Color.WHITE, PAGE_W - MARGIN - 12f - rw, y - 19f, rightText);
            y -= (barH + 14f);
        }

        void drawVatInvoiceHeader(String invCode, String admissionId, String dateText, boolean paid) throws IOException {
            float headerH = 80f;
            ensureSpace(headerH + 14f);
            fillRect(MARGIN, y - headerH, CONTENT_W, headerH, BRAND_SOFT);
            strokeRect(MARGIN, y - headerH, CONTENT_W, headerH, BRAND_DARK, 1.0f);

            // Top accent stripe inside invoice frame
            fillRect(MARGIN, y - 4f, CONTENT_W, 4f, VAT_RED);

            // Left: Seller organization info
            float leftX = MARGIN + 10f;
            writeText(bold, 10.5f, BRAND_DARK, leftX, y - 20f, "ELDERCARE CENTER");
            writeText(bold, 7.8f, INK, leftX, y - 33f, "MST: 0109888668");
            writeText(regular, 7.6f, MUTED, leftX, y - 45f, "ĐC: Khu Đô thị Hòa Lạc, Hà Nội");
            writeText(regular, 7.6f, MUTED, leftX, y - 57f, "Hotline: 1900 6868 · cskh@eldercare.vn");

            // Center: Formal Red VAT Title
            float centerX = MARGIN + 278f;
            writeCentered(bold, 13.5f, VAT_RED, centerX, y - 24f, "HÓA ĐƠN GIÁ TRỊ GIA TĂNG");
            writeCentered(bold, 8.2f, MUTED, centerX, y - 38f, "(DỊCH VỤ CHĂM SÓC & LƯU TRÚ)");
            writeCentered(italic, 8.3f, INK, centerX, y - 54f, dateText);

            // Right: Serial/Number + Status badge
            float boxW = 114f;
            float boxX = PAGE_W - MARGIN - boxW - 8f;
            fillRect(boxX, y - 54f, boxW, 44f, Color.WHITE);
            strokeRect(boxX, y - 54f, boxW, 44f, LINE, 0.7f);
            writeText(regular, 7.4f, MUTED, boxX + 6f, y - 21f, "Ký hiệu: 1C26TEC");
            writeText(bold, 7.8f, VAT_RED, boxX + 6f, y - 33f, "Số: " + invCode);
            writeText(regular, 7.4f, INK, boxX + 6f, y - 45f, "Hồ sơ: #" + admissionId);

            String badge = paid ? "ĐÃ THANH TOÁN ĐỦ" : "CHỜ THU ĐỦ";
            fillRect(boxX, y - 74f, boxW, 15f, paid ? BADGE_GREEN_BG : BADGE_AMBER_BG);
            strokeRect(boxX, y - 74f, boxW, 15f, paid ? BADGE_GREEN_FG : BADGE_AMBER_FG, 0.6f);
            writeCentered(bold, 7.4f, paid ? BADGE_GREEN_FG : BADGE_AMBER_FG, boxX + boxW / 2f, y - 69.5f, badge);

            y -= (headerH + 10f);
        }

        void drawBuyerCard(List<String[]> rows) throws IOException {
            float labelW = 148f;
            float valW = CONTENT_W - labelW - 22f;
            float rowH = 18.5f;
            float totalH = 20f + rows.size() * rowH;
            ensureSpace(totalH + 10f);

            fillRect(MARGIN, y - 20f, CONTENT_W, 20f, BRAND_DARK);
            writeText(bold, 8.8f, Color.WHITE, MARGIN + 8f, y - 13.5f, "THÔNG TIN ĐẠI DIỆN THANH TOÁN & CƯ DÂN");
            y -= 20f;

            for (int i = 0; i < rows.size(); i++) {
                String label = rows.get(i)[0];
                String value = rows.get(i)[1];
                List<String> wrapped = wrapText(regular, 8.8f, value, valW);
                float h = Math.max(rowH, wrapped.size() * 12f + 6f);
                ensureSpace(h + 2f);
                fillRect(MARGIN, y - h, CONTENT_W, h, i % 2 == 0 ? Color.WHITE : ROW_ALT);
                strokeRect(MARGIN, y - h, CONTENT_W, h, LINE, 0.45f);
                writeText(bold, 8.6f, MUTED, MARGIN + 8f, y - 12.5f, label + ":");
                float ly = y - 12.5f;
                for (String line : wrapped) {
                    writeText(i == 1 ? bold : regular, 8.8f, INK, MARGIN + labelW + 10f, ly, line);
                    ly -= 12f;
                }
                y -= h;
            }
            y -= 10f;
        }

        void drawVatItemsTable(
                List<String[]> rows,
                BigDecimal subtotal,
                BigDecimal vatFee,
                BigDecimal total
        ) throws IOException {
            float[] cols = {30f, 234f, 44f, 30f, 86f, 87f};
            String[] headers = {"STT", "Tên dịch vụ / khoản thu", "ĐVT", "SL", "Đơn giá", "Thành tiền"};
            float headH = 22f;
            ensureSpace(headH + 40f);
            fillRect(MARGIN, y - headH, CONTENT_W, headH, BRAND_DARK);
            float cx = MARGIN;
            for (int c = 0; c < cols.length; c++) {
                if (c >= 4) {
                    float tw = textWidth(bold, 8.5f, headers[c]);
                    writeText(bold, 8.5f, Color.WHITE, cx + cols[c] - 6f - tw, y - 14.5f, headers[c]);
                } else if (c == 0 || c == 2 || c == 3) {
                    writeCentered(bold, 8.5f, Color.WHITE, cx + cols[c] / 2f, y - 14.5f, headers[c]);
                } else {
                    writeText(bold, 8.5f, Color.WHITE, cx + 6f, y - 14.5f, headers[c]);
                }
                cx += cols[c];
            }
            y -= headH;

            for (int r = 0; r < rows.size(); r++) {
                String[] row = rows.get(r);
                List<String> descLines = wrapText(regular, 8.8f, row[1], cols[1] - 12f);
                float rh = Math.max(20f, descLines.size() * 12f + 7f);
                ensureSpace(rh + 2f);
                fillRect(MARGIN, y - rh, CONTENT_W, rh, r % 2 == 0 ? Color.WHITE : ROW_ALT);
                strokeRect(MARGIN, y - rh, CONTENT_W, rh, LINE, 0.45f);

                float colX = MARGIN;
                writeCentered(regular, 8.7f, MUTED, colX + cols[0] / 2f, y - 13f, row[0]);
                drawVLine(colX + cols[0], y, y - rh, LINE, 0.4f);
                colX += cols[0];

                float ly = y - 13f;
                for (String dl : descLines) {
                    writeText(regular, 8.8f, INK, colX + 6f, ly, dl);
                    ly -= 12f;
                }
                drawVLine(colX + cols[1], y, y - rh, LINE, 0.4f);
                colX += cols[1];

                writeCentered(regular, 8.5f, MUTED, colX + cols[2] / 2f, y - 13f, row[2]);
                drawVLine(colX + cols[2], y, y - rh, LINE, 0.4f);
                colX += cols[2];

                writeCentered(regular, 8.7f, INK, colX + cols[3] / 2f, y - 13f, row[3]);
                drawVLine(colX + cols[3], y, y - rh, LINE, 0.4f);
                colX += cols[3];

                float pW = textWidth(regular, 8.7f, row[4]);
                writeText(regular, 8.7f, INK, colX + cols[4] - 6f - pW, y - 13f, row[4]);
                drawVLine(colX + cols[4], y, y - rh, LINE, 0.4f);
                colX += cols[4];

                float aW = textWidth(bold, 8.7f, row[5]);
                writeText(bold, 8.7f, INK, colX + cols[5] - 6f - aW, y - 13f, row[5]);
                y -= rh;
            }

            // Summary lines aligned cleanly
            float summaryValW = cols[4] + cols[5];
            float summaryLblW = CONTENT_W - summaryValW;
            drawSummaryTableRow(summaryLblW, summaryValW, "Cộng tiền dịch vụ (chưa VAT):", formatMoney(subtotal, BigDecimal.ZERO), false, Color.WHITE, INK);
            drawSummaryTableRow(summaryLblW, summaryValW, "Thuế suất GTGT: 10%   |   Tiền thuế GTGT:", formatMoney(vatFee, BigDecimal.ZERO), false, ROW_ALT, INK);
            drawSummaryTableRow(summaryLblW, summaryValW, "TỔNG CỘNG TIỀN THANH TOÁN (GỒM VAT):", formatMoney(total, BigDecimal.ZERO), true, BRAND_MINT, BRAND_DARK);

            String inWords = "Số tiền viết bằng chữ: " + vndInWords(total);
            List<String> wordLines = wrapText(italic, 8.8f, inWords, CONTENT_W - 16f);
            float wordH = Math.max(20f, wordLines.size() * 12f + 8f);
            ensureSpace(wordH + 8f);
            fillRect(MARGIN, y - wordH, CONTENT_W, wordH, Color.WHITE);
            strokeRect(MARGIN, y - wordH, CONTENT_W, wordH, LINE, 0.5f);
            float wy = y - 13f;
            for (String wl : wordLines) {
                writeText(italic, 8.8f, INK, MARGIN + 8f, wy, wl);
                wy -= 12f;
            }
            y -= (wordH + 10f);
        }

        private void drawSummaryTableRow(
                float lblW, float valW, String label, String amount, boolean highlight, Color bg, Color fg
        ) throws IOException {
            float h = highlight ? 22f : 19f;
            ensureSpace(h + 2f);
            fillRect(MARGIN, y - h, CONTENT_W, h, bg);
            strokeRect(MARGIN, y - h, CONTENT_W, h, highlight ? BRAND_DARK : LINE, highlight ? 0.85f : 0.45f);
            float lw = textWidth(bold, highlight ? 9.2f : 8.6f, label);
            writeText(bold, highlight ? 9.2f : 8.6f, fg, MARGIN + lblW - 8f - lw, y - (highlight ? 14.5f : 12.8f), label);
            drawVLine(MARGIN + lblW, y, y - h, highlight ? BRAND_DARK : LINE, 0.45f);
            float vw = textWidth(bold, highlight ? 9.8f : 8.8f, amount);
            writeText(bold, highlight ? 9.8f : 8.8f, fg, PAGE_W - MARGIN - 6f - vw, y - (highlight ? 14.5f : 12.8f), amount);
            y -= h;
        }

        void drawInvoiceKpis(String totalText, String verifiedText, String balanceText, boolean paid) throws IOException {
            float h = 38f;
            float gap = 8f;
            float boxW = (CONTENT_W - gap * 2) / 3f;
            ensureSpace(h + 12f);

            drawKpiBox(MARGIN, boxW, h, "TỔNG PHẢI THANH TOÁN", totalText, ROW_ALT, LINE, MUTED, INK);
            drawKpiBox(MARGIN + boxW + gap, boxW, h, "ĐÃ XÁC MINH THANH TOÁN", verifiedText, BRAND_SOFT, BRAND_DARK, BRAND_DARK, BRAND_DARK);
            drawKpiBox(MARGIN + (boxW + gap) * 2, boxW, h, "SỐ TIỀN CÒN THIẾU", balanceText,
                    paid ? BADGE_GREEN_BG : BADGE_AMBER_BG,
                    paid ? BADGE_GREEN_FG : BADGE_AMBER_FG,
                    paid ? BADGE_GREEN_FG : BADGE_AMBER_FG,
                    paid ? BADGE_GREEN_FG : VAT_RED);
            y -= (h + 12f);
        }

        private void drawKpiBox(
                float x, float w, float h, String lbl, String val,
                Color bg, Color border, Color lblColor, Color valColor
        ) throws IOException {
            fillRect(x, y - h, w, h, bg);
            strokeRect(x, y - h, w, h, border, 0.65f);
            writeText(bold, 7.3f, lblColor, x + 8f, y - 13f, lbl);
            writeText(bold, 11.2f, valColor, x + 8f, y - 29f, val);
        }

        void drawTransactionTable(List<String[]> rows, String verifiedTotal) throws IOException {
            float[] cols = {30f, 145f, 126f, 115f, 95f};
            String[] headers = {"STT", "Mã giao dịch", "Phương thức / Kênh", "Thời gian xác minh", "Số tiền"};
            float headH = 20f;
            ensureSpace(headH + 38f);
            fillRect(MARGIN, y - headH, CONTENT_W, headH, BRAND_SOFT);
            strokeRect(MARGIN, y - headH, CONTENT_W, headH, LINE, 0.5f);
            float cx = MARGIN;
            for (int c = 0; c < cols.length; c++) {
                if (c == 4) {
                    float tw = textWidth(bold, 8.2f, headers[c]);
                    writeText(bold, 8.2f, BRAND_DARK, cx + cols[c] - 6f - tw, y - 13.5f, headers[c]);
                } else if (c == 0) {
                    writeCentered(bold, 8.2f, BRAND_DARK, cx + cols[0] / 2f, y - 13.5f, headers[0]);
                } else {
                    writeText(bold, 8.2f, BRAND_DARK, cx + 6f, y - 13.5f, headers[c]);
                }
                cx += cols[c];
            }
            y -= headH;

            for (int r = 0; r < rows.size(); r++) {
                String[] row = rows.get(r);
                float rh = 19f;
                ensureSpace(rh + 2f);
                fillRect(MARGIN, y - rh, CONTENT_W, rh, r % 2 == 0 ? Color.WHITE : ROW_ALT);
                strokeRect(MARGIN, y - rh, CONTENT_W, rh, LINE, 0.45f);
                float x = MARGIN;
                writeCentered(regular, 8.3f, MUTED, x + cols[0] / 2f, y - 13f, row[0]);
                drawVLine(x + cols[0], y, y - rh, LINE, 0.4f);
                x += cols[0];
                writeText(bold, 8.2f, INK, x + 6f, y - 13f, truncateWidth(bold, 8.2f, row[1], cols[1] - 10f));
                drawVLine(x + cols[1], y, y - rh, LINE, 0.4f);
                x += cols[1];
                writeText(regular, 8.3f, INK, x + 6f, y - 13f, truncateWidth(regular, 8.3f, row[2], cols[2] - 10f));
                drawVLine(x + cols[2], y, y - rh, LINE, 0.4f);
                x += cols[2];
                writeText(regular, 8.2f, MUTED, x + 6f, y - 13f, row[3]);
                drawVLine(x + cols[3], y, y - rh, LINE, 0.4f);
                x += cols[3];
                float aw = textWidth(bold, 8.5f, row[4]);
                writeText(bold, 8.5f, BRAND_DARK, x + cols[4] - 6f - aw, y - 13f, row[4]);
                y -= rh;
            }
            float footH = 20f;
            ensureSpace(footH + 8f);
            fillRect(MARGIN, y - footH, CONTENT_W, footH, BRAND_SOFT);
            strokeRect(MARGIN, y - footH, CONTENT_W, footH, BRAND_DARK, 0.65f);
            writeText(bold, 8.5f, BRAND_DARK, MARGIN + 8f, y - 13.5f, "TỔNG CỘNG ĐÃ XÁC MINH QUA CÁC ĐỢT");
            float tw = textWidth(bold, 9f, verifiedTotal);
            writeText(bold, 9f, BRAND_DARK, PAGE_W - MARGIN - 6f - tw, y - 13.5f, verifiedTotal);
            y -= (footH + 10f);
        }

        void drawInvoiceSignatures(String payerName, String paidDateText, String lookupCode) throws IOException {
            ensureSpace(105f);
            y -= 4f;
            float halfW = (CONTENT_W - 24f) / 2f;
            float leftCenter = MARGIN + halfW / 2f;
            float rightCenter = MARGIN + halfW + 24f + halfW / 2f;
            writeCentered(bold, 9.2f, INK, leftCenter, y, "NGƯỜI NỘP TIỀN / ĐẠI DIỆN GIA ĐÌNH");
            writeCentered(bold, 9.2f, INK, rightCenter, y, "ĐẠI DIỆN ELDERCARE CENTER");
            y -= 12f;
            writeCentered(italic, 8.2f, MUTED, leftCenter, y, "(Ký, ghi rõ họ tên)");
            writeCentered(italic, 8.2f, MUTED, rightCenter, y, "(Ký, đóng dấu điện tử)");
            y -= 8f;

            if (paidDateText != null) {
                float stampW = 148f;
                float stampH = 38f;
                float sx = rightCenter - stampW / 2f;
                float sy = y - stampH;
                fillRect(sx, sy, stampW, stampH, VAT_RED_BG);
                strokeRect(sx, sy, stampW, stampH, VAT_RED, 1.4f);
                strokeRect(sx + 2.5f, sy + 2.5f, stampW - 5f, stampH - 5f, VAT_RED, 0.55f);
                writeCentered(bold, 7.6f, VAT_RED, rightCenter, y - 12f, "ELDERCARE CENTER");
                writeCentered(bold, 9.2f, VAT_RED, rightCenter, y - 24f, "ĐÃ THU ĐỦ TIỀN");
                writeCentered(regular, 7.2f, VAT_RED, rightCenter, y - 34f, "Ngày xác nhận: " + paidDateText);
            }

            y -= 48f;
            if (!payerName.isBlank()) {
                writeCentered(bold, 9.2f, INK, leftCenter, y, payerName);
            }
            writeCentered(bold, 9.2f, INK, rightCenter, y, "Bộ phận Tài chính - Thu ngân");
            y -= 16f;
            writeText(italic, 7.6f, MUTED, MARGIN, y, "Mã tra cứu hóa đơn: " + lookupCode + " · Chứng từ có giá trị đối soát nội bộ và thanh toán qua SePay.");
            y -= 10f;
        }

        void drawTitleBlock(String title, String subtitle, String badge, boolean okTone) throws IOException {
            ensureSpace(46f);
            writeText(bold, 15.5f, INK, MARGIN, y - 4f, title);
            if (badge != null && !badge.isBlank()) {
                float bw = textWidth(bold, 8.5f, badge) + 18f;
                float bx = PAGE_W - MARGIN - bw;
                fillRect(bx, y - 9f, bw, 19f, okTone ? BADGE_GREEN_BG : BADGE_AMBER_BG);
                writeText(bold, 8.5f, okTone ? BADGE_GREEN_FG : BADGE_AMBER_FG, bx + 9f, y - 2.5f, badge);
            }
            y -= 20f;
            writeText(regular, 9.5f, MUTED, MARGIN, y, subtitle);
            y -= 10f;
            drawHLine(y, LINE, 0.8f);
            y -= 14f;
        }

        void drawSectionHeader(String heading) throws IOException {
            ensureSpace(26f);
            y -= 4f;
            fillRect(MARGIN, y - 18f, CONTENT_W, 18f, BRAND_SOFT);
            writeText(bold, 9.5f, BRAND_DARK, MARGIN + 8f, y - 12.5f, heading);
            y -= 24f;
        }

        void drawKeyValueBox(List<String[]> rows) throws IOException {
            float fontSize = 9.2f;
            float labelW = 148f;
            float valW = CONTENT_W - labelW - 22f;
            float rowPad = 5.5f;
            for (int i = 0; i < rows.size(); i++) {
                String label = rows.get(i)[0];
                String value = rows.get(i)[1];
                List<String> wrapped = wrapText(regular, fontSize, value, valW);
                float rowH = Math.max(18f, wrapped.size() * 12.5f + rowPad * 2 - 4f);
                ensureSpace(rowH + 2f);
                fillRect(MARGIN, y - rowH, CONTENT_W, rowH, i % 2 == 0 ? Color.WHITE : ROW_ALT);
                strokeRect(MARGIN, y - rowH, CONTENT_W, rowH, LINE, 0.4f);
                writeText(bold, fontSize, MUTED, MARGIN + 8f, y - 12.5f, label);
                float lineY = y - 12.5f;
                for (String line : wrapped) {
                    writeText(regular, fontSize, INK, MARGIN + labelW + 10f, lineY, line);
                    lineY -= 12.5f;
                }
                y -= rowH;
            }
            y -= 10f;
        }

        void drawAmountTable(List<String[]> rows, String totalLabel, String totalValue) throws IOException {
            float fontSize = 9.2f;
            float valColW = 118f;
            float descColW = CONTENT_W - valColW - 20f;
            for (int i = 0; i < rows.size(); i++) {
                String desc = rows.get(i)[0];
                String val = rows.get(i)[1];
                List<String> wrapped = wrapText(regular, fontSize, desc, descColW);
                float rowH = Math.max(19f, wrapped.size() * 12.5f + 7f);
                ensureSpace(rowH + 2f);
                fillRect(MARGIN, y - rowH, CONTENT_W, rowH, i % 2 == 0 ? Color.WHITE : ROW_ALT);
                strokeRect(MARGIN, y - rowH, CONTENT_W, rowH, LINE, 0.4f);
                float lineY = y - 13f;
                for (String line : wrapped) {
                    writeText(regular, fontSize, INK, MARGIN + 8f, lineY, line);
                    lineY -= 12.5f;
                }
                float vw = textWidth(bold, fontSize, val);
                writeText(bold, fontSize, INK, PAGE_W - MARGIN - 8f - vw, y - 13f, val);
                y -= rowH;
            }
            float totalH = 24f;
            ensureSpace(totalH + 8f);
            fillRect(MARGIN, y - totalH, CONTENT_W, totalH, BRAND_SOFT);
            strokeRect(MARGIN, y - totalH, CONTENT_W, totalH, BRAND_DARK, 0.8f);
            writeText(bold, 9.8f, BRAND_DARK, MARGIN + 8f, y - 15.5f, totalLabel);
            float tw = textWidth(bold, 10.2f, totalValue);
            writeText(bold, 10.2f, BRAND_DARK, PAGE_W - MARGIN - 8f - tw, y - 15.5f, totalValue);
            y -= (totalH + 12f);
        }

        void drawParagraphBox(String body) throws IOException {
            float fontSize = 9.2f;
            float lineH = 13.5f;
            List<String> lines = wrapParagraphs(regular, fontSize, body, CONTENT_W - 18f);
            int idx = 0;
            while (idx < lines.size()) {
                float available = y - BOTTOM_LIMIT - 16f;
                int maxLines = Math.max(1, (int) Math.floor(available / lineH));
                int end = Math.min(lines.size(), idx + maxLines);
                int count = end - idx;
                float boxH = count * lineH + 14f;
                fillRect(MARGIN, y - boxH, CONTENT_W, boxH, ROW_ALT);
                strokeRect(MARGIN, y - boxH, CONTENT_W, boxH, LINE, 0.5f);
                float lineY = y - 14f;
                for (int i = idx; i < end; i++) {
                    writeText(regular, fontSize, INK, MARGIN + 9f, lineY, lines.get(i));
                    lineY -= lineH;
                }
                y -= (boxH + 8f);
                idx = end;
                if (idx < lines.size()) {
                    openNewPage();
                }
            }
        }

        void drawNoticeLine(String message) throws IOException {
            float fontSize = 9f;
            List<String> lines = wrapText(regular, fontSize, message, CONTENT_W - 16f);
            float boxH = lines.size() * 13f + 10f;
            ensureSpace(boxH + 6f);
            fillRect(MARGIN, y - boxH, CONTENT_W, boxH, BRAND_SOFT);
            strokeRect(MARGIN, y - boxH, CONTENT_W, boxH, LINE, 0.5f);
            float ly = y - 13f;
            for (String line : lines) {
                writeText(regular, fontSize, BRAND_DARK, MARGIN + 8f, ly, line);
                ly -= 13f;
            }
            y -= (boxH + 10f);
        }

        void drawSignatures(
                String leftTitle, String leftName, String leftHint,
                String rightTitle, String rightName, String rightHint
        ) throws IOException {
            ensureSpace(92f);
            y -= 8f;
            float halfW = (CONTENT_W - 24f) / 2f;
            float leftCenter = MARGIN + halfW / 2f;
            float rightCenter = MARGIN + halfW + 24f + halfW / 2f;
            writeCentered(bold, 9.5f, INK, leftCenter, y, leftTitle);
            writeCentered(bold, 9.5f, INK, rightCenter, y, rightTitle);
            y -= 13f;
            writeCentered(regular, 8.5f, MUTED, leftCenter, y, leftHint);
            writeCentered(regular, 8.5f, MUTED, rightCenter, y, rightHint);
            y -= 42f;
            if (!leftName.isBlank()) {
                writeCentered(bold, 9.5f, INK, leftCenter, y, leftName);
            }
            if (!rightName.isBlank()) {
                writeCentered(bold, 9.5f, INK, rightCenter, y, rightName);
            }
            y -= 16f;
        }

        void finish(PDDocument doc, ByteArrayOutputStream out) throws IOException {
            if (cs != null) {
                cs.close();
                cs = null;
            }
            doc.save(out);
        }

        private void writeCentered(PDFont font, float size, Color color, float centerX, float ty, String text)
                throws IOException {
            String safe = sanitize(font, text);
            float w = textWidthRaw(font, size, safe);
            writeTextRaw(font, size, color, centerX - w / 2f, ty, safe);
        }

        private void writeText(PDFont font, float size, Color color, float tx, float ty, String text)
                throws IOException {
            writeTextRaw(font, size, color, tx, ty, sanitize(font, text));
        }

        private void writeTextRaw(PDFont font, float size, Color color, float tx, float ty, String safe)
                throws IOException {
            cs.beginText();
            cs.setFont(font, size);
            cs.setNonStrokingColor(color);
            cs.newLineAtOffset(tx, ty);
            cs.showText(safe);
            cs.endText();
        }

        private float textWidth(PDFont font, float size, String text) {
            return textWidthRaw(font, size, sanitize(font, text));
        }

        private float textWidthRaw(PDFont font, float size, String safe) {
            try {
                return font.getStringWidth(safe) / 1000f * size;
            } catch (IOException | IllegalArgumentException ex) {
                return safe.length() * size * 0.5f;
            }
        }

        private void fillRect(float x, float bottomY, float w, float h, Color color) throws IOException {
            cs.setNonStrokingColor(color);
            cs.addRect(x, bottomY, w, h);
            cs.fill();
        }

        private void strokeRect(float x, float bottomY, float w, float h, Color color, float width) throws IOException {
            cs.setStrokingColor(color);
            cs.setLineWidth(width);
            cs.addRect(x, bottomY, w, h);
            cs.stroke();
        }

        private void drawHLine(float ly, Color color, float width) throws IOException {
            cs.setStrokingColor(color);
            cs.setLineWidth(width);
            cs.moveTo(MARGIN, ly);
            cs.lineTo(PAGE_W - MARGIN, ly);
            cs.stroke();
        }

        private void drawVLine(float vx, float topY, float bottomY, Color color, float width) throws IOException {
            cs.setStrokingColor(color);
            cs.setLineWidth(width);
            cs.moveTo(vx, topY);
            cs.lineTo(vx, bottomY);
            cs.stroke();
        }

        private String truncateWidth(PDFont font, float size, String text, float maxW) {
            String safe = sanitize(font, text);
            if (textWidthRaw(font, size, safe) <= maxW) {
                return safe;
            }
            while (safe.length() > 3 && textWidthRaw(font, size, safe + "...") > maxW) {
                safe = safe.substring(0, safe.length() - 1);
            }
            return safe + "...";
        }

        private List<String> wrapParagraphs(PDFont font, float size, String text, float maxW) {
            var out = new ArrayList<String>();
            String normalized = text == null ? "" : text.replace("\r\n", "\n").replace('\r', '\n');
            for (String para : normalized.split("\n", -1)) {
                if (para.isBlank()) {
                    out.add("");
                } else {
                    out.addAll(wrapText(font, size, para, maxW));
                }
            }
            return out;
        }

        private List<String> wrapText(PDFont font, float size, String text, float maxW) {
            var lines = new ArrayList<String>();
            String safe = sanitize(font, text);
            String[] words = safe.split("\\s+");
            var current = new StringBuilder();
            for (String word : words) {
                if (word.isEmpty()) {
                    continue;
                }
                String candidate = current.isEmpty() ? word : current + " " + word;
                if (textWidthRaw(font, size, candidate) <= maxW) {
                    current.setLength(0);
                    current.append(candidate);
                } else if (current.isEmpty()) {
                    lines.add(word);
                } else {
                    lines.add(current.toString());
                    current.setLength(0);
                    current.append(word);
                }
            }
            if (!current.isEmpty()) {
                lines.add(current.toString());
            }
            if (lines.isEmpty()) {
                lines.add("");
            }
            return lines;
        }

        private String sanitize(PDFont font, String input) {
            if (input == null) {
                return "";
            }
            String clean = input.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ');
            if (!unicodeFont) {
                clean = toAscii(clean);
            }
            var sb = new StringBuilder(clean.length());
            for (int i = 0; i < clean.length(); i++) {
                char c = clean.charAt(i);
                if (c < ' ') {
                    continue;
                }
                String ch = String.valueOf(c);
                try {
                    font.encode(ch);
                    sb.append(c);
                } catch (IOException | IllegalArgumentException ex) {
                    if (c == '₫') {
                        sb.append('d');
                    } else if (c == '→') {
                        sb.append("->");
                    } else if (c == '·') {
                        sb.append('-');
                    } else {
                        String ascii = toAscii(ch);
                        for (int j = 0; j < ascii.length(); j++) {
                            try {
                                font.encode(String.valueOf(ascii.charAt(j)));
                                sb.append(ascii.charAt(j));
                            } catch (IOException | IllegalArgumentException ignored) {
                                sb.append(' ');
                            }
                        }
                    }
                }
            }
            return sb.toString();
        }
    }

    private record FontPair(PDFont regular, PDFont bold, PDFont italic, boolean unicode) {}

    private static FontPair loadFonts(PDDocument doc) {
        PDFont regular = null;
        for (Path p : REGULAR_FONT_PATHS) {
            if (Files.isRegularFile(p)) {
                try {
                    regular = PDType0Font.load(doc, p.toFile());
                    break;
                } catch (IOException ignored) {
                }
            }
        }
        PDFont bold = null;
        PDFont italic = null;
        if (regular != null) {
            for (Path p : BOLD_FONT_PATHS) {
                if (Files.isRegularFile(p)) {
                    try {
                        bold = PDType0Font.load(doc, p.toFile());
                        break;
                    } catch (IOException ignored) {
                    }
                }
            }
            for (Path p : ITALIC_FONT_PATHS) {
                if (Files.isRegularFile(p)) {
                    try {
                        italic = PDType0Font.load(doc, p.toFile());
                        break;
                    } catch (IOException ignored) {
                    }
                }
            }
        }
        if (regular != null) {
            return new FontPair(regular, bold != null ? bold : regular, italic != null ? italic : regular, true);
        }
        return new FontPair(
                new PDType1Font(Standard14Fonts.FontName.HELVETICA),
                new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD),
                new PDType1Font(Standard14Fonts.FontName.HELVETICA_OBLIQUE),
                false);
    }

    private static String toAscii(String text) {
        String norm = Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .replace('đ', 'd')
                .replace('Đ', 'D')
                .replace("₫", " VND")
                .replace("→", "->")
                .replace("·", "-")
                .replace("–", "-")
                .replace("—", "-");
        return norm;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object value) {
        return value instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
    }

    private static String str(Object value) {
        return value == null ? "" : value.toString().trim();
    }

    private static String firstNonBlank(Object... values) {
        for (Object v : values) {
            String s = str(v);
            if (!s.isEmpty()) {
                return s;
            }
        }
        return "";
    }

    private static String suffix(String prefix, String value) {
        return value == null || value.isBlank() ? "" : prefix + value.trim();
    }

    private static BigDecimal decimal(Object value, BigDecimal fallback) {
        if (value instanceof BigDecimal bd) {
            return bd;
        }
        if (value instanceof Number n) {
            return BigDecimal.valueOf(n.doubleValue());
        }
        return fallback;
    }

    private static String formatMoney(Object primary, Object fallback) {
        BigDecimal amt = decimal(primary, null);
        if (amt == null) {
            amt = decimal(fallback, BigDecimal.ZERO);
        }
        return NumberFormat.getIntegerInstance(VI_LOCALE).format(amt) + " đ";
    }

    private static String formatBedSummary(Map<String, Object> entry) {
        String room = str(entry.get("room"));
        String bed = str(entry.get("bed"));
        if (room.isEmpty() && bed.isEmpty()) {
            return "Chưa xếp giường";
        }
        String loc = firstNonBlank(entry.get("building"), "");
        String floor = str(entry.get("floor"));
        return "Phòng " + room + " · Giường " + bed
                + (loc.isEmpty() ? "" : " (" + loc + (floor.isEmpty() ? "" : " · Tầng " + floor) + ")");
    }

    private static String contractStatusLabel(String status) {
        return switch (status) {
            case "CONFIRMED", "ADMITTED" -> "ĐÃ XÁC NHẬN";
            case "WAITING_CONFIRMATION" -> "CHỜ GIA ĐÌNH XÁC NHẬN";
            case "WAITING_CONTRACT_APPROVAL" -> "CHỜ QUẢN LÝ DUYỆT";
            case "CONTRACT_CHANGES" -> "CẦN CHỈNH SỬA";
            default -> "ĐANG SOẠN THẢO";
        };
    }

    private static String formatDateTime(Object value) {
        if (value instanceof Timestamp ts) {
            return ts.toLocalDateTime().format(DT_FORMAT);
        }
        if (value instanceof LocalDateTime ldt) {
            return ldt.format(DT_FORMAT);
        }
        String raw = str(value);
        if (raw.length() >= 16) {
            try {
                return LocalDateTime.parse(raw.substring(0, 16).replace(' ', 'T')).format(DT_FORMAT);
            } catch (RuntimeException ignored) {
            }
        }
        return raw;
    }

    private static String paymentMethodLabel(Map<String, Object> tx) {
        String method = str(tx.get("method"));
        String code = str(tx.get("code"));
        String gatewayName = str(tx.get("gatewayName"));
        if ("CASH".equals(method)) {
            return "Tiền mặt";
        }
        if (!gatewayName.isEmpty()) {
            return gatewayName;
        }
        if (code.startsWith("SEPAYPG-")) {
            return "Cổng SePay";
        }
        if (code.startsWith("SEPAY-")) {
            return "Chuyển khoản SePay";
        }
        return "Chuyển khoản";
    }

    private static String invoiceDatePhrase(Object value) {
        LocalDate d = parseLocalDate(value);
        return String.format("Ngày %02d tháng %02d năm %04d", d.getDayOfMonth(), d.getMonthValue(), d.getYear());
    }

    private static String shortDateOnly(Object value) {
        LocalDate d = parseLocalDate(value);
        return String.format("%02d/%02d/%04d", d.getDayOfMonth(), d.getMonthValue(), d.getYear());
    }

    private static LocalDate parseLocalDate(Object value) {
        if (value instanceof Timestamp ts) {
            return ts.toLocalDateTime().toLocalDate();
        }
        if (value instanceof LocalDateTime ldt) {
            return ldt.toLocalDate();
        }
        String raw = str(value);
        if (raw.length() >= 10) {
            try {
                return LocalDate.parse(raw.substring(0, 10));
            } catch (RuntimeException ignored) {
            }
        }
        return LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
    }

    /** Converts a whole VND amount into formal Vietnamese invoice words. */
    static String vndInWords(BigDecimal amount) {
        long n = amount == null ? 0L : Math.max(0L, amount.longValue());
        if (n == 0L) {
            return "Không đồng.";
        }
        String[] digits = {"không", "một", "hai", "ba", "bốn", "năm", "sáu", "bảy", "tám", "chín"};
        String[] scales = {"", " nghìn", " triệu", " tỷ", " nghìn tỷ"};
        var parts = new ArrayList<String>();
        int scaleIdx = 0;
        while (n > 0) {
            int group = (int) (n % 1000);
            n /= 1000;
            if (group > 0) {
                String text = readThreeDigits(group, n > 0, digits);
                parts.addFirst(text + scales[scaleIdx]);
            }
            scaleIdx++;
        }
        String joined = String.join(" ", parts).replaceAll("\\s+", " ").trim();
        if (joined.isEmpty()) {
            return "Không đồng.";
        }
        return Character.toUpperCase(joined.charAt(0)) + joined.substring(1) + " đồng chẵn.";
    }

    private static String readThreeDigits(int num, boolean hasHigherGroup, String[] digits) {
        int hundreds = num / 100;
        int tens = (num % 100) / 10;
        int ones = num % 10;
        var sb = new StringBuilder();
        if (hundreds > 0 || hasHigherGroup) {
            sb.append(digits[hundreds]).append(" trăm");
            if (tens == 0 && ones > 0) {
                sb.append(" linh");
            }
        }
        if (tens == 1) {
            sb.append(" mười");
        } else if (tens > 1) {
            sb.append(" ").append(digits[tens]).append(" mươi");
        }
        if (ones > 0) {
            if (ones == 1 && tens > 1) {
                sb.append(" mốt");
            } else if (ones == 5 && tens >= 1) {
                sb.append(" lăm");
            } else if (ones == 4 && tens > 1) {
                sb.append(" tư");
            } else {
                sb.append(" ").append(digits[ones]);
            }
        }
        return sb.toString().trim();
    }
}

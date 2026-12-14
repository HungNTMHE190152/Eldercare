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
import java.time.LocalDateTime;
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
        if (contract.isEmpty()) {
            return false;
        }
        writeHttpResponse(response, contractPdf(entry), filename, method, asAttachment);
        return true;
    }

    @SuppressWarnings("unchecked")
    public static boolean writeInvoicePdfResponse(
            HttpServletResponse response,
            Map<String, Object> entry,
            String filename,
            String method,
            boolean asAttachment
    ) throws IOException {
        Map<String, Object> invoice = asMap(entry.get("initialPayment"));
        if (invoice.isEmpty() || Boolean.TRUE.equals(invoice.get("conflict"))) {
            return false;
        }
        List<Map<String, Object>> txs = entry.get("paymentTransactions") instanceof List<?> l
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
        String contractCode = firstNonBlank(contract.get("shortCode"), contract.get("code"), "Chưa cấp mã");
        String statusLabel = contractStatusLabel(str(entry.get("status")));
        boolean isConfirmed = "CONFIRMED".equals(entry.get("status")) || "ADMITTED".equals(entry.get("status"))
                || contract.get("confirmedAt") != null;

        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PdfWriter w = new PdfWriter(doc, "HỢP ĐỒNG LƯU TRÚ · MÃ " + contractCode);
            w.drawBanner("ELDERCARE CENTER · VIỆN DƯỠNG LÃO & CHĂM SÓC SỨC KHỎE", "HỢP ĐỒNG #" + contractCode);
            w.drawTitleBlock(
                    "HỢP ĐỒNG DỊCH VỤ CHĂM SÓC & LƯU TRÚ",
                    "Hồ sơ #" + str(entry.get("id")) + " · Hiệu lực: "
                            + firstNonBlank(contract.get("startDateVi"), entry.get("startsVi"), "—")
                            + " -> " + firstNonBlank(contract.get("endDateVi"), entry.get("endsVi"), "—"),
                    statusLabel, isConfirmed);

            w.drawSectionHeader("I. THÔNG TIN CÁC BÊN & NGƯỜI CAO TUỔI THỤ HƯỞNG");
            List<String[]> partyRows = List.of(
                    new String[]{"Bên A (Đơn vị cung cấp)", "ElderCare Center · Trung tâm Chăm sóc Người cao tuổi"},
                    new String[]{"Bên B (Đại diện gia đình)", firstNonBlank(entry.get("familyClean"), entry.get("family"), "—")
                            + suffix(" · Quan hệ: ", str(entry.get("relationship")))},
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

            w.drawSectionHeader("II. CHI PHÍ DỊCH VỤ HÀNG THÁNG (CHU KỲ 30 NGÀY)");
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
            w.drawAmountTable(feeRows, "TỔNG CỘNG / CHU KỲ 30 NGÀY (ĐÃ GỒM VAT)",
                    formatMoney(contract.get("totalWithVat"), entry.get("totalWithVatMonthly")));

            String terms = firstNonBlank(contract.get("terms"), "Chưa có điều khoản chi tiết.");
            w.drawSectionHeader("III. ĐIỀU KHOẢN & CAM KẾT THỰC HIỆN");
            w.drawParagraphBox(terms);

            if (contract.get("confirmedAt") != null) {
                w.drawNoticeLine("Xác nhận điện tử từ đại diện gia đình lúc: " + formatDateTime(contract.get("confirmedAt")));
            }

            w.drawSignatures(
                    "ĐẠI DIỆN GIA ĐÌNH (BÊN B)",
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

    public static byte[] invoicePdf(
            Map<String, Object> entry,
            Map<String, Object> invoice,
            List<Map<String, Object>> transactions
    ) throws IOException {
        String invCode = firstNonBlank(invoice.get("shortCode"), invoice.get("code"), "Chưa có mã");
        String contractCode = firstNonBlank(asMap(entry.get("contract")).get("shortCode"), entry.get("contractShortCode"), "—");
        boolean paid = Boolean.TRUE.equals(invoice.get("paid"));

        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PdfWriter w = new PdfWriter(doc, "HÓA ĐƠN & BIÊN NHẬN · MÃ " + invCode);
            w.drawBanner("ELDERCARE CENTER · PHIẾU THU & HÓA ĐƠN DỊCH VỤ ĐẦU KỲ", "HÓA ĐƠN #" + invCode);
            w.drawTitleBlock(
                    "HÓA ĐƠN & BIÊN NHẬN THANH TOÁN ĐẦU KỲ",
                    "Hồ sơ #" + str(entry.get("id")) + " · Hợp đồng #" + contractCode
                            + suffix(" · Mã SePay: ", str(invoice.get("paymentCode"))),
                    paid ? "ĐÃ THANH TOÁN ĐỦ" : "CHỜ THU ĐỦ", paid);

            w.drawSectionHeader("I. THÔNG TIN THANH TOÁN & NGƯỜI THỤ HƯỞNG");
            List<String[]> infoRows = List.of(
                    new String[]{"Mã hóa đơn hệ thống", firstNonBlank(invoice.get("code"), invCode)},
                    new String[]{"Mã thanh toán / Nội dung CK", firstNonBlank(invoice.get("paymentCode"), "—")},
                    new String[]{"Người cao tuổi (Cư dân)", firstNonBlank(entry.get("elderly"), "—")
                            + suffix(" · CCCD: ", firstNonBlank(entry.get("elderlyCccd"), "—"))},
                    new String[]{"Đại diện thanh toán (Gia đình)", firstNonBlank(entry.get("familyClean"), entry.get("family"), "—")
                            + suffix(" · CCCD: ", str(entry.get("familyCccd")))},
                    new String[]{"Phòng & Giường tiếp nhận", formatBedSummary(entry)},
                    new String[]{"Kỳ lưu trú dự kiến", firstNonBlank(entry.get("startsVi"), str(entry.get("starts")), "—")
                            + " -> " + firstNonBlank(entry.get("endsVi"), str(entry.get("ends")), "—")}
            );
            w.drawKeyValueBox(infoRows);

            BigDecimal roomFee = decimal(invoice.get("roomFee"), BigDecimal.ZERO);
            BigDecimal careFee = decimal(invoice.get("careFee"), BigDecimal.ZERO);
            BigDecimal vatFee = decimal(invoice.get("vatFee"), BigDecimal.ZERO);
            BigDecimal subtotal = roomFee.add(careFee);
            BigDecimal balance = decimal(invoice.get("balance"), BigDecimal.ZERO);
            if (balance.signum() < 0) {
                balance = BigDecimal.ZERO;
            }

            w.drawSectionHeader("II. CHI TIẾT KHOẢN PHẢI THU & ĐỐI SOÁT");
            List<String[]> ledgerRows = new ArrayList<>();
            ledgerRows.add(new String[]{"Tiền phòng đầu kỳ", formatMoney(roomFee, BigDecimal.ZERO)});
            ledgerRows.add(new String[]{"Tiền dịch vụ chăm sóc kèm theo", formatMoney(careFee, BigDecimal.ZERO)});
            ledgerRows.add(new String[]{"Tạm tính (chưa VAT)", formatMoney(subtotal, BigDecimal.ZERO)});
            ledgerRows.add(new String[]{"Thuế giá trị gia tăng (VAT 10%)", formatMoney(vatFee, BigDecimal.ZERO)});
            ledgerRows.add(new String[]{"Tổng phải thanh toán (gồm VAT)", formatMoney(invoice.get("total"), BigDecimal.ZERO)});
            ledgerRows.add(new String[]{"Đã xác minh thanh toán", formatMoney(invoice.get("verified"), BigDecimal.ZERO)});
            w.drawAmountTable(ledgerRows, "SỐ TIỀN CÒN THIẾU", formatMoney(balance, BigDecimal.ZERO));

            w.drawSectionHeader("III. LỊCH SỬ GIAO DỊCH ĐÃ XÁC MINH");
            if (transactions == null || transactions.isEmpty()) {
                w.drawNoticeLine("Chưa ghi nhận giao dịch thanh toán nào được xác minh cho hóa đơn này.");
            } else {
                List<String[]> txRows = new ArrayList<>();
                for (var tx : transactions) {
                    String code = firstNonBlank(tx.get("code"), tx.get("gatewayCode"), "—");
                    String method = paymentMethodLabel(tx);
                    String at = formatDateTime(tx.get("verified"));
                    String amt = formatMoney(tx.get("amount"), BigDecimal.ZERO);
                    txRows.add(new String[]{code + " · " + method + (at.isEmpty() ? "" : " (" + at + ")"), amt});
                }
                w.drawAmountTable(txRows, "TỔNG ĐÃ THU QUA CÁC ĐỢT", formatMoney(invoice.get("verified"), BigDecimal.ZERO));
            }

            w.drawSignatures(
                    "NGƯỜI NỘP TIỀN / ĐẠI DIỆN GIA ĐÌNH",
                    firstNonBlank(entry.get("familyClean"), entry.get("family"), ""),
                    "(Ký và ghi rõ họ tên)",
                    "THU NGÂN / ĐẠI DIỆN ELDERCARE CENTER",
                    "Bộ phận Tài chính - Tiếp nhận",
                    "(Ký, đóng dấu và ghi rõ họ tên)"
            );

            w.finish(doc, out);
            return out.toByteArray();
        }
    }

    private static final class PdfWriter {
        private final PDDocument doc;
        private final PDFont regular;
        private final PDFont bold;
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

    private record FontPair(PDFont regular, PDFont bold, boolean unicode) {}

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
        }
        if (regular != null) {
            return new FontPair(regular, bold != null ? bold : regular, true);
        }
        return new FontPair(
                new PDType1Font(Standard14Fonts.FontName.HELVETICA),
                new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD),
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
}

package com.eldercare.service;

import com.eldercare.constants.CenterTime;
import com.eldercare.model.Account;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The "việc hôm nay" cards on each role's start page: what this person has to act on now, with a count and a link
 * to the page where they do it. Counts come from the same page data the linked pages show, so the numbers match.
 */
public final class PortalService {
    private final MedicationService medications = new MedicationService();
    private final CareService care = new CareService();
    private final ExamService exams = new ExamService();
    private final AdmissionService admissions = new AdmissionService();
    private final AdmissionPaymentService payments = new AdmissionPaymentService();
    private final AccountService accounts = new AccountService();

    /** One card: count 0 means nothing to do; alert marks work that is late or needs attention first. */
    public record Card(String title, int count, String unit, String hint, String idle, String path, boolean alert) {
        public String getTitle() { return title; }
        public int getCount() { return count; }
        public String getUnit() { return unit; }
        public String getHint() { return hint; }
        public String getIdle() { return idle; }
        public String getPath() { return path; }
        public boolean isAlert() { return alert; }
    }

    public List<Card> cards(Account account) throws SQLException {
        var cards = new ArrayList<Card>();
        switch (account.role()) {
            case FAMILY -> family(account, cards);
            case DOCTOR -> doctor(account, cards);
            case MANAGER -> manager(account, cards);
            case ADMINISTRATOR -> administrator(cards);
            case STAFF -> staff(account, cards);
            case ELDERLY -> elderly(account, cards);
        }
        return cards;
    }

    private void elderly(Account account, List<Card> cards) throws SQLException {
        var requests = admissions.list(account);
        long active = requests.stream()
                .filter(row -> "ADMITTED".equals(row.get("status")) && "ACTIVE".equals(row.get("stayStatus")))
                .count();
        cards.add(new Card("Lưu trú & Đổi phòng", (int) active, "hồ sơ",
                "Xem thông tin phòng giường hiện tại hoặc gửi yêu cầu đổi phòng.",
                "Chưa có đợt lưu trú đang hoạt động.", "/admissions", false));
    }

    private void family(Account account, List<Card> cards) throws SQLException {
        var orders = list(medications.page(account).get("orders"));
        cards.add(new Card("Đơn thuốc cần mua", count(orders, "status", "CONFIRMED"), "đơn",
                "Bác sĩ đã kê đơn. Hãy mua thuốc theo đơn và gửi điều dưỡng; có thắc mắc thì hỏi bác sĩ.",
                "Không có đơn thuốc nào cần mua.", "/medications", false));
        var plans = list(care.list(account).get("plans"));
        cards.add(new Card("Kế hoạch chăm sóc chờ góp ý", count(plans, "status", "WAITING_FEEDBACK"), "kế hoạch",
                "Trung tâm đã gửi kế hoạch chăm sóc. Hãy đọc và góp ý hoặc đồng ý.",
                "Không có kế hoạch nào chờ bạn góp ý.", "/care", false));
        var requests = admissions.list(account);
        cards.add(new Card("Hồ sơ lưu trú cần bạn xử lý", count(requests, "status", "NEEDS_DOCUMENTS", "WAITING_CONFIRMATION"),
                "hồ sơ", "Cần bổ sung giấy tờ hoặc xác nhận hợp đồng lưu trú.",
                "Hồ sơ lưu trú không có việc gì cần bạn làm.", "/admissions", false));
    }

    private void doctor(Account account, List<Card> cards) throws SQLException {
        @SuppressWarnings("unchecked")
        var states = (Map<String, Integer>) exams.board().get("counts");
        int overdue = states.getOrDefault("OVERDUE_PERIODIC", 0);
        cards.add(new Card("Cần đặt lịch khám định kỳ", states.getOrDefault("TO_BOOK_PERIODIC", 0), "người",
                overdue > 0 ? overdue + " người đã quá hạn khám định kỳ. Hãy đặt lịch khám cho họ."
                        : "Sắp đến hạn khám trong %d ngày tới. Hãy đặt lịch khám.".formatted(ExamService.REMIND_DAYS),
                "Mọi cư dân đều đã có lịch khám định kỳ.", "/care/exams#dinh-ky", overdue > 0));
        var start = care.list(account);
        var pending = list(start.get("pending"));
        cards.add(new Card("Lịch khám hôm nay", count(pending, "today", true), "lượt",
                "Xem chỉ số sức khỏe trước khám rồi ghi kết quả, khuyến nghị và đơn thuốc.",
                "Hôm nay không có lịch khám.", "/care", false));
        int alerts = ((Number) start.get("alerts")).intValue();
        cards.add(new Card("Chỉ số bất thường trước khám", alerts, "người",
                "Có chỉ số vượt ngưỡng cảnh báo trong %d giờ trước giờ khám. Nên xem trước."
                        .formatted(CareService.READINGS_BEFORE_EXAM_HOURS),
                "Không có chỉ số bất thường.", "/care", alerts > 0));
        var questions = list(medications.page(account).get("orders"));
        cards.add(new Card("Câu hỏi về đơn thuốc", questions.size(), "câu hỏi",
                "Người thân đang chờ bạn giải thích đơn thuốc.",
                "Không có câu hỏi nào chờ trả lời.", "/medications", false));
    }

    private void manager(Account account, List<Card> cards) throws SQLException {
        var board = exams.board();
        @SuppressWarnings("unchecked")
        var states = (Map<String, Integer>) board.get("counts");
        int overdue = states.getOrDefault("OVERDUE_INITIAL", 0);
        cards.add(new Card("Cần đặt lịch khám ban đầu", states.getOrDefault("TO_BOOK_INITIAL", 0), "người",
                overdue > 0 ? overdue + " người mới vào ở đã quá hạn khám ban đầu. Hãy đặt lịch và chọn bác sĩ."
                        : "Người mới vào ở cần khám ban đầu trong %d ngày sau check-in. Hãy đặt lịch và chọn bác sĩ.".formatted(ExamService.INITIAL_EXAM_DAYS),
                "Mọi người mới vào ở đều đã có lịch khám ban đầu.", "/care/exams#ban-dau", overdue > 0));
        LocalDate today = LocalDate.now(CenterTime.ZONE);
        int examsToday = (int) list(board.get("exams")).stream()
                .filter(exam -> at(exam.get("scheduled")).toLocalDate().equals(today)).count();
        cards.add(new Card("Lịch khám hôm nay", examsToday, "lượt", "Các lượt khám đã đặt cho hôm nay.",
                "Hôm nay không có lịch khám.", "/care/exams", false));
        var requests = admissions.list(account);
        cards.add(new Card("Hợp đồng chờ duyệt", count(requests, "status", "WAITING_CONTRACT_APPROVAL", "UNDER_REVIEW"),
                "hồ sơ", "Dự thảo hợp đồng đang chờ bạn phê duyệt.",
                "Không có hợp đồng nào chờ duyệt.", "/admissions", false));
        var plans = list(care.list(account).get("plans"));
        cards.add(new Card("Kế hoạch chăm sóc cần xử lý", count(plans, "status", "REVISION_REQUIRED", "FAMILY_ACCEPTED"),
                "kế hoạch", "Người thân đã góp ý hoặc đã đồng ý. Hãy sửa hoặc chốt kế hoạch.",
                "Không có kế hoạch nào chờ bạn.", "/care", false));
    }

    private void administrator(List<Card> cards) throws SQLException {
        int locked = (int) accounts.managedUsers("").stream().filter(user -> "LOCKED".equals(user.status())).count();
        cards.add(new Card("Cư dân chưa có tài khoản", accounts.unlinkedResidents().size(), "cư dân",
                "Cư dân mới vào ở cần được cấp tài khoản đăng nhập.",
                "Mọi cư dân đều đã có tài khoản.", "/admin/users", false));
        cards.add(new Card("Tài khoản đang khóa", locked, "tài khoản", "Kiểm tra và mở khóa khi cần.",
                "Không có tài khoản nào bị khóa.", "/admin/users", false));
    }

    private void staff(Account account, List<Card> cards) throws SQLException {
        if (account.isAdmissionsOperator()) {
            var requests = admissions.list(account);
            int pendingTransfers = (int) requests.stream()
                    .filter(row -> row.get("pendingTransfers") instanceof Number n && n.intValue() > 0)
                    .count();
            cards.add(new Card("Hồ sơ chờ duyệt", count(requests, "status", "PENDING"), "hồ sơ",
                    "Kiểm tra giấy tờ và duyệt tiếp nhận hồ sơ mới gửi.", "Không có hồ sơ mới.", "/admissions", false));
            cards.add(new Card("Giữ giường và lập hợp đồng", count(requests, "status", "APPROVED", "ROOM_SELECTED", "CONTRACT_CHANGES"),
                    "hồ sơ", "Hồ sơ đã duyệt đang chờ giữ giường, lập hoặc sửa hợp đồng.",
                    "Không có hồ sơ nào chờ hợp đồng.", "/admissions", false));
            cards.add(new Card("Chờ tiếp nhận vào ở", count(requests, "status", "CONFIRMED"), "người",
                    "Đã xác nhận hợp đồng. Tiếp nhận khi đã thanh toán đủ khoản ban đầu.",
                    "Không có ai chờ vào ở.", "/admissions", false));
            cards.add(new Card("Yêu cầu đổi phòng", pendingTransfers, "hồ sơ",
                    "Cư dân hoặc gia đình đang chờ sắp xếp phòng mới.",
                    "Không có yêu cầu đổi phòng.", "/admissions?queue=transfer", pendingTransfers > 0));
        }
        if (account.isCashier()) {
            int open = (int) payments.queue().stream().filter(row -> !paid(row)).count();
            cards.add(new Card("Hồ sơ chờ thu tiền", open, "hồ sơ",
                    "Lập hóa đơn ban đầu và ghi nhận khoản gia đình đã đóng.",
                    "Không có hồ sơ nào chờ thu tiền.", "/admissions/payments", false));
        }
        if (account.isNurse()) {
            var page = medications.page(account);
            var doses = list(page.get("doses"));
            int open = count(doses, "status", "PENDING");
            int late = (int) doses.stream().filter(dose -> "PENDING".equals(dose.get("status"))
                    && Boolean.TRUE.equals(dose.get("late"))).count();
            cards.add(new Card("Lượt thuốc hôm nay chưa ghi", open, "lượt",
                    late > 0 ? late + " lượt đã quá giờ uống. Hãy cho uống và ghi lại ngay."
                            : "Cho cư dân uống thuốc đúng giờ rồi ghi Đã uống, Từ chối hoặc Bỏ lỡ.",
                    "Đã ghi hết các lượt thuốc hôm nay.", "/medications", late > 0));
            var stock = list(page.get("stock"));
            int waiting = count(stock, "status", "CONFIRMED");
            int short_ = (int) stock.stream().filter(item -> "ACTIVE".equals(item.get("status"))
                    && item.get("shortage") != null).count();
            cards.add(new Card("Thuốc chờ nhận từ gia đình", waiting, "thuốc",
                    "Bác sĩ đã kê đơn, gia đình sẽ mang thuốc đến. Kiểm tra kỹ khi nhận."
                            + (short_ > 0 ? " " + short_ + " thuốc đang dùng còn thiếu cho cả đợt." : ""),
                    "Không có thuốc nào chờ nhận.", "/medications", false));
            LocalDateTime now = LocalDateTime.now(CenterTime.ZONE);
            int soon = (int) list(exams.board().get("exams")).stream()
                    .map(exam -> at(exam.get("scheduled")))
                    .filter(at -> at.isAfter(now) && !at.isAfter(now.plusHours(CareService.READINGS_BEFORE_EXAM_HOURS))).count();
            int hours = CareService.READINGS_BEFORE_EXAM_HOURS;
            cards.add(new Card("Lịch khám trong %d giờ tới".formatted(hours), soon, "lượt",
                    "Đo và tải chỉ số sức khỏe lên trước giờ khám.",
                    "Không có lịch khám trong %d giờ tới.".formatted(hours), "/care/health", false));
        }
        if (account.isCareWorker()) {
            LocalDate today = LocalDate.now(CenterTime.ZONE);
            int tasks = (int) list(care.list(account).get("tasks")).stream()
                    .filter(task -> "PENDING".equals(task.get("status")) && at(task.get("scheduled")).toLocalDate().equals(today))
                    .count();
            cards.add(new Card("Công việc chăm sóc hôm nay", tasks, "việc",
                    "Các công việc được giao trong ca của bạn hôm nay.",
                    "Hôm nay không còn công việc nào.", "/care", false));
        }
    }

    private static boolean paid(Map<String, Object> row) {
        Object total = row.get("total");
        Object verified = row.get("verified");
        return total instanceof BigDecimal t && verified instanceof BigDecimal v && t.signum() > 0 && v.compareTo(t) >= 0;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> list(Object value) {
        if (value instanceof Collection<?> rows) {
            var result = new ArrayList<Map<String, Object>>();
            for (Object row : rows) {
                if (row instanceof Map<?, ?> map) {
                    result.add((Map<String, Object>) map);
                }
            }
            return result;
        }
        return List.of();
    }

    private static int count(List<Map<String, Object>> rows, String key, Object... values) {
        var accepted = Set.of(values);
        return (int) rows.stream().filter(row -> row.get(key) != null && accepted.contains(row.get(key))).count();
    }

    private static LocalDateTime at(Object value) {
        return value instanceof Timestamp timestamp ? timestamp.toLocalDateTime()
                : value instanceof LocalDateTime time ? time : LocalDateTime.MIN;
    }
}

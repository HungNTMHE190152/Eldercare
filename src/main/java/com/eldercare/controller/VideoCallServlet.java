package com.eldercare.controller;

import com.eldercare.constants.CenterTime;
import com.eldercare.constants.Constants;
import com.eldercare.constants.SessionKeys;
import com.eldercare.dto.VideoCallRequest;
import com.eldercare.model.Account;
import com.eldercare.model.Role;
import com.eldercare.service.AccountService;
import com.eldercare.service.VideoCallService;
import com.eldercare.utils.Validation;
import com.eldercare.view.View;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Scheduled video call controller (SW05 — 5 dedicated screens).
 * <ul>
 *   <li>Screen 1 — {@code /video-calls}: active/upcoming call schedule, filters and reminders</li>
 *   <li>Screen 2 — {@code /video-calls/new}: family direct booking with resident busy schedule preview</li>
 *   <li>Screen 3 — {@code /video-calls/{id}}: detail, staff busy handover/takeover, device prep and elderly consent</li>
 *   <li>Screen 4 — {@code /video-calls/{id}/room}: live Jitsi Meet embedded room and call completion</li>
 *   <li>Screen 5 — {@code /video-calls/history}: completed, cancelled and missed call archive with summary stats</li>
 * </ul>
 */
@WebServlet("/video-calls/*")
public final class VideoCallServlet extends HttpServlet {
    private static final DateTimeFormatter INPUT_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");
    private static final Map<String, String> NOTICES = Map.ofEntries(
            Map.entry("scheduled", "Đã đặt lịch gọi video thành công. Hệ thống đã kiểm tra lịch cư dân, tự động phân công nhân viên rảnh và gửi nhắc nhở."),
            Map.entry("rescheduled", "Đã cập nhật khung giờ gọi video mới và gửi thông báo đến các bên liên quan."),
            Map.entry("reassigned", "Đã chuyển lịch gọi sang nhân viên thay thế đang rảnh và gửi thông báo."),
            Map.entry("reassigned_auto", "Bạn đã báo bận. Hệ thống tự động chuyển lịch sang đồng nghiệp đang rảnh để gọi thay."),
            Map.entry("released", "Bạn đã báo bận. Lịch gọi đã được mở sang hàng đợi để đồng nghiệp rảnh nhận gọi thay."),
            Map.entry("taken_over", "Bạn đã nhận hỗ trợ gọi thay thành công. Gia đình và đồng nghiệp đã được thông báo."),
            Map.entry("reminded", "Đã gửi lại thông báo nhắc nhở lịch gọi video tới người thân, nhân viên và cư dân."),
            Map.entry("prepared", "Đã chuẩn bị thiết bị và tạo mã phòng gọi Jitsi Meet. Đang chờ cư dân xác nhận tham gia."),
            Map.entry("started", "Cư dân đã đồng ý tham gia. Phòng gọi video Jitsi Meet đã được thiết lập."),
            Map.entry("refused", "Đã ghi nhận hủy cuộc gọi do cư dân không đồng ý tham gia."),
            Map.entry("completed", "Cuộc gọi video đã kết thúc và được lưu vào lịch sử."),
            Map.entry("missed", "Đã cập nhật trạng thái cuộc gọi thành Bỏ lỡ (MISSED)."),
            Map.entry("cancelled", "Đã hủy lịch gọi video và thông báo đến các bên liên quan."),
            Map.entry("recalled", "Đã gửi cuộc gọi lại trực tiếp (không cần qua nhân viên). Đang chờ bên kia nghe máy…"),
            Map.entry("direct_answered", "Đã kết nối trực tiếp vào phòng Jitsi Meet (không cần qua nhân viên)."),
            Map.entry("direct_declined", "Đã từ chối cuộc gọi lại trực tiếp và thông báo cho người gọi."));

    private final AccountService accounts = new AccountService();
    private final VideoCallService service = new VideoCallService();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        handle(request, response, false);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        handle(request, response, true);
    }

    private void handle(HttpServletRequest request, HttpServletResponse response, boolean post)
            throws ServletException, IOException {
        request.setCharacterEncoding("UTF-8");
        response.setHeader("Cache-Control", "no-store");
        var session = request.getSession(false);
        if (session == null || !(session.getAttribute(SessionKeys.USER_ID) instanceof Integer userId)) {
            View.redirect(request, response, "/login");
            return;
        }
        try {
            var signedIn = accounts.findActive(userId);
            if (signedIn.isEmpty()) {
                session.invalidate();
                View.redirect(request, response, "/login");
                return;
            }
            Account account = signedIn.get();
            permit(account.isVideoCallParticipant());

            Object csrf = session.getAttribute(SessionKeys.CSRF);
            if (post && (csrf == null || !csrf.equals(request.getParameter("csrf")))) {
                View.displayError(response, 403);
                return;
            }
            request.setAttribute("account", account);
            request.setAttribute("role", account.role().name());
            request.setAttribute("csrf", csrf);
            request.setAttribute("statuses", Constants.VIDEO_CALL_STATUS_LABELS);
            request.setAttribute("nowInput", INPUT_TIME.format(LocalDateTime.now(CenterTime.ZONE).withSecond(0).withNano(0)));
            String noticeKey = request.getParameter("notice");
            if (noticeKey != null && NOTICES.containsKey(noticeKey)) {
                request.setAttribute("notice", NOTICES.get(noticeKey));
            }

            String path = Objects.toString(request.getPathInfo(), "/");
            if ("/".equals(path) && !post) {
                showList(request, account);
                View.display(request, response, "video-calls");
            } else if ("/new".equals(path)) {
                permit(account.role() == Role.FAMILY);
                if (post) {
                    try {
                        int id = service.createScheduledCall(account, readCreateRequest(request));
                        View.redirect(request, response, "/video-calls/" + id + "?notice=scheduled");
                        return;
                    } catch (IllegalArgumentException | IllegalStateException exception) {
                        response.setStatus(exception instanceof IllegalStateException ? 409 : 400);
                        request.setAttribute("error", exception.getMessage());
                    }
                }
                Integer selectedElderly = optionalPositiveId(request.getParameter("elderlyId"));
                service.bookingForm(account, selectedElderly).forEach(request::setAttribute);
                View.display(request, response, "video-call-new");
            } else if ("/history".equals(path) && !post) {
                service.history(account, request.getParameter("status"), request.getParameter("q"))
                        .forEach(request::setAttribute);
                View.display(request, response, "video-call-history");
            } else if (path.matches("/[1-9][0-9]{0,9}")) {
                int id = Validation.positiveId(path.substring(1), "Mã định danh không hợp lệ.");
                if (post) {
                    try {
                        String redirectTarget = processDetailAction(request, account, id);
                        View.redirect(request, response, redirectTarget);
                        return;
                    } catch (IllegalArgumentException | IllegalStateException exception) {
                        response.setStatus(exception instanceof IllegalStateException ? 409 : 400);
                        request.setAttribute("error", exception.getMessage());
                    }
                }
                var detailData = service.detail(account, id);
                @SuppressWarnings("unchecked")
                var callObj = (Map<String, Object>) detailData.get("call");
                if (!post && "1".equals(request.getParameter("ringing"))
                        && "IN_PROGRESS".equals(callObj.get("status"))) {
                    View.redirect(request, response, "/video-calls/" + id + "/room?notice=direct_answered");
                    return;
                }
                detailData.forEach(request::setAttribute);
                View.display(request, response, "video-call-detail");
            } else if (path.matches("/[1-9][0-9]{0,9}/room")) {
                String[] parts = path.split("/");
                int id = Validation.positiveId(parts[1], "Mã định danh không hợp lệ.");
                if (post) {
                    try {
                        String action = field(request, "action", 30, true);
                        if ("complete".equals(action)) {
                            String note = field(request, "note", 1000, false);
                            service.completeCall(account, id, note);
                            View.redirect(request, response, "/video-calls/" + id + "?notice=completed");
                            return;
                        }
                        if ("recall".equals(action)) {
                            int newId = service.startDirectCallback(account, id);
                            View.redirect(request, response, "/video-calls/" + newId + "?notice=recalled&ringing=1");
                            return;
                        }
                        throw new IllegalArgumentException("Thao tác không hợp lệ trong phòng gọi.");
                    } catch (IllegalArgumentException | IllegalStateException exception) {
                        response.setStatus(exception instanceof IllegalStateException ? 409 : 400);
                        request.setAttribute("error", exception.getMessage());
                    }
                }
                service.room(account, id).forEach(request::setAttribute);
                View.display(request, response, "video-call-room");
            } else {
                View.displayError(response, 404);
            }
        } catch (SecurityException exception) {
            View.displayError(response, 403, "Bạn không có quyền truy cập chức năng lịch gọi video.");
        } catch (NoSuchElementException exception) {
            View.displayError(response, 404, "Không tìm thấy lịch gọi video.");
        } catch (IllegalArgumentException exception) {
            View.displayError(response, 400, exception.getMessage());
        } catch (SQLException exception) {
            log("Video call operation failed", exception);
            View.displayError(response, 503, "Hệ thống lịch gọi video tạm thời không khả dụng.");
        }
    }

    @SuppressWarnings("unchecked")
    private void showList(HttpServletRequest request, Account account) throws SQLException {
        var data = service.overview(account);
        var activeCalls = (List<Map<String, Object>>) data.get("calls");
        data.forEach(request::setAttribute);

        record QueueDef(String id, String label, Predicate<Map<String, Object>> filter) {}
        List<QueueDef> defs = account.isVideoCallStaff()
                ? List.of(
                        new QueueDef("all", "Tất cả đang mở", c -> true),
                        new QueueDef("mine", "Của tôi phụ trách", c -> Integer.valueOf(account.id()).equals(c.get("staffId"))),
                        new QueueDef("unassigned", "Cần người nhận thay", c -> "NEEDS_STAFF".equals(c.get("stage"))),
                        new QueueDef("ready", "Thiết bị sẵn sàng", c -> "DEVICE_READY".equals(c.get("stage"))),
                        new QueueDef("live", "Đang gọi", c -> "IN_PROGRESS".equals(c.get("status"))))
                : List.of(
                        new QueueDef("all", "Tất cả sắp tới", c -> true),
                        new QueueDef("scheduled", "Đã lên lịch", c -> "SCHEDULED".equals(c.get("status"))),
                        new QueueDef("live", "Đang gọi", c -> "IN_PROGRESS".equals(c.get("status"))));

        String requested = Objects.toString(request.getParameter("queue"), "");
        QueueDef selected = defs.stream()
                .filter(d -> d.id().equals(requested))
                .findFirst()
                .orElse(defs.getFirst());

        var tabs = defs.stream()
                .map(d -> Map.<String, Object>of(
                        "id", d.id(),
                        "label", d.label(),
                        "count", activeCalls.stream().filter(d.filter()).count()))
                .toList();

        request.setAttribute("queues", tabs);
        request.setAttribute("selectedQueue", selected.id());
        request.setAttribute("calls", activeCalls.stream().filter(selected.filter()).toList());
    }

    private VideoCallRequest readCreateRequest(HttpServletRequest request) {
        int elderlyId = Validation.positiveId(Validation.trimmed(request.getParameter("elderlyId")), "Vui lòng chọn cư dân hợp lệ.");
        LocalDateTime scheduledAt = Validation.dateTime(field(request, "scheduledAt", 20, true),
                "Vui lòng chọn ngày giờ gọi video hợp lệ.");
        int duration = parseDuration(request.getParameter("duration"), 30);
        String purpose = field(request, "purpose", 255, true);
        String note = field(request, "note", 500, false);
        return new VideoCallRequest(elderlyId, scheduledAt, duration, purpose, note);
    }

    private String processDetailAction(HttpServletRequest request, Account account, int id) throws SQLException {
        String action = field(request, "action", 30, true);
        return switch (action) {
            case "reschedule" -> {
                LocalDateTime at = Validation.dateTime(field(request, "scheduledAt", 20, true),
                        "Ngày giờ hẹn mới không hợp lệ.");
                int duration = parseDuration(request.getParameter("duration"), 30);
                String reason = field(request, "reason", 500, false);
                service.rescheduleByFamily(account, id, at, duration, reason);
                yield "/video-calls/" + id + "?notice=rescheduled";
            }
            case "reassign" -> {
                Integer replacement = optionalPositiveId(request.getParameter("replacementStaffId"));
                String reason = field(request, "reason", 500, false);
                String notice = service.reassignStaff(account, id, replacement, reason);
                yield "/video-calls/" + id + "?notice=" + notice;
            }
            case "takeover" -> {
                String note = field(request, "note", 500, false);
                service.takeoverCall(account, id, note);
                yield "/video-calls/" + id + "?notice=taken_over";
            }
            case "remind" -> {
                service.sendManualReminder(account, id);
                yield "/video-calls/" + id + "?notice=reminded";
            }
            case "prepare" -> {
                String note = field(request, "note", 500, false);
                service.prepareDevice(account, id, note);
                yield "/video-calls/" + id + "?notice=prepared";
            }
            case "agree" -> {
                service.respondConsent(account, id, true, null);
                yield "/video-calls/" + id + "/room?notice=started";
            }
            case "refuse" -> {
                String reason = field(request, "reason", 500, false);
                service.respondConsent(account, id, false, reason);
                yield "/video-calls/" + id + "?notice=refused";
            }
            case "recall" -> {
                int newId = service.startDirectCallback(account, id);
                yield "/video-calls/" + newId + "?notice=recalled&ringing=1";
            }
            case "answer_direct" -> {
                service.answerDirectCallback(account, id);
                yield "/video-calls/" + id + "/room?notice=direct_answered";
            }
            case "decline_direct" -> {
                String reason = field(request, "reason", 500, false);
                service.declineDirectCallback(account, id, reason);
                yield "/video-calls/" + id + "?notice=direct_declined";
            }
            case "complete" -> {
                String note = field(request, "note", 1000, false);
                service.completeCall(account, id, note);
                yield "/video-calls/" + id + "?notice=completed";
            }
            case "miss" -> {
                String reason = field(request, "reason", 500, false);
                service.markMissed(account, id, reason);
                yield "/video-calls/" + id + "?notice=missed";
            }
            case "cancel" -> {
                boolean requiredReason = account.isVideoCallStaff();
                String reason = field(request, "reason", 500, requiredReason);
                service.cancelCall(account, id, reason);
                yield "/video-calls/" + id + "?notice=cancelled";
            }
            default -> throw new IllegalArgumentException("Thao tác không hợp lệ.");
        };
    }

    private static Integer optionalPositiveId(String raw) {
        String trimmed = Validation.trimmed(raw);
        if (trimmed.isEmpty()) {
            return null;
        }
        return Validation.positiveId(trimmed, "Mã định danh không hợp lệ.");
    }

    private static int parseDuration(String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            int minutes = Integer.parseInt(raw.trim());
            if (minutes >= 10 && minutes <= 120) {
                return minutes;
            }
        } catch (NumberFormatException ignored) {
            // Fall through to validation error.
        }
        throw new IllegalArgumentException("Thời lượng cuộc gọi phải từ 10 đến 120 phút.");
    }

    private static String field(HttpServletRequest request, String key, int max, boolean required) {
        return Validation.text(request.getParameter(key), max, required,
                "Kiểm tra lại các trường bắt buộc và độ dài nội dung.");
    }

    private static void permit(boolean allowed) {
        if (!allowed) {
            throw new SecurityException();
        }
    }
}

package com.eldercare.controller;

import com.eldercare.constants.CenterTime;
import com.eldercare.constants.Constants;
import com.eldercare.constants.SessionKeys;
import com.eldercare.dto.VideoCallProposal;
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
 * Scheduled video call pages (SW05).
 * <ul>
 *   <li>/video-calls: role-scoped list, queue filters, reminders and family request form</li>
 *   <li>/video-calls/{id}: 5-step workflow detail, availability check, consent and live call room</li>
 * </ul>
 */
@WebServlet("/video-calls/*")
public final class VideoCallServlet extends HttpServlet {
    private static final DateTimeFormatter INPUT_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");
    private static final Map<String, String> NOTICES = Map.ofEntries(
            Map.entry("requested", "Đã gửi yêu cầu gọi video. Nhân viên trung tâm sẽ kiểm tra lịch sinh hoạt và đề xuất khung giờ phù hợp."),
            Map.entry("proposed", "Đã gửi đề xuất khung giờ gọi video tới người thân."),
            Map.entry("confirmed", "Đã xác nhận lịch gọi video. Hệ thống đã lưu lịch và gửi thông báo nhắc nhở cho các bên."),
            Map.entry("declined_schedule", "Đã gửi đề nghị đổi khung giờ. Nhân viên sẽ kiểm tra và đề xuất thời gian khác."),
            Map.entry("reminded", "Đã gửi lại thông báo nhắc nhở lịch gọi video tới người thân, nhân viên và cư dân."),
            Map.entry("prepared", "Đã chuẩn bị thiết bị và tạo mã phòng gọi. Đang chờ cư dân xác nhận tham gia."),
            Map.entry("started", "Cư dân đã đồng ý tham gia. Phòng gọi video đã được thiết lập."),
            Map.entry("refused", "Đã ghi nhận hủy cuộc gọi do cư dân không đồng ý tham gia."),
            Map.entry("completed", "Cuộc gọi video đã kết thúc và được lưu vào lịch sử."),
            Map.entry("missed", "Đã cập nhật trạng thái cuộc gọi thành Bỏ lỡ (MISSED)."),
            Map.entry("cancelled", "Đã hủy lịch gọi video và thông báo đến các bên liên quan."));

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
            if ("/".equals(path)) {
                if (post) {
                    permit(account.role() == Role.FAMILY);
                    try {
                        int id = service.createRequest(account, readCreateRequest(request));
                        View.redirect(request, response, "/video-calls/" + id + "?notice=requested");
                        return;
                    } catch (IllegalArgumentException | IllegalStateException exception) {
                        response.setStatus(exception instanceof IllegalStateException ? 409 : 400);
                        request.setAttribute("error", exception.getMessage());
                    }
                }
                showList(request, account);
                View.display(request, response, "video-calls");
            } else if (path.matches("/[1-9][0-9]{0,9}")) {
                int id = Validation.positiveId(path.substring(1), "Mã định danh không hợp lệ.");
                if (post) {
                    try {
                        String notice = processAction(request, account, id);
                        View.redirect(request, response, "/video-calls/" + id + "?notice=" + notice);
                        return;
                    } catch (IllegalArgumentException | IllegalStateException exception) {
                        response.setStatus(exception instanceof IllegalStateException ? 409 : 400);
                        request.setAttribute("error", exception.getMessage());
                    }
                }
                service.detail(account, id).forEach(request::setAttribute);
                View.display(request, response, "video-call-detail");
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
        var allCalls = (List<Map<String, Object>>) data.get("calls");
        data.forEach(request::setAttribute);

        record QueueDef(String id, String label, Predicate<Map<String, Object>> filter) {}
        List<QueueDef> defs = account.isVideoCallStaff()
                ? List.of(
                        new QueueDef("action", "Cần xử lý", c -> Set.of("WAITING_PROPOSAL", "SCHEDULED", "DEVICE_READY", "IN_PROGRESS").contains(c.get("stage"))),
                        new QueueDef("pending", "Chờ sắp xếp", c -> "PENDING".equals(c.get("status"))),
                        new QueueDef("scheduled", "Đã lên lịch", c -> "SCHEDULED".equals(c.get("status"))),
                        new QueueDef("live", "Đang gọi", c -> "IN_PROGRESS".equals(c.get("status"))),
                        new QueueDef("history", "Lịch sử", c -> Set.of("COMPLETED", "CANCELLED", "MISSED").contains(c.get("status"))),
                        new QueueDef("all", "Tất cả", c -> true))
                : List.of(
                        new QueueDef("all", "Tất cả", c -> true),
                        new QueueDef("active", "Đang xử lý & sắp tới", c -> Set.of("PENDING", "SCHEDULED", "IN_PROGRESS").contains(c.get("status"))),
                        new QueueDef("history", "Lịch sử cuộc gọi", c -> Set.of("COMPLETED", "CANCELLED", "MISSED").contains(c.get("status"))));

        String requested = Objects.toString(request.getParameter("queue"), "");
        QueueDef selected = defs.stream()
                .filter(d -> d.id().equals(requested))
                .findFirst()
                .orElse(defs.getFirst());

        var tabs = defs.stream()
                .map(d -> Map.<String, Object>of(
                        "id", d.id(),
                        "label", d.label(),
                        "count", allCalls.stream().filter(d.filter()).count()))
                .toList();

        request.setAttribute("queues", tabs);
        request.setAttribute("selectedQueue", selected.id());
        request.setAttribute("calls", allCalls.stream().filter(selected.filter()).toList());
    }

    private VideoCallRequest readCreateRequest(HttpServletRequest request) {
        int elderlyId = Validation.positiveId(Validation.trimmed(request.getParameter("elderlyId")), "Mã định danh không hợp lệ.");
        int duration = parseDuration(request.getParameter("duration"), 30);
        String purpose = field(request, "purpose", 255, true);
        String preferredNote = field(request, "preferredNote", 500, false);
        return new VideoCallRequest(elderlyId, duration, purpose, preferredNote);
    }

    private String processAction(HttpServletRequest request, Account account, int id) throws SQLException {
        String action = field(request, "action", 30, true);
        return switch (action) {
            case "propose" -> {
                LocalDateTime at = Validation.dateTime(field(request, "scheduledAt", 20, true),
                        "Ngày giờ đề xuất không hợp lệ.");
                int duration = parseDuration(request.getParameter("duration"), 30);
                String note = field(request, "note", 1000, false);
                service.propose(account, id, new VideoCallProposal(at, duration, note));
                yield "proposed";
            }
            case "confirm" -> {
                service.confirmSchedule(account, id);
                yield "confirmed";
            }
            case "decline_schedule" -> {
                String reason = field(request, "reason", 1000, true);
                service.declineSchedule(account, id, reason);
                yield "declined_schedule";
            }
            case "remind" -> {
                service.sendManualReminder(account, id);
                yield "reminded";
            }
            case "prepare" -> {
                String note = field(request, "note", 500, false);
                service.prepareDevice(account, id, note);
                yield "prepared";
            }
            case "agree" -> {
                service.respondConsent(account, id, true, null);
                yield "started";
            }
            case "refuse" -> {
                String reason = field(request, "reason", 500, false);
                service.respondConsent(account, id, false, reason);
                yield "refused";
            }
            case "complete" -> {
                String note = field(request, "note", 1000, false);
                service.completeCall(account, id, note);
                yield "completed";
            }
            case "miss" -> {
                String reason = field(request, "reason", 500, false);
                service.markMissed(account, id, reason);
                yield "missed";
            }
            case "cancel" -> {
                boolean requiredReason = account.isVideoCallStaff();
                String reason = field(request, "reason", 500, requiredReason);
                service.cancelCall(account, id, reason);
                yield "cancelled";
            }
            default -> throw new IllegalArgumentException("Thao tác không hợp lệ.");
        };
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

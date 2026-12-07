package com.eldercare.controller;

import com.eldercare.constants.CenterTime;
import com.eldercare.constants.SessionKeys;
import com.eldercare.dto.VideoCallProposal;
import com.eldercare.dto.VideoCallRequest;
import com.eldercare.model.Account;
import com.eldercare.model.Role;
import com.eldercare.repository.Accounts;
import com.eldercare.repository.VideoCallStore;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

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

    private final Accounts accounts = new Accounts();
    private final VideoCallStore store = new VideoCallStore();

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
            response.sendRedirect(request.getContextPath() + "/login");
            return;
        }
        try {
            var signedIn = accounts.findActive(userId);
            if (signedIn.isEmpty()) {
                session.invalidate();
                response.sendRedirect(request.getContextPath() + "/login");
                return;
            }
            Account account = signedIn.get();
            permit(account.isVideoCallParticipant());

            Object csrf = session.getAttribute(SessionKeys.CSRF);
            if (post && (csrf == null || !csrf.equals(request.getParameter("csrf")))) {
                response.sendError(403);
                return;
            }
            request.setAttribute("account", account);
            request.setAttribute("role", account.role().name());
            request.setAttribute("csrf", csrf);
            request.setAttribute("statuses", VideoCallStore.STATUS_LABELS);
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
                        int id = store.createRequest(account, readCreateRequest(request));
                        response.sendRedirect(request.getContextPath() + "/video-calls/" + id + "?notice=requested");
                        return;
                    } catch (IllegalArgumentException | IllegalStateException exception) {
                        response.setStatus(exception instanceof IllegalStateException ? 409 : 400);
                        request.setAttribute("error", exception.getMessage());
                    }
                }
                showList(request, account);
                request.getRequestDispatcher("/WEB-INF/view/video-calls.jsp").forward(request, response);
            } else if (path.matches("/[1-9][0-9]{0,9}")) {
                int id = number(path.substring(1));
                if (post) {
                    try {
                        String notice = processAction(request, account, id);
                        response.sendRedirect(request.getContextPath() + "/video-calls/" + id + "?notice=" + notice);
                        return;
                    } catch (IllegalArgumentException | IllegalStateException exception) {
                        response.setStatus(exception instanceof IllegalStateException ? 409 : 400);
                        request.setAttribute("error", exception.getMessage());
                    }
                }
                store.detail(account, id).forEach(request::setAttribute);
                request.getRequestDispatcher("/WEB-INF/view/video-call-detail.jsp").forward(request, response);
            } else {
                response.sendError(404);
            }
        } catch (SecurityException exception) {
            response.sendError(403, "Bạn không có quyền truy cập chức năng lịch gọi video.");
        } catch (NoSuchElementException exception) {
            response.sendError(404, "Không tìm thấy lịch gọi video.");
        } catch (IllegalArgumentException exception) {
            response.sendError(400, exception.getMessage());
        } catch (SQLException exception) {
            log("Video call operation failed", exception);
            response.sendError(503, "Hệ thống lịch gọi video tạm thời không khả dụng.");
        }
    }

    @SuppressWarnings("unchecked")
    private void showList(HttpServletRequest request, Account account) throws SQLException {
        var data = store.overview(account);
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
        int elderlyId = number(request.getParameter("elderlyId"));
        int duration = parseDuration(request.getParameter("duration"), 30);
        String purpose = field(request, "purpose", 255, true);
        String preferredNote = field(request, "preferredNote", 500, false);
        return new VideoCallRequest(elderlyId, duration, purpose, preferredNote);
    }

    private String processAction(HttpServletRequest request, Account account, int id) throws SQLException {
        String action = field(request, "action", 30, true);
        return switch (action) {
            case "propose" -> {
                LocalDateTime at = parseDateTime(field(request, "scheduledAt", 20, true));
                int duration = parseDuration(request.getParameter("duration"), 30);
                String note = field(request, "note", 1000, false);
                store.propose(account, id, new VideoCallProposal(at, duration, note));
                yield "proposed";
            }
            case "confirm" -> {
                store.confirmSchedule(account, id);
                yield "confirmed";
            }
            case "decline_schedule" -> {
                String reason = field(request, "reason", 1000, true);
                store.declineSchedule(account, id, reason);
                yield "declined_schedule";
            }
            case "remind" -> {
                store.sendManualReminder(account, id);
                yield "reminded";
            }
            case "prepare" -> {
                String note = field(request, "note", 500, false);
                store.prepareDevice(account, id, note);
                yield "prepared";
            }
            case "agree" -> {
                store.respondConsent(account, id, true, null);
                yield "started";
            }
            case "refuse" -> {
                String reason = field(request, "reason", 500, false);
                store.respondConsent(account, id, false, reason);
                yield "refused";
            }
            case "complete" -> {
                String note = field(request, "note", 1000, false);
                store.completeCall(account, id, note);
                yield "completed";
            }
            case "miss" -> {
                String reason = field(request, "reason", 500, false);
                store.markMissed(account, id, reason);
                yield "missed";
            }
            case "cancel" -> {
                boolean requiredReason = account.isVideoCallStaff();
                String reason = field(request, "reason", 500, requiredReason);
                store.cancelCall(account, id, reason);
                yield "cancelled";
            }
            default -> throw new IllegalArgumentException("Thao tác không hợp lệ.");
        };
    }

    private static LocalDateTime parseDateTime(String raw) {
        try {
            return LocalDateTime.parse(raw);
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("Ngày giờ đề xuất không hợp lệ.");
        }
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
        String value = Objects.toString(request.getParameter(key), "").strip();
        if (value.length() > max || required && value.isBlank()) {
            throw new IllegalArgumentException("Kiểm tra lại các trường bắt buộc và độ dài nội dung.");
        }
        return value.isEmpty() ? null : value;
    }

    private static int number(String value) {
        try {
            int id = Integer.parseInt(Objects.toString(value, "").trim());
            if (id > 0) {
                return id;
            }
        } catch (NumberFormatException ignored) {
            // Invalid identifiers receive a consistent error.
        }
        throw new IllegalArgumentException("Mã định danh không hợp lệ.");
    }

    private static void permit(boolean allowed) {
        if (!allowed) {
            throw new SecurityException();
        }
    }
}


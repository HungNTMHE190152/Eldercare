package com.eldercare.service;

import com.eldercare.constants.CenterTime;
import com.eldercare.constants.Constants;
import com.eldercare.dto.VideoCallProposal;
import com.eldercare.dto.VideoCallRequest;
import com.eldercare.model.Account;
import com.eldercare.model.Role;
import com.eldercare.repository.VideoCallRepository;
import com.eldercare.utils.Database;

import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

import static com.eldercare.utils.Jdbc.transaction;

/**
 * Business workflow and availability rules for SW05 Scheduled Video Call.
 */
public final class VideoCallService {
    private static final DateTimeFormatter DISPLAY_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter NOTE_TIME = DateTimeFormatter.ofPattern("dd/MM HH:mm");
    private static final DateTimeFormatter INPUT_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String DEFAULT_HOURS = "08:00-20:00";

    private final VideoCallRepository calls = new VideoCallRepository();

    public Map<String, Object> overview(Account account) throws SQLException {
        try (var connection = Database.connect()) {
            List<Map<String, Object>> list = switch (account.role()) {
                case FAMILY -> calls.familyCalls(connection, account.id());
                case ELDERLY -> calls.elderlyCalls(connection, account.id());
                case STAFF -> {
                    if (!account.isVideoCallStaff()) {
                        throw new SecurityException();
                    }
                    yield calls.staffCalls(connection);
                }
                default -> throw new SecurityException();
            };

            List<Map<String, Object>> reminders = new ArrayList<>();
            for (var call : list) {
                enrich(call);
                if (Boolean.TRUE.equals(call.get("upcomingReminder")) || "IN_PROGRESS".equals(call.get("status"))) {
                    reminders.add(call);
                }
            }

            var data = new LinkedHashMap<String, Object>();
            data.put("calls", list);
            data.put("reminders", reminders);
            data.put("videoCallHours", videoCallHours(connection));
            data.put("notifications", calls.notifications(connection, account.id(), 10));
            if (account.role() == Role.FAMILY) {
                data.put("residents", calls.verifiedActiveResidentsForFamily(connection, account.id()));
            }
            return data;
        }
    }

    public Map<String, Object> detail(Account account, int id) throws SQLException {
        try (var connection = Database.connect()) {
            var call = required(calls.findCall(connection, id));
            verifyParticipant(account, call);
            enrich(call);

            var data = new LinkedHashMap<String, Object>();
            data.put("call", call);
            data.put("videoCallHours", videoCallHours(connection));
            data.put("notifications", calls.notifications(connection, account.id(), 6));

            if (account.isVideoCallStaff()) {
                int elderlyId = (Integer) call.get("elderlyId");
                LocalDateTime from = LocalDate.now(CenterTime.ZONE).atStartOfDay();
                LocalDateTime until = from.plusDays(14);
                data.put("careTasks", calls.upcomingCareTasks(connection, elderlyId, from, until));
                data.put("exams", calls.upcomingExams(connection, elderlyId, from, until));
                data.put("medications", calls.upcomingMedications(connection, elderlyId, from, until));
                data.put("otherAppointments", calls.otherUpcomingAppointments(connection, elderlyId, id, from));
            }
            return data;
        }
    }

    public int createRequest(Account family, VideoCallRequest request) throws SQLException {
        if (family.role() != Role.FAMILY) {
            throw new SecurityException();
        }
        return transaction(connection -> {
            var resident = calls.findVerifiedActiveResident(connection, family.id(), request.elderlyId());
            if (resident.isEmpty()) {
                throw new IllegalStateException("Chỉ có thể đăng ký gọi video cho cư dân đang lưu trú và đã xác minh quan hệ.");
            }
            LocalDateTime now = now();
            String initialNote = request.preferredNote() == null ? null
                    : formatNote(now, "Người thân (khung giờ mong muốn)", request.preferredNote());
            int id = calls.insertRequest(connection, family.id(), request.elderlyId(), now,
                    request.durationMinutes(), request.purpose(), initialNote);

            calls.notifyAllVideoCallStaff(connection, "Yêu cầu gọi video mới #" + id,
                    family.fullName() + " vừa gửi yêu cầu gọi video cho cư dân " + resident.get("name")
                            + " (thời lượng dự kiến " + request.durationMinutes() + " phút). Vui lòng kiểm tra lịch sinh hoạt và đề xuất khung giờ phù hợp.",
                    "VIDEO_CALL", now);
            return id;
        });
    }

    public void propose(Account staff, int id, VideoCallProposal proposal) throws SQLException {
        if (!staff.isVideoCallStaff()) {
            throw new SecurityException();
        }
        transaction(connection -> {
            var call = required(calls.lockCall(connection, id));
            requireState((String) call.get("status"), "PENDING",
                    "Chỉ có thể đề xuất thời gian khi yêu cầu đang ở trạng thái chờ sắp xếp.");
            int elderlyId = (Integer) call.get("elderlyId");
            validateAvailability(connection, elderlyId, id, proposal.scheduledAt(), proposal.durationMinutes());

            LocalDateTime now = now();
            String label = "Nhân viên đề xuất " + DISPLAY_TIME.format(proposal.scheduledAt())
                    + " (" + proposal.durationMinutes() + " phút)";
            String updatedNote = appendNote((String) call.get("reviewNote"), now, label,
                    proposal.note() == null ? "Đã kiểm tra lịch sinh hoạt và chăm sóc của cư dân." : proposal.note());

            calls.updateProposal(connection, id, staff.id(), proposal.scheduledAt(), proposal.durationMinutes(), now, updatedNote);
            calls.notifyUser(connection, (Integer) call.get("familyId"),
                    "Đề xuất thời gian gọi video #" + id,
                    "Nhân viên " + staff.fullName() + " đề xuất gọi video với cư dân " + call.get("elderly")
                            + " vào lúc " + DISPLAY_TIME.format(proposal.scheduledAt())
                            + " (" + proposal.durationMinutes() + " phút). Vui lòng kiểm tra và xác nhận lịch.",
                    "VIDEO_CALL", now);
            return null;
        });
    }

    public void confirmSchedule(Account family, int id) throws SQLException {
        if (family.role() != Role.FAMILY) {
            throw new SecurityException();
        }
        transaction(connection -> {
            var call = required(calls.lockCall(connection, id));
            requireOwner(family, call);
            requireState((String) call.get("status"), "PENDING", "Yêu cầu này không còn ở bước chờ xác nhận lịch.");
            LocalDateTime scheduledAt = dateTimeValue(call.get("scheduledAt"));
            if (scheduledAt == null) {
                throw new IllegalStateException("Nhân viên chưa đề xuất khung giờ gọi video.");
            }
            int duration = call.get("duration") instanceof Integer d ? d : 30;
            int elderlyId = (Integer) call.get("elderlyId");
            validateAvailability(connection, elderlyId, id, scheduledAt, duration);

            LocalDateTime now = now();
            String updatedNote = appendNote((String) call.get("reviewNote"), now, "Người thân xác nhận",
                    "Gia đình đã đồng ý lịch gọi lúc " + DISPLAY_TIME.format(scheduledAt) + ".");

            calls.confirmSchedule(connection, id, now, updatedNote);
            sendReminders(connection, call, scheduledAt, duration, "Lịch gọi video đã được xác nhận và lên lịch.");
            return null;
        });
    }

    public void declineSchedule(Account family, int id, String reason) throws SQLException {
        if (family.role() != Role.FAMILY) {
            throw new SecurityException();
        }
        transaction(connection -> {
            var call = required(calls.lockCall(connection, id));
            requireOwner(family, call);
            requireState((String) call.get("status"), "PENDING", "Chỉ có thể từ chối giờ đề xuất khi đang chờ xác nhận.");
            if (call.get("scheduledAt") == null) {
                throw new IllegalStateException("Chưa có khung giờ đề xuất để từ chối.");
            }
            LocalDateTime now = now();
            String updatedNote = appendNote((String) call.get("reviewNote"), now, "Người thân đề nghị đổi giờ", reason);
            calls.clearProposal(connection, id, updatedNote);

            String content = family.fullName() + " chưa đồng ý khung giờ đề xuất cho lịch gọi video #" + id
                    + " với cư dân " + call.get("elderly") + ". Ghi chú: " + reason
                    + ". Vui lòng đề xuất thời gian khác.";
            if (call.get("staffId") instanceof Integer staffId) {
                calls.notifyUser(connection, staffId, "Gia đình đề nghị đổi giờ gọi video #" + id, content, "VIDEO_CALL", now);
            } else {
                calls.notifyAllVideoCallStaff(connection, "Gia đình đề nghị đổi giờ gọi video #" + id, content, "VIDEO_CALL", now);
            }
            return null;
        });
    }

    public void sendManualReminder(Account staff, int id) throws SQLException {
        if (!staff.isVideoCallStaff()) {
            throw new SecurityException();
        }
        transaction(connection -> {
            var call = required(calls.lockCall(connection, id));
            requireState((String) call.get("status"), "SCHEDULED", "Chỉ gửi nhắc nhở cho cuộc gọi đã lên lịch.");
            LocalDateTime scheduledAt = dateTimeValue(call.get("scheduledAt"));
            int duration = call.get("duration") instanceof Integer d ? d : 30;
            sendReminders(connection, call, scheduledAt, duration, "Nhắc nhở sắp đến giờ gọi video.");
            return null;
        });
    }

    public void prepareDevice(Account staff, int id, String note) throws SQLException {
        if (!staff.isVideoCallStaff()) {
            throw new SecurityException();
        }
        transaction(connection -> {
            var call = required(calls.lockCall(connection, id));
            requireState((String) call.get("status"), "SCHEDULED", "Chỉ chuẩn bị thiết bị khi lịch gọi đang ở trạng thái Đã lên lịch.");
            if (call.get("sessionCode") != null) {
                throw new IllegalStateException("Thiết bị đã được chuẩn bị sẵn sàng cho cuộc gọi này.");
            }
            LocalDateTime now = now();
            String sessionCode = generateSessionCode(id);
            String updatedNote = appendNote((String) call.get("reviewNote"), now,
                    "Nhân viên chuẩn bị thiết bị (" + staff.fullName() + ")",
                    note == null ? "Thiết bị đã sẵn sàng, đang hỗ trợ cư dân xác nhận tham gia." : note);

            calls.prepareDevice(connection, id, staff.id(), sessionCode, now, updatedNote);
            calls.notifyUser(connection, (Integer) call.get("familyId"),
                    "Thiết bị gọi video #" + id + " đã sẵn sàng",
                    "Nhân viên " + staff.fullName() + " đã chuẩn bị thiết bị và đang hỗ trợ cư dân "
                            + call.get("elderly") + " xác nhận tham gia cuộc gọi.",
                    "VIDEO_CALL", now);
            if (call.get("elderlyUserId") instanceof Integer elderlyUserId) {
                calls.notifyUser(connection, elderlyUserId,
                        "Mời xác nhận tham gia gọi video #" + id,
                        "Nhân viên " + staff.fullName() + " đã chuẩn bị thiết bị cho cuộc gọi video với "
                                + call.get("family") + ". Vui lòng chọn Đồng ý hoặc Từ chối tham gia.",
                        "VIDEO_CALL_REMINDER", now);
            }
            return null;
        });
    }

    public void respondConsent(Account actor, int id, boolean agree, String reason) throws SQLException {
        transaction(connection -> {
            var call = required(calls.lockCall(connection, id));
            verifyElderlyOrAssistingStaff(actor, call);
            requireState((String) call.get("status"), "SCHEDULED", "Cuộc gọi không ở trạng thái chờ cư dân xác nhận.");
            if (call.get("sessionCode") == null) {
                throw new IllegalStateException("Nhân viên cần chuẩn bị thiết bị và hỗ trợ cư dân trước bước này.");
            }
            LocalDateTime now = now();
            String actorLabel = actor.role() == Role.ELDERLY
                    ? "Cư dân xác nhận"
                    : "Nhân viên " + actor.fullName() + " ghi nhận ý kiến cư dân";

            if (agree) {
                String updatedNote = appendNote((String) call.get("reviewNote"), now, actorLabel,
                        "Cư dân đồng ý tham gia cuộc gọi video. Hệ thống đã thiết lập phòng gọi.");
                calls.startCall(connection, id, now, updatedNote);

                String msg = "Cư dân " + call.get("elderly") + " đã đồng ý tham gia. Phòng gọi video #" + id
                        + " (mã " + call.get("sessionCode") + ") đang diễn ra.";
                calls.notifyUser(connection, (Integer) call.get("familyId"), "Cuộc gọi video #" + id + " đã bắt đầu", msg, "VIDEO_CALL", now);
                if (call.get("staffId") instanceof Integer staffId && staffId != actor.id()) {
                    calls.notifyUser(connection, staffId, "Cuộc gọi video #" + id + " đã bắt đầu", msg, "VIDEO_CALL", now);
                }
                if (call.get("elderlyUserId") instanceof Integer elderlyUserId && elderlyUserId != actor.id()) {
                    calls.notifyUser(connection, elderlyUserId, "Cuộc gọi video #" + id + " đã bắt đầu", msg, "VIDEO_CALL", now);
                }
            } else {
                String detail = reason == null ? "Cư dân không đồng ý tham gia cuộc gọi lúc này." : reason;
                String updatedNote = appendNote((String) call.get("reviewNote"), now, actorLabel + " (từ chối)", detail);
                calls.refuseCall(connection, id, now, updatedNote);

                String msg = "Cuộc gọi video #" + id + " với cư dân " + call.get("elderly")
                        + " đã bị hủy do cư dân không đồng ý tham gia. Ghi chú: " + detail;
                calls.notifyUser(connection, (Integer) call.get("familyId"), "Cuộc gọi video #" + id + " đã hủy", msg, "VIDEO_CALL", now);
                if (call.get("staffId") instanceof Integer staffId && staffId != actor.id()) {
                    calls.notifyUser(connection, staffId, "Cuộc gọi video #" + id + " đã hủy", msg, "VIDEO_CALL", now);
                }
            }
            return null;
        });
    }

    public void completeCall(Account actor, int id, String summaryNote) throws SQLException {
        transaction(connection -> {
            var call = required(calls.lockCall(connection, id));
            verifyParticipant(actor, call);
            requireState((String) call.get("status"), "IN_PROGRESS", "Chỉ có thể kết thúc cuộc gọi đang diễn ra.");

            LocalDateTime now = now();
            LocalDateTime startedAt = dateTimeValue(call.get("startedAt"));
            String durationText = startedAt == null ? "" : " Thời lượng thực tế: " + formatElapsed(startedAt, now) + ".";
            String updatedNote = appendNote((String) call.get("reviewNote"), now,
                    "Kết thúc cuộc gọi (" + actor.fullName() + ")",
                    (summaryNote == null ? "Cuộc gọi hoàn thành và đã lưu lịch sử." : summaryNote) + durationText);

            calls.completeCall(connection, id, now, updatedNote);
            String msg = "Cuộc gọi video #" + id + " giữa " + call.get("family") + " và cư dân "
                    + call.get("elderly") + " đã hoàn thành và được lưu vào lịch sử." + durationText;
            calls.notifyUser(connection, (Integer) call.get("familyId"), "Hoàn thành cuộc gọi video #" + id, msg, "VIDEO_CALL", now);
            if (call.get("staffId") instanceof Integer staffId) {
                calls.notifyUser(connection, staffId, "Hoàn thành cuộc gọi video #" + id, msg, "VIDEO_CALL", now);
            }
            if (call.get("elderlyUserId") instanceof Integer elderlyUserId) {
                calls.notifyUser(connection, elderlyUserId, "Hoàn thành cuộc gọi video #" + id, msg, "VIDEO_CALL", now);
            }
            return null;
        });
    }

    public void markMissed(Account staff, int id, String reason) throws SQLException {
        if (!staff.isVideoCallStaff()) {
            throw new SecurityException();
        }
        transaction(connection -> {
            var call = required(calls.lockCall(connection, id));
            requireState((String) call.get("status"), "SCHEDULED", "Chỉ đánh dấu bỏ lỡ đối với lịch gọi đang ở trạng thái Đã lên lịch.");
            LocalDateTime now = now();
            String detail = reason == null ? "Quá giờ hẹn nhưng cuộc gọi không được thực hiện." : reason;
            String updatedNote = appendNote((String) call.get("reviewNote"), now,
                    "Nhân viên ghi nhận bỏ lỡ (" + staff.fullName() + ")", detail);

            calls.markMissed(connection, id, staff.id(), now, updatedNote);
            String msg = "Lịch gọi video #" + id + " với cư dân " + call.get("elderly")
                    + " được ghi nhận bỏ lỡ (MISSED). Ghi chú: " + detail;
            calls.notifyUser(connection, (Integer) call.get("familyId"), "Bỏ lỡ cuộc gọi video #" + id, msg, "VIDEO_CALL", now);
            if (call.get("elderlyUserId") instanceof Integer elderlyUserId) {
                calls.notifyUser(connection, elderlyUserId, "Bỏ lỡ cuộc gọi video #" + id, msg, "VIDEO_CALL", now);
            }
            return null;
        });
    }

    public void cancelCall(Account actor, int id, String reason) throws SQLException {
        transaction(connection -> {
            var call = required(calls.lockCall(connection, id));
            if (actor.role() == Role.FAMILY) {
                requireOwner(actor, call);
            } else if (!actor.isVideoCallStaff()) {
                throw new SecurityException();
            }
            String status = (String) call.get("status");
            if (!List.of("PENDING", "SCHEDULED").contains(status)) {
                throw new IllegalStateException("Chỉ có thể hủy yêu cầu hoặc lịch gọi chưa bắt đầu.");
            }
            LocalDateTime now = now();
            String detail = reason == null ? "Đã hủy theo yêu cầu." : reason;
            String updatedNote = appendNote((String) call.get("reviewNote"), now,
                    "Hủy lịch (" + actor.fullName() + ")", detail);

            calls.cancelCall(connection, id, now, updatedNote);
            String msg = "Lịch gọi video #" + id + " với cư dân " + call.get("elderly")
                    + " đã bị hủy bởi " + actor.fullName() + ". Lý do: " + detail;
            if (actor.role() == Role.FAMILY) {
                if (call.get("staffId") instanceof Integer staffId) {
                    calls.notifyUser(connection, staffId, "Gia đình đã hủy lịch gọi video #" + id, msg, "VIDEO_CALL", now);
                } else {
                    calls.notifyAllVideoCallStaff(connection, "Gia đình đã hủy lịch gọi video #" + id, msg, "VIDEO_CALL", now);
                }
            } else {
                calls.notifyUser(connection, (Integer) call.get("familyId"), "Lịch gọi video #" + id + " đã bị hủy", msg, "VIDEO_CALL", now);
            }
            if ("SCHEDULED".equals(status) && call.get("elderlyUserId") instanceof Integer elderlyUserId) {
                calls.notifyUser(connection, elderlyUserId, "Lịch gọi video #" + id + " đã bị hủy", msg, "VIDEO_CALL", now);
            }
            return null;
        });
    }

    /** Enforces BR55 and center video call hours before proposing or confirming a time slot. */
    private void validateAvailability(Connection connection, int elderlyId, int currentAppointmentId,
                                      LocalDateTime start, int durationMinutes) throws SQLException {
        if (durationMinutes < 10 || durationMinutes > 120) {
            throw new IllegalArgumentException("Thời lượng cuộc gọi phải từ 10 đến 120 phút.");
        }
        LocalDateTime current = now().withSecond(0).withNano(0);
        if (start.isBefore(current)) {
            throw new IllegalArgumentException("Thời điểm gọi video không được nằm trong quá khứ.");
        }
        LocalDateTime end = start.plusMinutes(durationMinutes);
        String hoursConfig = videoCallHours(connection);
        LocalTime[] window = parseHours(hoursConfig);
        if (!start.toLocalDate().equals(end.toLocalDate())
                || start.toLocalTime().isBefore(window[0])
                || end.toLocalTime().isAfter(window[1])) {
            throw new IllegalArgumentException("Khung giờ gọi phải nằm trong giờ gọi video của trung tâm (" + hoursConfig + ").");
        }

        if (calls.lockActiveResident(connection, elderlyId).isEmpty()) {
            throw new IllegalStateException("Hồ sơ cư dân không còn ở trạng thái đang lưu trú.");
        }
        if (!calls.hasActiveStayOn(connection, elderlyId, start.toLocalDate())) {
            throw new IllegalStateException("Thời điểm gọi video không nằm trong kỳ lưu trú đang hoạt động của cư dân.");
        }

        for (var other : calls.activeScheduledAppointments(connection, elderlyId, currentAppointmentId)) {
            LocalDateTime otherStart = dateTimeValue(other.get("scheduled"));
            int otherDuration = other.get("duration") instanceof Integer d && d > 0 ? d : 30;
            LocalDateTime otherEnd = otherStart.plusMinutes(otherDuration);
            if (otherStart.isBefore(end) && start.isBefore(otherEnd)) {
                String kind = "VISIT".equals(other.get("type")) ? "lịch thăm nom" : "lịch gọi video";
                throw new IllegalStateException("Khung giờ bị trùng với " + kind + " #" + other.get("id")
                        + " (" + DISPLAY_TIME.format(otherStart) + ").");
            }
        }

        var careConflict = calls.overlappingCareTask(connection, elderlyId, start, end);
        if (!careConflict.isEmpty()) {
            throw new IllegalStateException("Khung giờ trùng với công việc chăm sóc \"" + careConflict.get("title")
                    + "\" lúc " + DISPLAY_TIME.format(dateTimeValue(careConflict.get("scheduled"))) + ".");
        }

        for (var exam : calls.nearbyExams(connection, elderlyId, start.minusMinutes(30), end)) {
            LocalDateTime examStart = dateTimeValue(exam.get("scheduled"));
            LocalDateTime examEnd = examStart.plusMinutes(30);
            if (examStart.isBefore(end) && start.isBefore(examEnd)) {
                throw new IllegalStateException("Khung giờ trùng với lịch khám sức khỏe lúc "
                        + DISPLAY_TIME.format(examStart) + ".");
            }
        }

        var medConflict = calls.overlappingMedication(connection, elderlyId, start, end);
        if (!medConflict.isEmpty()) {
            throw new IllegalStateException("Khung giờ trùng với lịch dùng thuốc (" + medConflict.get("medicine")
                    + ") lúc " + DISPLAY_TIME.format(dateTimeValue(medConflict.get("scheduled"))) + ".");
        }
    }

    private void sendReminders(Connection connection, Map<String, Object> call,
                               LocalDateTime scheduledAt, int duration, String heading) throws SQLException {
        int id = (Integer) call.get("id");
        LocalDateTime now = now();
        String when = scheduledAt == null ? "theo lịch đã xác nhận" : DISPLAY_TIME.format(scheduledAt);
        String familyMsg = heading + " Lịch gọi video #" + id + " với cư dân " + call.get("elderly")
                + " vào lúc " + when + " (" + duration + " phút).";
        calls.notifyUser(connection, (Integer) call.get("familyId"), "Nhắc nhở lịch gọi video #" + id,
                familyMsg, "VIDEO_CALL_REMINDER", now);

        String staffMsg = heading + " Chuẩn bị thiết bị và hỗ trợ cư dân " + call.get("elderly")
                + (call.get("location") != null ? " (" + call.get("location") + ")" : "")
                + " gọi video #" + id + " với " + call.get("family") + " vào lúc " + when + ".";
        if (call.get("staffId") instanceof Integer staffId) {
            calls.notifyUser(connection, staffId, "Nhắc nhở chuẩn bị gọi video #" + id,
                    staffMsg, "VIDEO_CALL_REMINDER", now);
        } else {
            calls.notifyAllVideoCallStaff(connection, "Nhắc nhở chuẩn bị gọi video #" + id,
                    staffMsg, "VIDEO_CALL_REMINDER", now);
        }

        if (call.get("elderlyUserId") instanceof Integer elderlyUserId) {
            String elderlyMsg = heading + " Bạn có lịch gọi video #" + id + " với người thân "
                    + call.get("family") + " vào lúc " + when + ". Nhân viên trung tâm sẽ hỗ trợ chuẩn bị thiết bị.";
            calls.notifyUser(connection, elderlyUserId, "Nhắc nhở lịch gọi video #" + id,
                    elderlyMsg, "VIDEO_CALL_REMINDER", now);
        }
    }

    private String videoCallHours(Connection connection) throws SQLException {
        String value = calls.centerSetting(connection, "VideoCallHours");
        return value != null ? value : DEFAULT_HOURS;
    }

    private static void verifyParticipant(Account actor, Map<String, Object> call) {
        if (actor.isVideoCallStaff()) {
            return;
        }
        if (actor.role() == Role.FAMILY && Integer.valueOf(actor.id()).equals(call.get("familyId"))) {
            return;
        }
        if (actor.role() == Role.ELDERLY && Integer.valueOf(actor.id()).equals(call.get("elderlyUserId"))) {
            return;
        }
        throw new SecurityException();
    }

    private static void verifyElderlyOrAssistingStaff(Account actor, Map<String, Object> call) {
        if (actor.isVideoCallStaff()) {
            return;
        }
        if (actor.role() == Role.ELDERLY && Integer.valueOf(actor.id()).equals(call.get("elderlyUserId"))) {
            return;
        }
        throw new SecurityException();
    }

    private static void requireOwner(Account family, Map<String, Object> call) {
        if (!Integer.valueOf(family.id()).equals(call.get("familyId"))) {
            throw new SecurityException();
        }
    }

    private static void enrich(Map<String, Object> call) {
        String status = (String) call.get("status");
        Object scheduledAt = call.get("scheduledAt");
        Object sessionCode = call.get("sessionCode");
        String stage;
        String stageLabel;
        if ("PENDING".equals(status)) {
            if (scheduledAt == null) {
                stage = "WAITING_PROPOSAL";
                stageLabel = "Chờ nhân viên đề xuất giờ";
            } else {
                stage = "WAITING_CONFIRMATION";
                stageLabel = "Đã đề xuất giờ · chờ gia đình xác nhận";
            }
        } else if ("SCHEDULED".equals(status)) {
            if (sessionCode == null) {
                stage = "SCHEDULED";
                stageLabel = "Đã lên lịch · chờ chuẩn bị thiết bị";
            } else {
                stage = "DEVICE_READY";
                stageLabel = "Thiết bị sẵn sàng · chờ cư dân đồng ý";
            }
        } else {
            stage = status;
            stageLabel = Constants.VIDEO_CALL_STATUS_LABELS.getOrDefault(status, status);
        }
        call.put("stage", stage);
        call.put("stageLabel", stageLabel);
        call.put("statusLabel", Constants.VIDEO_CALL_STATUS_LABELS.getOrDefault(status, status));
        Object consent = call.get("elderlyConsent");
        call.put("elderlyConsentLabel", consent instanceof Boolean agreed
                ? (agreed ? "Đồng ý tham gia" : "Từ chối tham gia")
                : "Chưa xác nhận");

        LocalDateTime scheduled = dateTimeValue(scheduledAt);
        if (scheduled != null) {
            call.put("scheduledInput", INPUT_TIME.format(scheduled));
            LocalDateTime current = now();
            boolean reminder = "SCHEDULED".equals(status)
                    && !current.isBefore(scheduled.minusHours(2))
                    && !current.isAfter(scheduled.plusMinutes(30));
            call.put("upcomingReminder", reminder);
        } else {
            call.put("upcomingReminder", false);
        }

        LocalDateTime started = dateTimeValue(call.get("startedAt"));
        LocalDateTime ended = dateTimeValue(call.get("endedAt"));
        if (started != null) {
            call.put("startedEpochMillis", started.atZone(CenterTime.ZONE).toInstant().toEpochMilli());
            if (ended != null) {
                call.put("actualDurationText", formatElapsed(started, ended));
            }
        }
    }

    private static LocalTime[] parseHours(String value) {
        String[] parts = value.split("-");
        if (parts.length == 2) {
            try {
                LocalTime start = LocalTime.parse(parts[0].trim());
                LocalTime end = LocalTime.parse(parts[1].trim());
                if (end.isAfter(start)) {
                    return new LocalTime[]{start, end};
                }
            } catch (DateTimeParseException ignored) {
                // Fall back to default window if center setting is malformed.
            }
        }
        return new LocalTime[]{LocalTime.of(8, 0), LocalTime.of(20, 0)};
    }

    private static String generateSessionCode(int appointmentId) {
        byte[] bytes = new byte[4];
        RANDOM.nextBytes(bytes);
        return "EC-VC-" + appointmentId + "-" + HexFormat.of().withUpperCase().formatHex(bytes);
    }

    private static String formatNote(LocalDateTime at, String label, String text) {
        return "[" + NOTE_TIME.format(at) + " · " + label + "] " + text;
    }

    private static String appendNote(String existing, LocalDateTime at, String label, String text) {
        String entry = formatNote(at, label, text);
        if (existing == null || existing.isBlank()) {
            return entry;
        }
        return existing + "\n" + entry;
    }

    private static String formatElapsed(LocalDateTime start, LocalDateTime end) {
        Duration elapsed = Duration.between(start, end);
        long totalSeconds = Math.max(0, elapsed.getSeconds());
        long minutes = totalSeconds / 60;
        long seconds = totalSeconds % 60;
        if (minutes == 0) {
            return seconds + " giây";
        }
        return seconds == 0 ? minutes + " phút" : minutes + " phút " + seconds + " giây";
    }

    private static LocalDateTime now() {
        return LocalDateTime.now(CenterTime.ZONE);
    }

    private static LocalDateTime dateTimeValue(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Timestamp ts) {
            return ts.toLocalDateTime();
        }
        if (value instanceof LocalDateTime ldt) {
            return ldt;
        }
        return LocalDateTime.parse(value.toString().replace(' ', 'T'));
    }

    private static void requireState(String actual, String expected, String message) {
        if (!expected.equals(actual)) {
            throw new IllegalStateException(message);
        }
    }

    private static Map<String, Object> required(Map<String, Object> row) {
        if (row.isEmpty()) {
            throw new NoSuchElementException();
        }
        return row;
    }
}

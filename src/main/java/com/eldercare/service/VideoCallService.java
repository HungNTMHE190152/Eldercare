package com.eldercare.service;

import com.eldercare.constants.CenterTime;
import com.eldercare.constants.Constants;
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
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;

import static com.eldercare.utils.Jdbc.transaction;

/**
 * Business workflow, resident availability (BR55), automatic staff assignment & handover,
 * and Jitsi Meet session management for SW05 Scheduled Video Call.
 */
public final class VideoCallService {
    private static final DateTimeFormatter DISPLAY_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter NOTE_TIME = DateTimeFormatter.ofPattern("dd/MM HH:mm");
    private static final DateTimeFormatter INPUT_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String DEFAULT_HOURS = "08:00-20:00";
    private static final String DEFAULT_JITSI_DOMAIN = "meet.jit.si";
    private static final Set<String> HISTORY_STATUSES = Set.of("COMPLETED", "CANCELLED", "MISSED");

    private final VideoCallRepository calls = new VideoCallRepository();

    /** Screen 1 (/video-calls): active/upcoming calls, reminders and notifications. */
    public Map<String, Object> overview(Account account) throws SQLException {
        try (var connection = Database.connect()) {
            List<Map<String, Object>> all = loadCallsForAccount(connection, account);
            List<Map<String, Object>> active = new ArrayList<>();
            List<Map<String, Object>> reminders = new ArrayList<>();
            long historyCount = 0;

            for (var call : all) {
                enrich(call);
                String status = (String) call.get("status");
                if (HISTORY_STATUSES.contains(status)) {
                    historyCount++;
                } else {
                    active.add(call);
                }
                boolean directCall = Boolean.TRUE.equals(call.get("directCallback"));
                if (Boolean.TRUE.equals(call.get("upcomingReminder"))
                        || ("IN_PROGRESS".equals(status) && !(account.isVideoCallStaff() && directCall))
                        || ("DIRECT_RINGING".equals(call.get("stage")) && !account.isVideoCallStaff())) {
                    reminders.add(call);
                }
            }

            var data = new LinkedHashMap<String, Object>();
            data.put("calls", active);
            data.put("historyCount", historyCount);
            data.put("reminders", reminders);
            data.put("videoCallHours", videoCallHours(connection));
            data.put("notifications", calls.notifications(connection, account.id(), 8));
            return data;
        }
    }

    /** Screen 2 (/video-calls/new): family direct booking form + resident busy schedule preview. */
    public Map<String, Object> bookingForm(Account family, Integer selectedElderlyId) throws SQLException {
        if (family.role() != Role.FAMILY) {
            throw new SecurityException();
        }
        try (var connection = Database.connect()) {
            var residents = calls.verifiedActiveResidentsForFamily(connection, family.id());
            var data = new LinkedHashMap<String, Object>();
            data.put("residents", residents);
            data.put("videoCallHours", videoCallHours(connection));
            data.put("staffCount", calls.videoCallStaffCandidates(connection).size());

            Map<String, Object> selected = null;
            if (!residents.isEmpty()) {
                if (selectedElderlyId != null) {
                    selected = residents.stream()
                            .filter(r -> selectedElderlyId.equals(r.get("id")))
                            .findFirst()
                            .orElse(residents.getFirst());
                } else {
                    selected = residents.getFirst();
                }
            }
            if (selected != null) {
                int elderlyId = (Integer) selected.get("id");
                data.put("selectedResident", selected);
                LocalDateTime from = LocalDate.now(CenterTime.ZONE).atStartOfDay();
                LocalDateTime until = from.plusDays(14);
                data.put("careTasks", calls.upcomingCareTasks(connection, elderlyId, from, until));
                data.put("exams", calls.upcomingExams(connection, elderlyId, from, until));
                data.put("medications", calls.upcomingMedications(connection, elderlyId, from, until));
                data.put("otherAppointments", calls.otherUpcomingAppointments(connection, elderlyId, 0, from));
            }
            return data;
        }
    }

    /** Screen 3 (/video-calls/{id}): call detail, staff substitution roster, device prep and consent. */
    public Map<String, Object> detail(Account account, int id) throws SQLException {
        try (var connection = Database.connect()) {
            var call = required(calls.findCall(connection, id));
            verifyParticipant(account, call);
            enrich(call);

            var data = new LinkedHashMap<String, Object>();
            data.put("call", call);
            data.put("videoCallHours", videoCallHours(connection));
            data.put("notifications", calls.notifications(connection, account.id(), 6));

            int elderlyId = (Integer) call.get("elderlyId");
            String status = (String) call.get("status");
            if ("SCHEDULED".equals(status) || "PENDING".equals(status)) {
                LocalDateTime from = LocalDate.now(CenterTime.ZONE).atStartOfDay();
                LocalDateTime until = from.plusDays(14);
                data.put("careTasks", calls.upcomingCareTasks(connection, elderlyId, from, until));
                data.put("exams", calls.upcomingExams(connection, elderlyId, from, until));
                data.put("medications", calls.upcomingMedications(connection, elderlyId, from, until));
                data.put("otherAppointments", calls.otherUpcomingAppointments(connection, elderlyId, id, from));

                if (account.isVideoCallStaff() && call.get("scheduledAt") != null && !Boolean.TRUE.equals(call.get("directCallback"))) {
                    LocalDateTime start = dateTimeValue(call.get("scheduledAt"));
                    int duration = call.get("duration") instanceof Integer d && d > 0 ? d : 30;
                    Integer currentStaffId = (Integer) call.get("staffId");
                    data.put("staffRoster", buildStaffRoster(connection, id, start, start.plusMinutes(duration), currentStaffId));
                }
            }
            return data;
        }
    }

    /** Screen 4 (/video-calls/{id}/room): live Jitsi Meet room & call completion form. */
    public Map<String, Object> room(Account account, int id) throws SQLException {
        try (var connection = Database.connect()) {
            var call = required(calls.findCall(connection, id));
            verifyParticipant(account, call);
            enrich(call);

            var data = new LinkedHashMap<String, Object>();
            data.put("call", call);
            data.put("jitsiDomain", jitsiDomain());
            data.put("jitsiRoomName", call.get("sessionCode") != null ? "ElderCare-" + call.get("sessionCode") : null);
            data.put("displayName", account.fullName() + " (" + account.role().getLabel() + ")");
            return data;
        }
    }

    /** Screen 5 (/video-calls/history): completed, cancelled & missed call history with filters and summary stats. */
    public Map<String, Object> history(Account account, String statusFilter, String query) throws SQLException {
        try (var connection = Database.connect()) {
            List<Map<String, Object>> all = loadCallsForAccount(connection, account);
            List<Map<String, Object>> historyAll = new ArrayList<>();
            long completed = 0;
            long cancelled = 0;
            long missed = 0;
            long totalSeconds = 0;

            for (var call : all) {
                String status = (String) call.get("status");
                if (!HISTORY_STATUSES.contains(status)) {
                    continue;
                }
                enrich(call);
                historyAll.add(call);
                switch (status) {
                    case "COMPLETED" -> {
                        completed++;
                        if (call.get("actualSeconds") instanceof Long s) {
                            totalSeconds += s;
                        }
                    }
                    case "CANCELLED" -> cancelled++;
                    case "MISSED" -> missed++;
                    default -> {
                    }
                }
            }

            String normalizedFilter = statusFilter != null && HISTORY_STATUSES.contains(statusFilter) ? statusFilter : "all";
            String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);

            List<Map<String, Object>> filtered = historyAll.stream()
                    .filter(c -> "all".equals(normalizedFilter) || normalizedFilter.equals(c.get("status")))
                    .filter(c -> needle.isEmpty() || matchesSearch(c, needle))
                    .toList();

            var data = new LinkedHashMap<String, Object>();
            data.put("historyCalls", filtered);
            data.put("selectedStatus", normalizedFilter);
            data.put("searchQuery", query == null ? "" : query.trim());
            data.put("totalCount", historyAll.size());
            data.put("completedCount", completed);
            data.put("cancelledCount", cancelled);
            data.put("missedCount", missed);
            data.put("totalDurationText", formatSeconds(totalSeconds));
            data.put("videoCallHours", videoCallHours(connection));
            return data;
        }
    }

    /**
     * Family directly books a video call date/time. System validates resident availability (BR55),
     * auto-assigns a free staff member (if available), saves SCHEDULED and sends reminders immediately.
     */
    public int createScheduledCall(Account family, VideoCallRequest request) throws SQLException {
        if (family.role() != Role.FAMILY) {
            throw new SecurityException();
        }
        return transaction(connection -> {
            var resident = calls.findVerifiedActiveResident(connection, family.id(), request.elderlyId());
            if (resident.isEmpty()) {
                throw new IllegalStateException("Chỉ có thể đặt lịch gọi video cho cư dân đang lưu trú và đã xác minh quan hệ.");
            }
            LocalDateTime start = request.scheduledAt();
            LocalDateTime end = start.plusMinutes(request.durationMinutes());
            validateResidentAvailability(connection, request.elderlyId(), 0, start, request.durationMinutes());

            LocalDateTime now = now();
            Map<String, Object> assignedStaff = findAvailableStaff(connection, 0, start, end, null);
            Integer staffId = assignedStaff != null ? (Integer) assignedStaff.get("id") : null;
            String staffName = assignedStaff != null ? (String) assignedStaff.get("name") : null;

            StringBuilder note = new StringBuilder();
            String familyLine = "Đặt lịch gọi lúc " + DISPLAY_TIME.format(start) + " (" + request.durationMinutes() + " phút)."
                    + (request.note() != null ? " Ghi chú: " + request.note() : "");
            note.append(formatNote(now, "Người thân đặt lịch", familyLine));
            if (staffId != null) {
                note.append("\n").append(formatNote(now, "Hệ thống phân công tự động",
                        "Đã phân công nhân viên " + staffName + " hỗ trợ. Nếu nhân viên bận, đồng nghiệp rảnh có thể nhận gọi thay."));
            } else {
                note.append("\n").append(formatNote(now, "Hệ thống phân công",
                        "Hiện các nhân viên đều có lịch trùng khung giờ này. Yêu cầu đã gửi tới tất cả nhân viên để người rảnh nhận hỗ trợ."));
            }

            int id = calls.insertScheduledCall(connection, family.id(), request.elderlyId(), staffId,
                    now, start, request.durationMinutes(), now, request.purpose(), note.toString());

            var callSummary = new LinkedHashMap<String, Object>();
            callSummary.put("id", id);
            callSummary.put("familyId", family.id());
            callSummary.put("family", family.fullName());
            callSummary.put("elderly", resident.get("name"));
            callSummary.put("elderlyUserId", resident.get("elderlyUserId"));
            callSummary.put("staffId", staffId);
            callSummary.put("location", resident.get("location"));

            String heading = staffId != null
                    ? "Gia đình đã đặt lịch gọi video (nhân viên phụ trách: " + staffName + ")."
                    : "Gia đình đã đặt lịch gọi video (cần nhân viên rảnh nhận hỗ trợ).";
            sendReminders(connection, callSummary, start, request.durationMinutes(), heading);
            return id;
        });
    }

    /**
     * Family reschedules their scheduled call before device preparation.
     * Re-checks BR55 and automatically switches staff if the previously assigned staff is busy at the new time.
     */
    public void rescheduleByFamily(Account family, int id, LocalDateTime newStart, int durationMinutes, String reason)
            throws SQLException {
        if (family.role() != Role.FAMILY) {
            throw new SecurityException();
        }
        transaction(connection -> {
            var call = required(calls.lockCall(connection, id));
            requireOwner(family, call);
            String status = (String) call.get("status");
            if (!List.of("PENDING", "SCHEDULED").contains(status) || call.get("sessionCode") != null) {
                throw new IllegalStateException("Chỉ có thể đổi giờ hẹn trước khi nhân viên chuẩn bị thiết bị.");
            }
            int elderlyId = (Integer) call.get("elderlyId");
            validateResidentAvailability(connection, elderlyId, id, newStart, durationMinutes);

            LocalDateTime now = now();
            LocalDateTime newEnd = newStart.plusMinutes(durationMinutes);
            Integer previousStaffId = (Integer) call.get("staffId");
            Integer assignedStaffId = previousStaffId;
            String staffNote = "";

            if (previousStaffId == null || staffBusyReason(connection, previousStaffId, id, newStart, newEnd) != null) {
                var replacement = findAvailableStaff(connection, id, newStart, newEnd, null);
                assignedStaffId = replacement != null ? (Integer) replacement.get("id") : null;
                staffNote = replacement != null
                        ? " Tự động chuyển nhân viên hỗ trợ sang " + replacement.get("name") + "."
                        : " Đang chờ nhân viên rảnh nhận hỗ trợ ở khung giờ mới.";
            }

            String updatedNote = appendNote((String) call.get("reviewNote"), now,
                    "Người thân đổi giờ sang " + DISPLAY_TIME.format(newStart) + " (" + durationMinutes + " phút)",
                    (reason == null ? "Cập nhật lịch hẹn mới." : reason) + staffNote);

            calls.rescheduleCall(connection, id, assignedStaffId, newStart, durationMinutes, now, updatedNote);
            call.put("staffId", assignedStaffId);
            sendReminders(connection, call, newStart, durationMinutes, "Gia đình đã cập nhật khung giờ gọi video.");
            if (previousStaffId != null && !previousStaffId.equals(assignedStaffId)) {
                calls.notifyUser(connection, previousStaffId,
                        "Cập nhật phân công gọi video #" + id,
                        "Lịch gọi video #" + id + " đã đổi sang " + DISPLAY_TIME.format(newStart)
                                + " và được chuyển cho nhân viên khác hỗ trợ.",
                        "VIDEO_CALL", now);
            }
            return null;
        });
    }

    /**
     * Staff reports busy and hands off the call to a specific available colleague,
     * OR lets the system auto-assign another free colleague (or open it to the team queue).
     */
    public String reassignStaff(Account staff, int id, Integer replacementStaffId, String reason) throws SQLException {
        if (!staff.isVideoCallStaff()) {
            throw new SecurityException();
        }
        return transaction(connection -> {
            var call = required(calls.lockCall(connection, id));
            requireState((String) call.get("status"), "SCHEDULED",
                    "Chỉ có thể chuyển nhân viên gọi thay khi cuộc gọi đang ở trạng thái Đã lên lịch.");
            if (isDirectCallback(call)) {
                throw new IllegalStateException("Đây là cuộc gọi lại trực tiếp giữa gia đình và cư dân, không cần nhân viên điều phối.");
            }
            LocalDateTime start = dateTimeValue(call.get("scheduledAt"));
            if (start == null) {
                throw new IllegalStateException("Lịch gọi chưa có thời điểm cụ thể.");
            }
            int duration = call.get("duration") instanceof Integer d && d > 0 ? d : 30;
            LocalDateTime end = start.plusMinutes(duration);
            Integer previousStaffId = (Integer) call.get("staffId");
            LocalDateTime now = now();
            String reasonText = reason == null ? "Nhân viên đang bận công việc khác." : reason;

            if (replacementStaffId != null) {
                var target = calls.findActiveVideoCallStaff(connection, replacementStaffId);
                if (target.isEmpty()) {
                    throw new IllegalArgumentException("Nhân viên thay thế không tồn tại hoặc không thuộc nhóm hỗ trợ gọi video.");
                }
                if (replacementStaffId.equals(previousStaffId)) {
                    throw new IllegalArgumentException("Nhân viên này hiện đã phụ trách cuộc gọi rồi.");
                }
                String busy = staffBusyReason(connection, replacementStaffId, id, start, end);
                if (busy != null) {
                    throw new IllegalStateException("Không thể chuyển cho " + target.get("name") + ": " + busy + ".");
                }
                String targetName = (String) target.get("name");
                String updatedNote = appendNote((String) call.get("reviewNote"), now,
                        "Chuyển nhân viên gọi thay (" + staff.fullName() + " → " + targetName + ")", reasonText);
                calls.assignStaff(connection, id, replacementStaffId, staff.id(), now, updatedNote);

                String msg = staff.fullName() + " báo bận (" + reasonText + ") và chuyển lịch gọi video #" + id
                        + " của cư dân " + call.get("elderly") + " lúc " + DISPLAY_TIME.format(start)
                        + " sang nhân viên " + targetName + " hỗ trợ thay.";
                calls.notifyUser(connection, replacementStaffId, "Phân công gọi thay video #" + id, msg, "VIDEO_CALL_REMINDER", now);
                calls.notifyUser(connection, (Integer) call.get("familyId"), "Cập nhật nhân viên hỗ trợ gọi video #" + id, msg, "VIDEO_CALL", now);
                return "reassigned";
            }

            // Auto-find another available colleague excluding the staff reporting busy (and current assignee).
            Integer exclude = previousStaffId != null ? previousStaffId : staff.id();
            var autoTarget = findAvailableStaff(connection, id, start, end, exclude);
            if (autoTarget != null) {
                int newStaffId = (Integer) autoTarget.get("id");
                String newStaffName = (String) autoTarget.get("name");
                String updatedNote = appendNote((String) call.get("reviewNote"), now,
                        "Báo bận · hệ thống tự chuyển cho " + newStaffName, reasonText);
                calls.assignStaff(connection, id, newStaffId, staff.id(), now, updatedNote);

                String msg = staff.fullName() + " báo bận (" + reasonText + "). Hệ thống đã tự động chuyển lịch gọi video #" + id
                        + " của cư dân " + call.get("elderly") + " lúc " + DISPLAY_TIME.format(start)
                        + " sang nhân viên " + newStaffName + " hỗ trợ thay.";
                calls.notifyUser(connection, newStaffId, "Hệ thống chuyển lịch gọi thay #" + id, msg, "VIDEO_CALL_REMINDER", now);
                calls.notifyUser(connection, (Integer) call.get("familyId"), "Cập nhật nhân viên hỗ trợ gọi video #" + id, msg, "VIDEO_CALL", now);
                return "reassigned_auto";
            }

            // No other staff free right now -> release to unassigned pool and alert colleagues.
            String updatedNote = appendNote((String) call.get("reviewNote"), now,
                    "Nhân viên " + staff.fullName() + " báo bận · mở nhận gọi thay", reasonText);
            calls.assignStaff(connection, id, null, staff.id(), now, updatedNote);
            calls.notifyOtherVideoCallStaff(connection, staff.id(),
                    "Cần nhân viên gọi thay lịch video #" + id,
                    staff.fullName() + " báo bận (" + reasonText + ") cho lịch gọi video #" + id
                            + " của cư dân " + call.get("elderly") + " lúc " + DISPLAY_TIME.format(start)
                            + ". Đồng nghiệp nào sắp xếp được vui lòng vào nhận hỗ trợ thay.",
                    "VIDEO_CALL_REMINDER", now);
            return "released";
        });
    }

    /** Another staff member claims / takes over a scheduled call when the assigned colleague is busy or unassigned. */
    public void takeoverCall(Account staff, int id, String note) throws SQLException {
        if (!staff.isVideoCallStaff()) {
            throw new SecurityException();
        }
        transaction(connection -> {
            var call = required(calls.lockCall(connection, id));
            requireState((String) call.get("status"), "SCHEDULED",
                    "Chỉ có thể nhận hỗ trợ thay cho lịch gọi đang ở trạng thái Đã lên lịch.");
            if (isDirectCallback(call)) {
                throw new IllegalStateException("Đây là cuộc gọi lại trực tiếp giữa gia đình và cư dân, không cần nhân viên nhận thay.");
            }
            Integer previousStaffId = (Integer) call.get("staffId");
            if (Integer.valueOf(staff.id()).equals(previousStaffId)) {
                throw new IllegalStateException("Bạn hiện đã là nhân viên phụ trách cuộc gọi này.");
            }
            LocalDateTime start = dateTimeValue(call.get("scheduledAt"));
            if (start != null) {
                int duration = call.get("duration") instanceof Integer d && d > 0 ? d : 30;
                String busy = staffBusyReason(connection, staff.id(), id, start, start.plusMinutes(duration));
                if (busy != null) {
                    throw new IllegalStateException("Bạn đang bận ở khung giờ này: " + busy + ".");
                }
            }

            LocalDateTime now = now();
            String label = previousStaffId == null
                    ? "Nhân viên " + staff.fullName() + " nhận hỗ trợ cuộc gọi"
                    : "Nhân viên " + staff.fullName() + " nhận gọi thay cho " + call.get("staff");
            String updatedNote = appendNote((String) call.get("reviewNote"), now, label,
                    note == null ? "Sẵn sàng chuẩn bị thiết bị và hỗ trợ cư dân." : note);

            calls.assignStaff(connection, id, staff.id(), staff.id(), now, updatedNote);
            String msg = "Nhân viên " + staff.fullName() + " đã nhận hỗ trợ thay cho lịch gọi video #" + id
                    + " của cư dân " + call.get("elderly")
                    + (start != null ? " lúc " + DISPLAY_TIME.format(start) : "") + ".";
            calls.notifyUser(connection, (Integer) call.get("familyId"), "Nhân viên nhận hỗ trợ gọi video #" + id, msg, "VIDEO_CALL", now);
            if (previousStaffId != null) {
                calls.notifyUser(connection, previousStaffId, "Đồng nghiệp đã nhận gọi thay #" + id, msg, "VIDEO_CALL", now);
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
            if (isDirectCallback(call)) {
                throw new IllegalStateException("Cuộc gọi lại trực tiếp đã có sẵn phòng Jitsi Meet, không cần nhân viên chuẩn bị thiết bị.");
            }
            if (call.get("sessionCode") != null) {
                throw new IllegalStateException("Thiết bị đã được chuẩn bị sẵn sàng cho cuộc gọi này.");
            }
            LocalDateTime now = now();
            Integer previousStaffId = (Integer) call.get("staffId");
            String sessionCode = generateSessionCode(id);
            String handoverInfo = previousStaffId != null && !previousStaffId.equals(staff.id())
                    ? " (gọi thay cho " + call.get("staff") + ")"
                    : "";
            String updatedNote = appendNote((String) call.get("reviewNote"), now,
                    "Nhân viên chuẩn bị thiết bị (" + staff.fullName() + handoverInfo + ")",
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
            if (isDirectCallback(call)) {
                throw new IllegalStateException("Cuộc gọi lại trực tiếp do người thân và cư dân tự bấm Nghe máy hoặc Từ chối, không đi qua bước nhân viên.");
            }
            if (call.get("sessionCode") == null) {
                throw new IllegalStateException("Nhân viên cần chuẩn bị thiết bị và hỗ trợ cư dân trước bước này.");
            }
            LocalDateTime now = now();
            String actorLabel = actor.role() == Role.ELDERLY
                    ? "Cư dân xác nhận"
                    : "Nhân viên " + actor.fullName() + " ghi nhận ý kiến cư dân";

            if (agree) {
                String updatedNote = appendNote((String) call.get("reviewNote"), now, actorLabel,
                        "Cư dân đồng ý tham gia cuộc gọi video. Hệ thống đã thiết lập phòng Jitsi Meet.");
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
            if (isDirectCallback(call)) {
                throw new IllegalStateException("Cuộc gọi lại trực tiếp do người thân và cư dân tự quản lý, không cần nhân viên đánh dấu bỏ lỡ.");
            }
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

    /**
     * Direct callback between Family and Elderly (like Zalo) after a call ended, without requiring Care Staff.
     * Enforces BR55 (center video call hours + resident care/medical schedule) and creates a direct ringing session
     * with a ready Jitsi Meet room so the other party can answer immediately.
     */
    public int startDirectCallback(Account caller, int sourceCallId) throws SQLException {
        if (caller.role() != Role.FAMILY && caller.role() != Role.ELDERLY) {
            throw new SecurityException();
        }
        return transaction(connection -> {
            var source = required(calls.lockCall(connection, sourceCallId));
            verifyParticipant(caller, source);
            String sourceStatus = (String) source.get("status");
            if (!HISTORY_STATUSES.contains(sourceStatus)) {
                throw new IllegalStateException("Chỉ có thể gọi lại trực tiếp sau khi cuộc gọi trước đã kết thúc.");
            }
            Integer elderlyUserId = (Integer) source.get("elderlyUserId");
            if (elderlyUserId == null) {
                throw new IllegalStateException("Cư dân chưa có tài khoản đăng nhập riêng nên cần nhân viên hỗ trợ chuẩn bị thiết bị.");
            }
            int familyId = (Integer) source.get("familyId");
            int elderlyId = (Integer) source.get("elderlyId");
            if (calls.hasActiveDirectOrLiveCall(connection, familyId, elderlyId)) {
                throw new IllegalStateException("Đang có một cuộc gọi trực tiếp đang đổ chuông hoặc đang diễn ra giữa hai bên.");
            }

            int duration = source.get("duration") instanceof Integer d && d >= 10 ? Math.min(d, 30) : 15;
            LocalDateTime exactNow = now();
            validateDirectCallbackWindow(connection, elderlyId, exactNow, duration);
            boolean callerIsFamily = caller.role() == Role.FAMILY;
            Boolean initialConsent = callerIsFamily ? null : Boolean.TRUE;
            String receiverName = (String) (callerIsFamily ? source.get("elderly") : source.get("family"));
            String purpose = "Gọi lại trực tiếp (từ cuộc gọi #" + sourceCallId + ")";
            String note = formatNote(exactNow, caller.fullName() + " gọi lại trực tiếp",
                    "Khởi tạo cuộc gọi lại trực tiếp không qua nhân viên chăm sóc, đang chờ " + receiverName + " nghe máy.");

            int newId = calls.insertDirectCallback(connection, familyId, elderlyId, caller.id(),
                    exactNow, duration, initialConsent, purpose, note);
            calls.setSessionCode(connection, newId, generateSessionCode(newId));

            int receiverUserId = callerIsFamily ? elderlyUserId : familyId;
            String title = "Cuộc gọi lại trực tiếp từ " + caller.fullName() + " (#" + newId + ")";
            String body = caller.fullName() + " đang gọi lại video trực tiếp (không cần nhân viên). "
                    + "Vào Lịch gọi video để bấm Nghe máy và kết nối ngay!";
            calls.notifyUser(connection, receiverUserId, title, body, "VIDEO_CALL_REMINDER", exactNow);
            return newId;
        });
    }

    /** Receiver (Elderly or Family) answers an incoming direct callback and enters the Jitsi room immediately. */
    public void answerDirectCallback(Account receiver, int id) throws SQLException {
        if (receiver.role() != Role.FAMILY && receiver.role() != Role.ELDERLY) {
            throw new SecurityException();
        }
        transaction(connection -> {
            var call = required(calls.lockCall(connection, id));
            verifyParticipant(receiver, call);
            requireState((String) call.get("status"), "SCHEDULED", "Cuộc gọi lại này không còn ở trạng thái chờ nghe máy.");
            if (!isDirectCallback(call)) {
                throw new IllegalStateException("Đây không phải cuộc gọi lại trực tiếp.");
            }
            if (Integer.valueOf(receiver.id()).equals(call.get("reviewedBy"))) {
                throw new IllegalStateException("Bạn là người gọi — vui lòng chờ bên kia nghe máy.");
            }
            LocalDateTime now = now();
            String updatedNote = appendNote((String) call.get("reviewNote"), now,
                    receiver.fullName() + " đã nghe máy",
                    "Kết nối trực tiếp vào phòng Jitsi Meet (không qua nhân viên chăm sóc).");
            calls.startCall(connection, id, now, updatedNote);

            if (call.get("reviewedBy") instanceof Integer callerId) {
                calls.notifyUser(connection, callerId,
                        receiver.fullName() + " đã nghe máy (#" + id + ")",
                        receiver.fullName() + " đã chấp nhận cuộc gọi lại trực tiếp. Phòng Jitsi Meet đang hoạt động.",
                        "VIDEO_CALL", now);
            }
            return null;
        });
    }

    /** Receiver declines an incoming direct callback (respecting BR58 consent without Staff). */
    public void declineDirectCallback(Account receiver, int id, String reason) throws SQLException {
        if (receiver.role() != Role.FAMILY && receiver.role() != Role.ELDERLY) {
            throw new SecurityException();
        }
        transaction(connection -> {
            var call = required(calls.lockCall(connection, id));
            verifyParticipant(receiver, call);
            requireState((String) call.get("status"), "SCHEDULED", "Cuộc gọi lại này không còn ở trạng thái chờ nghe máy.");
            if (!isDirectCallback(call)) {
                throw new IllegalStateException("Đây không phải cuộc gọi lại trực tiếp.");
            }
            if (Integer.valueOf(receiver.id()).equals(call.get("reviewedBy"))) {
                throw new IllegalStateException("Dùng nút Hủy cuộc gọi để kết thúc lượt gọi của bạn.");
            }
            LocalDateTime now = now();
            String detail = reason == null ? receiver.fullName() + " chưa thể nghe máy lúc này." : reason;
            String updatedNote = appendNote((String) call.get("reviewNote"), now,
                    receiver.fullName() + " từ chối cuộc gọi lại", detail);
            if (receiver.role() == Role.ELDERLY) {
                calls.refuseCall(connection, id, now, updatedNote);
            } else {
                calls.cancelCall(connection, id, now, updatedNote);
            }
            if (call.get("reviewedBy") instanceof Integer callerId) {
                calls.notifyUser(connection, callerId,
                        receiver.fullName() + " đã từ chối cuộc gọi lại (#" + id + ")",
                        "Cuộc gọi lại trực tiếp #" + id + " đã bị hủy. Ghi chú: " + detail,
                        "VIDEO_CALL", now);
            }
            return null;
        });
    }

    public void cancelCall(Account actor, int id, String reason) throws SQLException {
        transaction(connection -> {
            var call = required(calls.lockCall(connection, id));
            boolean direct = isDirectCallback(call);
            if (actor.role() == Role.FAMILY) {
                requireOwner(actor, call);
            } else if (actor.role() == Role.ELDERLY) {
                if (!direct || !Integer.valueOf(actor.id()).equals(call.get("elderlyUserId"))) {
                    throw new SecurityException();
                }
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
            if (direct) {
                if (actor.role() == Role.FAMILY && call.get("elderlyUserId") instanceof Integer elderlyUserId) {
                    calls.notifyUser(connection, elderlyUserId, "Cuộc gọi lại #" + id + " đã được hủy", msg, "VIDEO_CALL", now);
                } else if (actor.role() == Role.ELDERLY) {
                    calls.notifyUser(connection, (Integer) call.get("familyId"), "Cuộc gọi lại #" + id + " đã được hủy", msg, "VIDEO_CALL", now);
                }
            } else if (actor.role() == Role.FAMILY) {
                if (call.get("staffId") instanceof Integer staffId) {
                    calls.notifyUser(connection, staffId, "Gia đình đã hủy lịch gọi video #" + id, msg, "VIDEO_CALL", now);
                } else {
                    calls.notifyAllVideoCallStaff(connection, "Gia đình đã hủy lịch gọi video #" + id, msg, "VIDEO_CALL", now);
                }
                if ("SCHEDULED".equals(status) && call.get("elderlyUserId") instanceof Integer elderlyUserId) {
                    calls.notifyUser(connection, elderlyUserId, "Lịch gọi video #" + id + " đã bị hủy", msg, "VIDEO_CALL", now);
                }
            } else {
                calls.notifyUser(connection, (Integer) call.get("familyId"), "Lịch gọi video #" + id + " đã bị hủy", msg, "VIDEO_CALL", now);
                if ("SCHEDULED".equals(status) && call.get("elderlyUserId") instanceof Integer elderlyUserId) {
                    calls.notifyUser(connection, elderlyUserId, "Lịch gọi video #" + id + " đã bị hủy", msg, "VIDEO_CALL", now);
                }
            }
            return null;
        });
    }

    private List<Map<String, Object>> loadCallsForAccount(Connection connection, Account account) throws SQLException {
        return switch (account.role()) {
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
    }

    /** Builds the staff roster annotated with real-time busy/free status for [start, end). */
    private List<Map<String, Object>> buildStaffRoster(Connection connection, int appointmentId,
                                                       LocalDateTime start, LocalDateTime end,
                                                       Integer currentStaffId) throws SQLException {
        var result = new ArrayList<Map<String, Object>>();
        for (var candidate : calls.videoCallStaffCandidates(connection)) {
            int staffId = (Integer) candidate.get("id");
            String busy = staffBusyReason(connection, staffId, appointmentId, start, end);
            var item = new LinkedHashMap<String, Object>(candidate);
            item.put("positionLabel", Constants.POSITION_LABELS.getOrDefault(candidate.get("position"), String.valueOf(candidate.get("position"))));
            item.put("current", Integer.valueOf(staffId).equals(currentStaffId));
            item.put("available", busy == null);
            item.put("busyReason", busy);
            result.add(item);
        }
        return result;
    }

    private Map<String, Object> findAvailableStaff(Connection connection, int excludedAppointmentId,
                                                   LocalDateTime start, LocalDateTime end,
                                                   Integer excludedStaffId) throws SQLException {
        for (var candidate : calls.videoCallStaffCandidates(connection)) {
            int staffId = (Integer) candidate.get("id");
            if (excludedStaffId != null && excludedStaffId == staffId) {
                continue;
            }
            if (staffBusyReason(connection, staffId, excludedAppointmentId, start, end) == null) {
                return candidate;
            }
        }
        return null;
    }

    /** Returns null if staff is free in [start, end), or a Vietnamese reason why they are busy. */
    private String staffBusyReason(Connection connection, int staffId, int excludedAppointmentId,
                                   LocalDateTime start, LocalDateTime end) throws SQLException {
        for (var other : calls.staffScheduledAppointments(connection, staffId, excludedAppointmentId)) {
            LocalDateTime otherStart = dateTimeValue(other.get("scheduled"));
            int otherDuration = other.get("duration") instanceof Integer d && d > 0 ? d : 30;
            LocalDateTime otherEnd = otherStart.plusMinutes(otherDuration);
            if (otherStart.isBefore(end) && start.isBefore(otherEnd)) {
                String kind = "VISIT".equals(other.get("type")) ? "lịch thăm nom" : "lịch gọi video";
                return "trùng " + kind + " #" + other.get("id") + " (" + DISPLAY_TIME.format(otherStart) + ")";
            }
        }
        var task = calls.staffOverlappingCareTask(connection, staffId, start, end);
        if (!task.isEmpty()) {
            return "bận công việc \"" + task.get("title") + "\" lúc "
                    + DISPLAY_TIME.format(dateTimeValue(task.get("scheduled")));
        }
        return null;
    }

    /** Enforces BR55 and center video call hours for the resident. */
    private void validateResidentAvailability(Connection connection, int elderlyId, int currentAppointmentId,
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

    /** Validates resident eligibility & immediate care/medical conflicts (BR55) for an on-demand direct callback. */
    private void validateDirectCallbackWindow(Connection connection, int elderlyId,
                                              LocalDateTime start, int durationMinutes) throws SQLException {
        if (calls.lockActiveResident(connection, elderlyId).isEmpty()) {
            throw new IllegalStateException("Hồ sơ cư dân không còn ở trạng thái đang lưu trú.");
        }
        if (!calls.hasActiveStayOn(connection, elderlyId, start.toLocalDate())) {
            throw new IllegalStateException("Cư dân hiện không nằm trong kỳ lưu trú đang hoạt động.");
        }
        LocalDateTime end = start.plusMinutes(durationMinutes);
        var careConflict = calls.overlappingCareTask(connection, elderlyId, start, end);
        if (!careConflict.isEmpty()) {
            throw new IllegalStateException("Cư dân đang có công việc chăm sóc \"" + careConflict.get("title")
                    + "\" lúc " + DISPLAY_TIME.format(dateTimeValue(careConflict.get("scheduled"))) + ".");
        }
        for (var exam : calls.nearbyExams(connection, elderlyId, start.minusMinutes(30), end)) {
            LocalDateTime examStart = dateTimeValue(exam.get("scheduled"));
            LocalDateTime examEnd = examStart.plusMinutes(30);
            if (examStart.isBefore(end) && start.isBefore(examEnd)) {
                throw new IllegalStateException("Cư dân đang có lịch khám sức khỏe lúc "
                        + DISPLAY_TIME.format(examStart) + ".");
            }
        }
        var medConflict = calls.overlappingMedication(connection, elderlyId, start, end);
        if (!medConflict.isEmpty()) {
            throw new IllegalStateException("Cư dân đang đến giờ dùng thuốc (" + medConflict.get("medicine")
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
            calls.notifyAllVideoCallStaff(connection, "Cần nhân viên nhận lịch gọi video #" + id,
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

    private static String jitsiDomain() {
        String env = System.getenv("ELDERCARE_JITSI_DOMAIN");
        return env != null && !env.isBlank() ? env.trim() : DEFAULT_JITSI_DOMAIN;
    }

    private static boolean matchesSearch(Map<String, Object> call, String needle) {
        for (String key : List.of("id", "elderly", "family", "staff", "sessionCode", "purpose")) {
            Object v = call.get(key);
            if (v != null && v.toString().toLowerCase(Locale.ROOT).contains(needle)) {
                return true;
            }
        }
        return false;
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

    private static boolean isDirectCallback(Map<String, Object> call) {
        Object staffId = call.get("staffId");
        Object sessionCode = call.get("sessionCode");
        Object reviewedBy = call.get("reviewedBy");
        if (staffId != null || sessionCode == null || reviewedBy == null) {
            return false;
        }
        return reviewedBy.equals(call.get("familyId")) || reviewedBy.equals(call.get("elderlyUserId"));
    }

    private static void enrich(Map<String, Object> call) {
        String status = (String) call.get("status");
        Object staffId = call.get("staffId");
        Object sessionCode = call.get("sessionCode");
        boolean directCallback = isDirectCallback(call);
        String stage;
        String stageLabel;
        if ("SCHEDULED".equals(status)) {
            if (directCallback) {
                stage = "DIRECT_RINGING";
                stageLabel = "Đang gọi lại trực tiếp · chờ nghe máy";
            } else if (sessionCode != null) {
                stage = "DEVICE_READY";
                stageLabel = "Thiết bị sẵn sàng · chờ cư dân đồng ý";
            } else if (staffId == null) {
                stage = "NEEDS_STAFF";
                stageLabel = "Đã hẹn lịch · cần nhân viên nhận hỗ trợ";
            } else {
                stage = "SCHEDULED";
                stageLabel = "Đã lên lịch · chờ chuẩn bị thiết bị";
            }
        } else if ("PENDING".equals(status)) {
            stage = "PENDING";
            stageLabel = "Chờ xác nhận lịch";
        } else {
            stage = status;
            stageLabel = Constants.VIDEO_CALL_STATUS_LABELS.getOrDefault(status, status);
        }
        call.put("stage", stage);
        call.put("stageLabel", stageLabel);
        call.put("statusLabel", Constants.VIDEO_CALL_STATUS_LABELS.getOrDefault(status, status));
        call.put("directCallback", directCallback);
        call.put("directCallerId", directCallback ? call.get("reviewedBy") : null);
        call.put("directCallerName", directCallback ? call.get("reviewer") : null);
        call.put("canDirectCallback", HISTORY_STATUSES.contains(status) && call.get("elderlyUserId") != null);
        Object consent = call.get("elderlyConsent");
        call.put("elderlyConsentLabel", consent instanceof Boolean agreed
                ? (agreed ? "Đồng ý tham gia" : "Từ chối tham gia")
                : "Chưa xác nhận");

        LocalDateTime scheduled = dateTimeValue(call.get("scheduledAt"));
        if (scheduled != null) {
            call.put("scheduledInput", INPUT_TIME.format(scheduled));
            LocalDateTime current = now();
            boolean reminder = "SCHEDULED".equals(status)
                    && !directCallback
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
                long secs = Math.max(0, Duration.between(started, ended).getSeconds());
                call.put("actualSeconds", secs);
                call.put("actualDurationText", formatSeconds(secs));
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
        return formatSeconds(Math.max(0, Duration.between(start, end).getSeconds()));
    }

    private static String formatSeconds(long totalSeconds) {
        long hours = totalSeconds / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long seconds = totalSeconds % 60;
        if (hours > 0) {
            return hours + " giờ " + minutes + " phút";
        }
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

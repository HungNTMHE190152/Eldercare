package com.eldercare.repository;

import com.eldercare.constants.CenterTime;
import com.eldercare.dto.VideoCallProposal;
import com.eldercare.dto.VideoCallRequest;
import com.eldercare.model.Account;
import com.eldercare.model.Role;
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

import static com.eldercare.utils.Jdbc.insert;
import static com.eldercare.utils.Jdbc.one;
import static com.eldercare.utils.Jdbc.rows;
import static com.eldercare.utils.Jdbc.transaction;
import static com.eldercare.utils.Jdbc.update;

public final class VideoCallStore {
    public static final Map<String, String> STATUS_LABELS = Map.of(
            "PENDING", "Chờ sắp xếp",
            "SCHEDULED", "Đã lên lịch",
            "IN_PROGRESS", "Đang gọi",
            "COMPLETED", "Đã hoàn thành",
            "CANCELLED", "Đã hủy",
            "MISSED", "Bỏ lỡ cuộc gọi");

    private static final DateTimeFormatter DISPLAY_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter NOTE_TIME = DateTimeFormatter.ofPattern("dd/MM HH:mm");
    private static final DateTimeFormatter INPUT_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String DEFAULT_HOURS = "08:00-20:00";

    private static final String CALL_SELECT = """
            SELECT a.AppointmentID AS id, a.FamilyUserID AS familyId, a.ElderlyID AS elderlyId,
                   a.StaffID AS staffId, a.RequestedAt AS requestedAt, a.ScheduledAt AS scheduledAt,
                   a.DurationMinutes AS duration, a.ConfirmedAt AS confirmedAt, a.SessionCode AS sessionCode,
                   a.StartedAt AS startedAt, a.EndedAt AS endedAt, a.Status AS status,
                   a.ElderlyConsent AS elderlyConsent, a.ReviewedBy AS reviewedBy, a.ReviewedAt AS reviewedAt,
                   a.ReviewNote AS reviewNote, a.Purpose AS purpose,
                   e.FullName AS elderly, e.UserID AS elderlyUserId,
                   uf.FullName AS family, uf.Phone AS familyPhone,
                   us.FullName AS staff, ur.FullName AS reviewer,
                   fr.RelationshipType AS relationship,
                   loc.location AS location, loc.stayEnds AS stayEnds
            FROM dbo.FamilyAppointments a
            JOIN dbo.ElderlyProfiles e ON e.ElderlyID = a.ElderlyID
            JOIN dbo.Users uf ON uf.UserID = a.FamilyUserID
            JOIN dbo.FamilyRelationships fr ON fr.FamilyUserID = a.FamilyUserID AND fr.ElderlyID = a.ElderlyID
            LEFT JOIN dbo.Users us ON us.UserID = a.StaffID
            LEFT JOIN dbo.Users ur ON ur.UserID = a.ReviewedBy
            OUTER APPLY (
                SELECT TOP (1)
                       CONCAT(l.BuildingName, N' · Tầng ', l.FloorNumber, N' · Phòng ', rm.RoomNumber, N' · Giường ', b.BedNumber) AS location,
                       rr.PlannedEndDate AS stayEnds
                FROM dbo.ResidencyRecords rr
                JOIN dbo.Beds b ON b.BedID = rr.BedID
                JOIN dbo.Rooms rm ON rm.RoomID = b.RoomID
                JOIN dbo.FacilityLocations l ON l.FloorID = rm.FloorID
                WHERE rr.ElderlyID = a.ElderlyID
                ORDER BY CASE WHEN rr.Status = 'ACTIVE' THEN 0 ELSE 1 END, rr.ResidencyID DESC
            ) loc
            WHERE a.AppointmentType = 'VIDEO_CALL'
            """;

    public Map<String, Object> overview(Account account) throws SQLException {
        try (var connection = Database.connect()) {
            List<Map<String, Object>> calls = switch (account.role()) {
                case FAMILY -> rows(connection, CALL_SELECT + """
                        AND a.FamilyUserID = ?
                        ORDER BY CASE a.Status
                            WHEN 'IN_PROGRESS' THEN 0
                            WHEN 'SCHEDULED' THEN 1
                            WHEN 'PENDING' THEN 2
                            ELSE 3 END,
                            ISNULL(a.ScheduledAt, a.RequestedAt) DESC, a.AppointmentID DESC
                        """, account.id());
                case ELDERLY -> rows(connection, CALL_SELECT + """
                        AND e.UserID = ?
                        ORDER BY CASE a.Status
                            WHEN 'IN_PROGRESS' THEN 0
                            WHEN 'SCHEDULED' THEN 1
                            WHEN 'PENDING' THEN 2
                            ELSE 3 END,
                            ISNULL(a.ScheduledAt, a.RequestedAt) DESC, a.AppointmentID DESC
                        """, account.id());
                case STAFF -> {
                    if (!account.isVideoCallStaff()) {
                        throw new SecurityException();
                    }
                    yield rows(connection, CALL_SELECT + """
                            ORDER BY CASE a.Status
                                WHEN 'IN_PROGRESS' THEN 0
                                WHEN 'PENDING' THEN 1
                                WHEN 'SCHEDULED' THEN 2
                                ELSE 3 END,
                                ISNULL(a.ScheduledAt, a.RequestedAt) ASC, a.AppointmentID DESC
                            """);
                }
                default -> throw new SecurityException();
            };

            List<Map<String, Object>> reminders = new ArrayList<>();
            for (var call : calls) {
                enrich(call);
                if (Boolean.TRUE.equals(call.get("upcomingReminder")) || "IN_PROGRESS".equals(call.get("status"))) {
                    reminders.add(call);
                }
            }

            var data = new LinkedHashMap<String, Object>();
            data.put("calls", calls);
            data.put("reminders", reminders);
            data.put("videoCallHours", videoCallHours(connection));
            data.put("notifications", rows(connection, """
                    SELECT TOP (10) Title AS title, Content AS content, NotificationType AS type, CreatedAt AS created
                    FROM dbo.Notifications
                    WHERE UserID = ? AND NotificationType IN ('VIDEO_CALL', 'VIDEO_CALL_REMINDER')
                    ORDER BY NotificationID DESC
                    """, account.id()));

            if (account.role() == Role.FAMILY) {
                data.put("residents", rows(connection, """
                        SELECT DISTINCT e.ElderlyID AS id, e.FullName AS name, fr.RelationshipType AS relationship
                        FROM dbo.FamilyRelationships fr
                        JOIN dbo.ElderlyProfiles e ON e.ElderlyID = fr.ElderlyID
                        JOIN dbo.ResidencyRecords r ON r.ElderlyID = e.ElderlyID
                        WHERE fr.FamilyUserID = ? AND fr.VerificationStatus = 'VERIFIED'
                          AND e.Status = 'ACTIVE' AND r.Status = 'ACTIVE'
                        ORDER BY e.FullName
                        """, account.id()));
            }
            return data;
        }
    }

    public Map<String, Object> detail(Account account, int id) throws SQLException {
        try (var connection = Database.connect()) {
            var call = findAccessible(connection, account, id);
            enrich(call);

            var data = new LinkedHashMap<String, Object>();
            data.put("call", call);
            data.put("videoCallHours", videoCallHours(connection));
            data.put("notifications", rows(connection, """
                    SELECT TOP (6) Title AS title, Content AS content, NotificationType AS type, CreatedAt AS created
                    FROM dbo.Notifications
                    WHERE UserID = ? AND NotificationType IN ('VIDEO_CALL', 'VIDEO_CALL_REMINDER')
                    ORDER BY NotificationID DESC
                    """, account.id()));

            if (account.isVideoCallStaff()) {
                int elderlyId = (Integer) call.get("elderlyId");
                LocalDateTime from = LocalDate.now(CenterTime.ZONE).atStartOfDay();
                LocalDateTime until = from.plusDays(14);
                data.put("careTasks", rows(connection, """
                        SELECT t.TaskName AS title, t.TaskType AS type, t.ScheduledTime AS scheduled, t.Status AS status
                        FROM dbo.CareTasks t
                        JOIN dbo.CarePlans p ON p.CarePlanID = t.CarePlanID
                        WHERE p.ElderlyID = ? AND p.Status IN ('CONFIRMED', 'ACTIVE')
                          AND t.Status NOT IN ('CANCELLED', 'COMPLETED')
                          AND t.ScheduledTime >= ? AND t.ScheduledTime < ?
                        ORDER BY t.ScheduledTime
                        """, elderlyId, from, until));
                data.put("exams", rows(connection, """
                        SELECT ExaminationType AS type, ScheduledAt AS scheduled, Status AS status
                        FROM dbo.MedicalRecords
                        WHERE ElderlyID = ? AND Status = 'SCHEDULED'
                          AND ScheduledAt >= ? AND ScheduledAt < ?
                        ORDER BY ScheduledAt
                        """, elderlyId, from, until));
                data.put("medications", rows(connection, """
                        SELECT pr.MedicineName AS medicine, ms.ScheduledTime AS scheduled, ms.Status AS status
                        FROM dbo.MedicationSchedules ms
                        JOIN dbo.Prescriptions pr ON pr.PrescriptionID = ms.PrescriptionID
                        JOIN dbo.MedicalRecords mr ON mr.MedicalRecordID = pr.MedicalRecordID
                        WHERE mr.ElderlyID = ? AND pr.Status = 'ACTIVE' AND ms.Status = 'PENDING'
                          AND ms.ScheduledTime >= ? AND ms.ScheduledTime < ?
                        ORDER BY ms.ScheduledTime
                        """, elderlyId, from, until));
                data.put("otherAppointments", rows(connection, """
                        SELECT AppointmentID AS id, AppointmentType AS type, ScheduledAt AS scheduled,
                               ISNULL(DurationMinutes, 30) AS duration, Status AS status
                        FROM dbo.FamilyAppointments
                        WHERE ElderlyID = ? AND AppointmentID <> ?
                          AND Status IN ('PENDING', 'SCHEDULED', 'IN_PROGRESS')
                          AND ScheduledAt IS NOT NULL AND ScheduledAt >= ?
                        ORDER BY ScheduledAt
                        """, elderlyId, id, from));
            }
            return data;
        }
    }

    public int createRequest(Account family, VideoCallRequest request) throws SQLException {
        if (family.role() != Role.FAMILY) {
            throw new SecurityException();
        }
        return transaction(connection -> {
            var resident = one(connection, """
                    SELECT TOP (1) e.ElderlyID AS id, e.FullName AS name
                    FROM dbo.FamilyRelationships fr
                    JOIN dbo.ElderlyProfiles e ON e.ElderlyID = fr.ElderlyID
                    JOIN dbo.ResidencyRecords r ON r.ElderlyID = e.ElderlyID
                    WHERE fr.FamilyUserID = ? AND fr.ElderlyID = ?
                      AND fr.VerificationStatus = 'VERIFIED'
                      AND e.Status = 'ACTIVE' AND r.Status = 'ACTIVE'
                    """, family.id(), request.elderlyId());
            if (resident.isEmpty()) {
                throw new IllegalStateException("Chỉ có thể đăng ký gọi video cho cư dân đang lưu trú và đã xác minh quan hệ.");
            }
            LocalDateTime now = now();
            String initialNote = request.preferredNote() == null ? null
                    : formatNote(now, "Người thân (khung giờ mong muốn)", request.preferredNote());
            int id = insert(connection, """
                    INSERT INTO dbo.FamilyAppointments
                        (FamilyUserID, ElderlyID, RequestedAt, DurationMinutes, Status, AppointmentType, Purpose, ReviewNote)
                    OUTPUT inserted.AppointmentID
                    VALUES (?, ?, ?, ?, 'PENDING', 'VIDEO_CALL', ?, ?)
                    """, family.id(), request.elderlyId(), now, request.durationMinutes(), request.purpose(), initialNote);

            notifyAllVideoCallStaff(connection, "Yêu cầu gọi video mới #" + id,
                    family.fullName() + " vừa gửi yêu cầu gọi video cho cư dân " + resident.get("name")
                            + " (thời lượng dự kiến " + request.durationMinutes() + " phút). Vui lòng kiểm tra lịch sinh hoạt và đề xuất khung giờ phù hợp.",
                    "VIDEO_CALL");
            return id;
        });
    }

    public void propose(Account staff, int id, VideoCallProposal proposal) throws SQLException {
        if (!staff.isVideoCallStaff()) {
            throw new SecurityException();
        }
        transaction(connection -> {
            var call = lockCall(connection, id);
            requireState((String) call.get("status"), "PENDING",
                    "Chỉ có thể đề xuất thời gian khi yêu cầu đang ở trạng thái chờ sắp xếp.");
            int elderlyId = (Integer) call.get("elderlyId");
            validateAvailability(connection, elderlyId, id, proposal.scheduledAt(), proposal.durationMinutes());

            LocalDateTime now = now();
            String label = "Nhân viên đề xuất " + DISPLAY_TIME.format(proposal.scheduledAt())
                    + " (" + proposal.durationMinutes() + " phút)";
            String updatedNote = appendNote((String) call.get("reviewNote"), now, label,
                    proposal.note() == null ? "Đã kiểm tra lịch sinh hoạt và chăm sóc của cư dân." : proposal.note());

            update(connection, """
                    UPDATE dbo.FamilyAppointments
                    SET StaffID = ?, ScheduledAt = ?, DurationMinutes = ?, ConfirmedAt = NULL,
                        ReviewedBy = ?, ReviewedAt = ?, ReviewNote = ?, Status = 'PENDING'
                    WHERE AppointmentID = ?
                    """, staff.id(), proposal.scheduledAt(), proposal.durationMinutes(),
                    staff.id(), now, updatedNote, id);

            notifyUser(connection, (Integer) call.get("familyId"),
                    "Đề xuất thời gian gọi video #" + id,
                    "Nhân viên " + staff.fullName() + " đề xuất gọi video với cư dân " + call.get("elderly")
                            + " vào lúc " + DISPLAY_TIME.format(proposal.scheduledAt())
                            + " (" + proposal.durationMinutes() + " phút). Vui lòng kiểm tra và xác nhận lịch.",
                    "VIDEO_CALL");
            return null;
        });
    }

    public void confirmSchedule(Account family, int id) throws SQLException {
        if (family.role() != Role.FAMILY) {
            throw new SecurityException();
        }
        transaction(connection -> {
            var call = lockCall(connection, id);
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

            update(connection, """
                    UPDATE dbo.FamilyAppointments
                    SET Status = 'SCHEDULED', ConfirmedAt = ?, ReviewNote = ?
                    WHERE AppointmentID = ?
                    """, now, updatedNote, id);

            sendReminders(connection, call, scheduledAt, duration, "Lịch gọi video đã được xác nhận và lên lịch.");
            return null;
        });
    }

    public void declineSchedule(Account family, int id, String reason) throws SQLException {
        if (family.role() != Role.FAMILY) {
            throw new SecurityException();
        }
        transaction(connection -> {
            var call = lockCall(connection, id);
            requireOwner(family, call);
            requireState((String) call.get("status"), "PENDING", "Chỉ có thể từ chối giờ đề xuất khi đang chờ xác nhận.");
            if (call.get("scheduledAt") == null) {
                throw new IllegalStateException("Chưa có khung giờ đề xuất để từ chối.");
            }
            LocalDateTime now = now();
            String updatedNote = appendNote((String) call.get("reviewNote"), now, "Người thân đề nghị đổi giờ", reason);

            update(connection, """
                    UPDATE dbo.FamilyAppointments
                    SET ScheduledAt = NULL, ConfirmedAt = NULL, ReviewNote = ?, Status = 'PENDING'
                    WHERE AppointmentID = ?
                    """, updatedNote, id);

            String content = family.fullName() + " chưa đồng ý khung giờ đề xuất cho lịch gọi video #" + id
                    + " với cư dân " + call.get("elderly") + ". Ghi chú: " + reason
                    + ". Vui lòng đề xuất thời gian khác.";
            if (call.get("staffId") instanceof Integer staffId) {
                notifyUser(connection, staffId, "Gia đình đề nghị đổi giờ gọi video #" + id, content, "VIDEO_CALL");
            } else {
                notifyAllVideoCallStaff(connection, "Gia đình đề nghị đổi giờ gọi video #" + id, content, "VIDEO_CALL");
            }
            return null;
        });
    }

    public void sendManualReminder(Account staff, int id) throws SQLException {
        if (!staff.isVideoCallStaff()) {
            throw new SecurityException();
        }
        transaction(connection -> {
            var call = lockCall(connection, id);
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
            var call = lockCall(connection, id);
            requireState((String) call.get("status"), "SCHEDULED", "Chỉ chuẩn bị thiết bị khi lịch gọi đang ở trạng thái Đã lên lịch.");
            if (call.get("sessionCode") != null) {
                throw new IllegalStateException("Thiết bị đã được chuẩn bị sẵn sàng cho cuộc gọi này.");
            }
            LocalDateTime now = now();
            String sessionCode = generateSessionCode(id);
            String updatedNote = appendNote((String) call.get("reviewNote"), now,
                    "Nhân viên chuẩn bị thiết bị (" + staff.fullName() + ")",
                    note == null ? "Thiết bị đã sẵn sàng, đang hỗ trợ cư dân xác nhận tham gia." : note);

            update(connection, """
                    UPDATE dbo.FamilyAppointments
                    SET StaffID = ?, SessionCode = ?, ReviewedBy = ?, ReviewedAt = ?, ReviewNote = ?
                    WHERE AppointmentID = ?
                    """, staff.id(), sessionCode, staff.id(), now, updatedNote, id);

            notifyUser(connection, (Integer) call.get("familyId"),
                    "Thiết bị gọi video #" + id + " đã sẵn sàng",
                    "Nhân viên " + staff.fullName() + " đã chuẩn bị thiết bị và đang hỗ trợ cư dân "
                            + call.get("elderly") + " xác nhận tham gia cuộc gọi.",
                    "VIDEO_CALL");
            if (call.get("elderlyUserId") instanceof Integer elderlyUserId) {
                notifyUser(connection, elderlyUserId,
                        "Mời xác nhận tham gia gọi video #" + id,
                        "Nhân viên " + staff.fullName() + " đã chuẩn bị thiết bị cho cuộc gọi video với "
                                + call.get("family") + ". Vui lòng chọn Đồng ý hoặc Từ chối tham gia.",
                        "VIDEO_CALL_REMINDER");
            }
            return null;
        });
    }

    public void respondConsent(Account actor, int id, boolean agree, String reason) throws SQLException {
        transaction(connection -> {
            var call = lockCall(connection, id);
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
                update(connection, """
                        UPDATE dbo.FamilyAppointments
                        SET ElderlyConsent = 1, Status = 'IN_PROGRESS', StartedAt = ?, ReviewNote = ?
                        WHERE AppointmentID = ?
                        """, now, updatedNote, id);

                String msg = "Cư dân " + call.get("elderly") + " đã đồng ý tham gia. Phòng gọi video #" + id
                        + " (mã " + call.get("sessionCode") + ") đang diễn ra.";
                notifyUser(connection, (Integer) call.get("familyId"), "Cuộc gọi video #" + id + " đã bắt đầu", msg, "VIDEO_CALL");
                if (call.get("staffId") instanceof Integer staffId && staffId != actor.id()) {
                    notifyUser(connection, staffId, "Cuộc gọi video #" + id + " đã bắt đầu", msg, "VIDEO_CALL");
                }
                if (call.get("elderlyUserId") instanceof Integer elderlyUserId && elderlyUserId != actor.id()) {
                    notifyUser(connection, elderlyUserId, "Cuộc gọi video #" + id + " đã bắt đầu", msg, "VIDEO_CALL");
                }
            } else {
                String detail = reason == null ? "Cư dân không đồng ý tham gia cuộc gọi lúc này." : reason;
                String updatedNote = appendNote((String) call.get("reviewNote"), now, actorLabel + " (từ chối)", detail);
                update(connection, """
                        UPDATE dbo.FamilyAppointments
                        SET ElderlyConsent = 0, Status = 'CANCELLED', ReviewedAt = ?, ReviewNote = ?
                        WHERE AppointmentID = ?
                        """, now, updatedNote, id);

                String msg = "Cuộc gọi video #" + id + " với cư dân " + call.get("elderly")
                        + " đã bị hủy do cư dân không đồng ý tham gia. Ghi chú: " + detail;
                notifyUser(connection, (Integer) call.get("familyId"), "Cuộc gọi video #" + id + " đã hủy", msg, "VIDEO_CALL");
                if (call.get("staffId") instanceof Integer staffId && staffId != actor.id()) {
                    notifyUser(connection, staffId, "Cuộc gọi video #" + id + " đã hủy", msg, "VIDEO_CALL");
                }
            }
            return null;
        });
    }

    public void completeCall(Account actor, int id, String summaryNote) throws SQLException {
        transaction(connection -> {
            var call = lockCall(connection, id);
            verifyParticipant(actor, call);
            requireState((String) call.get("status"), "IN_PROGRESS", "Chỉ có thể kết thúc cuộc gọi đang diễn ra.");

            LocalDateTime now = now();
            LocalDateTime startedAt = dateTimeValue(call.get("startedAt"));
            String durationText = startedAt == null ? "" : " Thời lượng thực tế: " + formatElapsed(startedAt, now) + ".";
            String updatedNote = appendNote((String) call.get("reviewNote"), now,
                    "Kết thúc cuộc gọi (" + actor.fullName() + ")",
                    (summaryNote == null ? "Cuộc gọi hoàn thành và đã lưu lịch sử." : summaryNote) + durationText);

            update(connection, """
                    UPDATE dbo.FamilyAppointments
                    SET Status = 'COMPLETED', EndedAt = ?, ReviewNote = ?
                    WHERE AppointmentID = ?
                    """, now, updatedNote, id);

            String msg = "Cuộc gọi video #" + id + " giữa " + call.get("family") + " và cư dân "
                    + call.get("elderly") + " đã hoàn thành và được lưu vào lịch sử." + durationText;
            notifyUser(connection, (Integer) call.get("familyId"), "Hoàn thành cuộc gọi video #" + id, msg, "VIDEO_CALL");
            if (call.get("staffId") instanceof Integer staffId) {
                notifyUser(connection, staffId, "Hoàn thành cuộc gọi video #" + id, msg, "VIDEO_CALL");
            }
            if (call.get("elderlyUserId") instanceof Integer elderlyUserId) {
                notifyUser(connection, elderlyUserId, "Hoàn thành cuộc gọi video #" + id, msg, "VIDEO_CALL");
            }
            return null;
        });
    }

    public void markMissed(Account staff, int id, String reason) throws SQLException {
        if (!staff.isVideoCallStaff()) {
            throw new SecurityException();
        }
        transaction(connection -> {
            var call = lockCall(connection, id);
            requireState((String) call.get("status"), "SCHEDULED", "Chỉ đánh dấu bỏ lỡ đối với lịch gọi đang ở trạng thái Đã lên lịch.");
            LocalDateTime now = now();
            String detail = reason == null ? "Quá giờ hẹn nhưng cuộc gọi không được thực hiện." : reason;
            String updatedNote = appendNote((String) call.get("reviewNote"), now,
                    "Nhân viên ghi nhận bỏ lỡ (" + staff.fullName() + ")", detail);

            update(connection, """
                    UPDATE dbo.FamilyAppointments
                    SET Status = 'MISSED', StaffID = ?, ReviewedBy = ?, ReviewedAt = ?, ReviewNote = ?
                    WHERE AppointmentID = ?
                    """, staff.id(), staff.id(), now, updatedNote, id);

            String msg = "Lịch gọi video #" + id + " với cư dân " + call.get("elderly")
                    + " được ghi nhận bỏ lỡ (MISSED). Ghi chú: " + detail;
            notifyUser(connection, (Integer) call.get("familyId"), "Bỏ lỡ cuộc gọi video #" + id, msg, "VIDEO_CALL");
            if (call.get("elderlyUserId") instanceof Integer elderlyUserId) {
                notifyUser(connection, elderlyUserId, "Bỏ lỡ cuộc gọi video #" + id, msg, "VIDEO_CALL");
            }
            return null;
        });
    }

    public void cancelCall(Account actor, int id, String reason) throws SQLException {
        transaction(connection -> {
            var call = lockCall(connection, id);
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

            update(connection, """
                    UPDATE dbo.FamilyAppointments
                    SET Status = 'CANCELLED', ReviewedAt = ?, ReviewNote = ?
                    WHERE AppointmentID = ?
                    """, now, updatedNote, id);

            String msg = "Lịch gọi video #" + id + " với cư dân " + call.get("elderly")
                    + " đã bị hủy bởi " + actor.fullName() + ". Lý do: " + detail;
            if (actor.role() == Role.FAMILY) {
                if (call.get("staffId") instanceof Integer staffId) {
                    notifyUser(connection, staffId, "Gia đình đã hủy lịch gọi video #" + id, msg, "VIDEO_CALL");
                } else {
                    notifyAllVideoCallStaff(connection, "Gia đình đã hủy lịch gọi video #" + id, msg, "VIDEO_CALL");
                }
            } else {
                notifyUser(connection, (Integer) call.get("familyId"), "Lịch gọi video #" + id + " đã bị hủy", msg, "VIDEO_CALL");
            }
            if ("SCHEDULED".equals(status) && call.get("elderlyUserId") instanceof Integer elderlyUserId) {
                notifyUser(connection, elderlyUserId, "Lịch gọi video #" + id + " đã bị hủy", msg, "VIDEO_CALL");
            }
            return null;
        });
    }

    private void validateAvailability(Connection connection, int elderlyId, int currentAppointmentId,
                                      LocalDateTime start, int durationMinutes) throws SQLException {
        if (durationMinutes < 10 || durationMinutes > 120) {
            throw new IllegalArgumentException("Thời lượng cuộc gọi phải từ 10 đến 120 phút.");
        }
        LocalDateTime now = now().withSecond(0).withNano(0);
        if (start.isBefore(now)) {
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

        // Lock resident row to serialize concurrent scheduling checks.
        if (one(connection, """
                SELECT ElderlyID FROM dbo.ElderlyProfiles WITH (UPDLOCK, HOLDLOCK)
                WHERE ElderlyID = ? AND Status = 'ACTIVE'
                """, elderlyId).isEmpty()) {
            throw new IllegalStateException("Hồ sơ cư dân không còn ở trạng thái đang lưu trú.");
        }

        LocalDate callDate = start.toLocalDate();
        if (one(connection, """
                SELECT TOP (1) ResidencyID FROM dbo.ResidencyRecords
                WHERE ElderlyID = ? AND Status = 'ACTIVE'
                  AND CONVERT(date, StartDate) <= ? AND PlannedEndDate >= ?
                """, elderlyId, callDate, callDate).isEmpty()) {
            throw new IllegalStateException("Thời điểm gọi video không nằm trong kỳ lưu trú đang hoạt động của cư dân.");
        }

        // Check overlapping FamilyAppointments (VISIT or VIDEO_CALL).
        var existingAppointments = rows(connection, """
                SELECT AppointmentID AS id, AppointmentType AS type, ScheduledAt AS scheduled,
                       ISNULL(DurationMinutes, 30) AS duration
                FROM dbo.FamilyAppointments
                WHERE ElderlyID = ? AND AppointmentID <> ?
                  AND Status IN ('PENDING', 'SCHEDULED', 'IN_PROGRESS')
                  AND ScheduledAt IS NOT NULL
                """, elderlyId, currentAppointmentId);
        for (var other : existingAppointments) {
            LocalDateTime otherStart = dateTimeValue(other.get("scheduled"));
            int otherDuration = other.get("duration") instanceof Integer d && d > 0 ? d : 30;
            LocalDateTime otherEnd = otherStart.plusMinutes(otherDuration);
            if (otherStart.isBefore(end) && start.isBefore(otherEnd)) {
                String kind = "VISIT".equals(other.get("type")) ? "lịch thăm nom" : "lịch gọi video";
                throw new IllegalStateException("Khung giờ bị trùng với " + kind + " #" + other.get("id")
                        + " (" + DISPLAY_TIME.format(otherStart) + ").");
            }
        }

        // BR55: Check conflicts with CareTasks.
        var careConflict = one(connection, """
                SELECT TOP (1) t.TaskName AS title, t.ScheduledTime AS scheduled
                FROM dbo.CareTasks t
                JOIN dbo.CarePlans p ON p.CarePlanID = t.CarePlanID
                WHERE p.ElderlyID = ? AND p.Status IN ('CONFIRMED', 'ACTIVE')
                  AND t.Status NOT IN ('CANCELLED', 'COMPLETED')
                  AND t.ScheduledTime >= ? AND t.ScheduledTime < ?
                ORDER BY t.ScheduledTime
                """, elderlyId, start, end);
        if (!careConflict.isEmpty()) {
            throw new IllegalStateException("Khung giờ trùng với công việc chăm sóc \"" + careConflict.get("title")
                    + "\" lúc " + DISPLAY_TIME.format(dateTimeValue(careConflict.get("scheduled"))) + ".");
        }

        // Check conflicts with scheduled medical examinations (assume 30-minute exam slot).
        var exams = rows(connection, """
                SELECT ScheduledAt AS scheduled, ExaminationType AS type
                FROM dbo.MedicalRecords
                WHERE ElderlyID = ? AND Status = 'SCHEDULED'
                  AND ScheduledAt >= ? AND ScheduledAt < ?
                """, elderlyId, start.minusMinutes(30), end);
        for (var exam : exams) {
            LocalDateTime examStart = dateTimeValue(exam.get("scheduled"));
            LocalDateTime examEnd = examStart.plusMinutes(30);
            if (examStart.isBefore(end) && start.isBefore(examEnd)) {
                throw new IllegalStateException("Khung giờ trùng với lịch khám sức khỏe lúc "
                        + DISPLAY_TIME.format(examStart) + ".");
            }
        }

        // Check conflicts with pending medication schedules.
        var medConflict = one(connection, """
                SELECT TOP (1) pr.MedicineName AS medicine, ms.ScheduledTime AS scheduled
                FROM dbo.MedicationSchedules ms
                JOIN dbo.Prescriptions pr ON pr.PrescriptionID = ms.PrescriptionID
                JOIN dbo.MedicalRecords mr ON mr.MedicalRecordID = pr.MedicalRecordID
                WHERE mr.ElderlyID = ? AND pr.Status = 'ACTIVE' AND ms.Status = 'PENDING'
                  AND ms.ScheduledTime >= ? AND ms.ScheduledTime < ?
                ORDER BY ms.ScheduledTime
                """, elderlyId, start, end);
        if (!medConflict.isEmpty()) {
            throw new IllegalStateException("Khung giờ trùng với lịch dùng thuốc (" + medConflict.get("medicine")
                    + ") lúc " + DISPLAY_TIME.format(dateTimeValue(medConflict.get("scheduled"))) + ".");
        }
    }

    private void sendReminders(Connection connection, Map<String, Object> call,
                               LocalDateTime scheduledAt, int duration, String heading) throws SQLException {
        int id = (Integer) call.get("id");
        String when = scheduledAt == null ? "theo lịch đã xác nhận" : DISPLAY_TIME.format(scheduledAt);
        String familyMsg = heading + " Lịch gọi video #" + id + " với cư dân " + call.get("elderly")
                + " vào lúc " + when + " (" + duration + " phút).";
        notifyUser(connection, (Integer) call.get("familyId"), "Nhắc nhở lịch gọi video #" + id, familyMsg, "VIDEO_CALL_REMINDER");

        String staffMsg = heading + " Chuẩn bị thiết bị và hỗ trợ cư dân " + call.get("elderly")
                + (call.get("location") != null ? " (" + call.get("location") + ")" : "")
                + " gọi video #" + id + " với " + call.get("family") + " vào lúc " + when + ".";
        if (call.get("staffId") instanceof Integer staffId) {
            notifyUser(connection, staffId, "Nhắc nhở chuẩn bị gọi video #" + id, staffMsg, "VIDEO_CALL_REMINDER");
        } else {
            notifyAllVideoCallStaff(connection, "Nhắc nhở chuẩn bị gọi video #" + id, staffMsg, "VIDEO_CALL_REMINDER");
        }

        if (call.get("elderlyUserId") instanceof Integer elderlyUserId) {
            String elderlyMsg = heading + " Bạn có lịch gọi video #" + id + " với người thân "
                    + call.get("family") + " vào lúc " + when + ". Nhân viên trung tâm sẽ hỗ trợ chuẩn bị thiết bị.";
            notifyUser(connection, elderlyUserId, "Nhắc nhở lịch gọi video #" + id, elderlyMsg, "VIDEO_CALL_REMINDER");
        }
    }

    private Map<String, Object> findAccessible(Connection connection, Account account, int id) throws SQLException {
        var call = required(one(connection, CALL_SELECT + " AND a.AppointmentID = ?", id));
        verifyParticipant(account, call);
        return call;
    }

    private Map<String, Object> lockCall(Connection connection, int id) throws SQLException {
        var call = required(one(connection, """
                SELECT a.AppointmentID AS id, a.FamilyUserID AS familyId, a.ElderlyID AS elderlyId,
                       a.StaffID AS staffId, a.ScheduledAt AS scheduledAt, a.DurationMinutes AS duration,
                       a.ConfirmedAt AS confirmedAt, a.SessionCode AS sessionCode, a.StartedAt AS startedAt,
                       a.EndedAt AS endedAt, a.Status AS status, a.ElderlyConsent AS elderlyConsent,
                       a.ReviewNote AS reviewNote,
                       e.FullName AS elderly, e.UserID AS elderlyUserId, uf.FullName AS family,
                       loc.location AS location
                FROM dbo.FamilyAppointments a WITH (UPDLOCK, HOLDLOCK)
                JOIN dbo.ElderlyProfiles e ON e.ElderlyID = a.ElderlyID
                JOIN dbo.Users uf ON uf.UserID = a.FamilyUserID
                OUTER APPLY (
                    SELECT TOP (1)
                           CONCAT(l.BuildingName, N' · Tầng ', l.FloorNumber, N' · Phòng ', rm.RoomNumber, N' · Giường ', b.BedNumber) AS location
                    FROM dbo.ResidencyRecords rr
                    JOIN dbo.Beds b ON b.BedID = rr.BedID
                    JOIN dbo.Rooms rm ON rm.RoomID = b.RoomID
                    JOIN dbo.FacilityLocations l ON l.FloorID = rm.FloorID
                    WHERE rr.ElderlyID = a.ElderlyID
                    ORDER BY CASE WHEN rr.Status = 'ACTIVE' THEN 0 ELSE 1 END, rr.ResidencyID DESC
                ) loc
                WHERE a.AppointmentID = ? AND a.AppointmentType = 'VIDEO_CALL'
                """, id));
        return call;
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
            stageLabel = STATUS_LABELS.getOrDefault(status, status);
        }
        call.put("stage", stage);
        call.put("stageLabel", stageLabel);
        call.put("statusLabel", STATUS_LABELS.getOrDefault(status, status));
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

    private static String videoCallHours(Connection connection) throws SQLException {
        var row = one(connection, "SELECT SettingValue AS value FROM dbo.CenterSettings WHERE SettingKey = 'VideoCallHours'");
        if (row.get("value") instanceof String value && !value.isBlank()) {
            return value.trim();
        }
        return DEFAULT_HOURS;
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

    private static void notifyUser(Connection connection, int userId, String title, String content, String type)
            throws SQLException {
        update(connection, """
                INSERT INTO dbo.Notifications (UserID, Title, Content, NotificationType, CreatedAt)
                VALUES (?, ?, ?, ?, ?)
                """, userId, title, content, type, now());
    }

    private static void notifyAllVideoCallStaff(Connection connection, String title, String content, String type)
            throws SQLException {
        update(connection, """
                INSERT INTO dbo.Notifications (UserID, Title, Content, NotificationType, CreatedAt)
                SELECT u.UserID, ?, ?, ?, ?
                FROM dbo.Users u
                JOIN dbo.Roles r ON r.RoleID = u.RoleID
                WHERE r.RoleName = 'Staff' AND u.Status = 'ACTIVE'
                  AND (u.Position IS NULL OR u.Position <> 'Cashier')
                """, title, content, type, now());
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

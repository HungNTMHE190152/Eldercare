package com.eldercare.repository;

import com.eldercare.dto.CarePlanDraft;
import com.eldercare.dto.CareTaskAssignment;

import com.eldercare.model.Account;
import com.eldercare.model.Role;
import com.eldercare.constants.CenterTime;

import com.eldercare.utils.Database;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

import static com.eldercare.utils.Jdbc.insert;
import static com.eldercare.utils.Jdbc.one;
import static com.eldercare.utils.Jdbc.rows;
import static com.eldercare.utils.Jdbc.transaction;
import static com.eldercare.utils.Jdbc.update;

public final class CareStore {
    public static final Map<String, String> LABELS = Map.of(
            "DRAFT", "Bản nháp", "WAITING_FEEDBACK", "Chờ gia đình phản hồi",
            "REVISION_REQUIRED", "Gia đình đã góp ý", "FAMILY_ACCEPTED", "Gia đình không có thêm góp ý",
            "CONFIRMED", "Đã xác nhận · chờ phân công", "ACTIVE", "Đang thực hiện", "SUPERSEDED", "Phiên bản trước");
    private static final String PLAN = """
            SELECT p.CarePlanID AS id, p.ElderlyID AS resident, p.PlanName AS title, p.Description AS description,
                   p.StartDate AS starts, p.EndDate AS ends, p.Status AS status, p.FamilyFeedback AS feedback,
                   p.PreviousPlanID AS previousId, p.ConfirmedAt AS confirmedAt, e.FullName AS elderly
            FROM dbo.CarePlans p JOIN dbo.ElderlyProfiles e ON e.ElderlyID = p.ElderlyID
            """;
    private static final String FAMILY = """
            EXISTS (SELECT 1 FROM dbo.FamilyRelationships f WHERE f.ElderlyID = p.ElderlyID
                    AND f.FamilyUserID = ? AND f.VerificationStatus = 'VERIFIED')
            """;
    private static final String TASKS = """
            SELECT t.TaskName AS title, t.TaskType AS type, t.Description AS description, t.ScheduledTime AS scheduled,
                   t.Status AS status, e.FullName AS elderly, u.FullName AS staff, s.ShiftName AS shift,
                   CONCAT(l.BuildingName, N' · Tầng ', l.FloorNumber) AS location
            FROM dbo.CareTasks t JOIN dbo.CarePlans p ON p.CarePlanID = t.CarePlanID
            JOIN dbo.ElderlyProfiles e ON e.ElderlyID = p.ElderlyID
            JOIN dbo.ShiftAssignments s ON s.AssignmentID = t.AssignmentID
            JOIN dbo.Users u ON u.UserID = t.AssignedEmployeeID
            LEFT JOIN dbo.FacilityLocations l ON l.FloorID = s.FloorID
            """;

    public Map<String, Object> list(Account account) throws SQLException {
        try (var connection = Database.connect()) {
            return switch (account.role()) {
                case MANAGER -> Map.of(
                        "plans", rows(connection, PLAN + " ORDER BY p.CarePlanID DESC"),
                        "residents", rows(connection, """
                                SELECT DISTINCT e.ElderlyID AS id, e.FullName AS name
                                FROM dbo.ElderlyProfiles e JOIN dbo.ResidencyRecords r ON r.ElderlyID = e.ElderlyID
                                WHERE e.Status = 'ACTIVE' AND r.Status = 'ACTIVE' ORDER BY e.FullName
                                """));
                case FAMILY -> Map.of("plans", rows(connection, PLAN + " WHERE p.Status <> 'DRAFT' AND " + FAMILY
                        + " ORDER BY p.CarePlanID DESC", account.id()));
                case DOCTOR -> Map.of("exams", rows(connection, """
                        SELECT m.MedicalRecordID AS id, m.ScheduledAt AS scheduled, m.Status AS status, e.FullName AS elderly
                        FROM dbo.MedicalRecords m JOIN dbo.ElderlyProfiles e ON e.ElderlyID = m.ElderlyID
                        WHERE e.Status = 'ACTIVE' AND (m.DoctorID = ? OR (m.DoctorID IS NULL AND m.Status = 'SCHEDULED'))
                        AND m.Status IN ('SCHEDULED','COMPLETED') ORDER BY m.ScheduledAt DESC
                        """, account.id()));
                case STAFF -> Map.of("tasks", rows(connection, TASKS + """
                        WHERE t.AssignedEmployeeID = ? AND s.EmployeeID = ? AND s.Status <> 'CANCELLED'
                        AND t.Status <> 'CANCELLED' AND p.Status = 'ACTIVE' ORDER BY t.ScheduledTime
                        """, account.id(), account.id()));
                default -> throw new SecurityException();
            };
        }
    }

    public Map<String, Object> plan(Account account, int id) throws SQLException {
        try (var connection = Database.connect()) {
            if (account.role() == Role.MANAGER) {
                var plan = required(one(connection, PLAN + " WHERE p.CarePlanID = ?", id));
                var data = resident(connection, (Integer) plan.get("resident"));
                data.put("plan", plan);
                data.put("tasks", rows(connection, TASKS + " WHERE t.CarePlanID = ? ORDER BY t.ScheduledTime", id));
                data.put("employees", rows(connection, """
                        SELECT u.UserID AS id, u.FullName AS name, u.Position AS position FROM dbo.Users u
                        JOIN dbo.Roles r ON r.RoleID=u.RoleID WHERE r.RoleName='Staff'
                        AND u.Status='ACTIVE' AND u.Position IN ('Caregiver','Nurse') ORDER BY u.FullName
                        """));
                return data;
            }
            if (account.role() == Role.FAMILY) {
                return Map.of("plan", required(one(connection, PLAN + " WHERE p.CarePlanID = ? AND p.Status <> 'DRAFT' AND "
                        + FAMILY, id, account.id())));
            }
            throw new SecurityException();
        }
    }

    public Map<String, Object> resident(int id) throws SQLException {
        try (var connection = Database.connect()) {
            return resident(connection, id);
        }
    }

    private Map<String, Object> resident(Connection connection, int id) throws SQLException {
        var resident = required(one(connection, """
                SELECT TOP (1) e.ElderlyID AS id,e.FullName AS name,e.MedicalHistory AS history,e.Allergies AS allergies,
                       a.CareRequirements AS needs, r.RequestID AS admission, r.StartDate AS residentSince,
                       r.PlannedEndDate AS stayEnds, l.BuildingName AS building,l.FloorNumber AS floor
                FROM dbo.ElderlyProfiles e JOIN dbo.ResidencyRecords r ON r.ElderlyID=e.ElderlyID
                JOIN dbo.AdmissionRequests a ON a.RequestID=r.RequestID JOIN dbo.Beds b ON b.BedID=r.BedID
                JOIN dbo.Rooms rm ON rm.RoomID=b.RoomID JOIN dbo.FacilityLocations l ON l.FloorID=rm.FloorID
                WHERE e.ElderlyID=? ORDER BY CASE WHEN r.Status='ACTIVE' THEN 0 ELSE 1 END, r.ResidencyID DESC
                """, id));
        return new java.util.LinkedHashMap<>(Map.of("resident", resident, "health", health(connection, id),
                "recommendation", one(connection, """
                        SELECT TOP (1) m.CareRecommendation AS recommendation, m.ExaminationDate AS examined,
                               m.Diagnosis AS findings, u.FullName AS doctor FROM dbo.MedicalRecords m
                        LEFT JOIN dbo.Users u ON u.UserID=m.DoctorID
                        WHERE m.ElderlyID=? AND m.Status='COMPLETED' AND m.CareRecommendation IS NOT NULL
                        ORDER BY m.ExaminationDate DESC,m.MedicalRecordID DESC
                        """, id), "services", rows(connection, """
                        SELECT s.ServiceName AS label FROM dbo.RequestServices rs
                        JOIN dbo.Services s ON s.ServiceID=rs.ServiceID WHERE rs.RequestID=? ORDER BY s.ServiceName
                        """, resident.get("admission"))));
    }

    public Map<String, Object> exam(Account doctor, int id) throws SQLException {
        try (var connection = Database.connect()) {
            var exam = required(one(connection, """
                    SELECT m.MedicalRecordID AS id,m.ElderlyID AS resident,m.ScheduledAt AS scheduled,m.Status AS status,
                           m.Diagnosis AS findings,m.CareRecommendation AS recommendation,e.FullName AS elderly
                    FROM dbo.MedicalRecords m JOIN dbo.ElderlyProfiles e ON e.ElderlyID=m.ElderlyID
                    WHERE m.MedicalRecordID=? AND e.Status='ACTIVE'
                    AND (m.DoctorID=? OR (m.DoctorID IS NULL AND m.Status='SCHEDULED'))
                    """, id, doctor.id()));
            return Map.of("exam", exam, "health", health(connection, (Integer) exam.get("resident")));
        }
    }

    private static List<Map<String, Object>> health(Connection connection, int resident) throws SQLException {
        return rows(connection, """
                SELECT TOP (10) MeasuredAt AS measured, HeartRate AS heart, SystolicBP AS systolic,
                       DiastolicBP AS diastolic, SpO2 AS spo, Temperature AS temperature
                FROM dbo.HealthRecords WHERE ElderlyID=? ORDER BY MeasuredAt DESC
                """, resident);
    }

    public void recommend(Account doctor, int exam, String findings, String recommendation) throws SQLException {
        try (var connection = Database.connect()) {
            check(update(connection, """
                    UPDATE m SET DoctorID=?, ExaminationDate=GETDATE(), Diagnosis=?, CareRecommendation=?, Status='COMPLETED'
                    FROM dbo.MedicalRecords m JOIN dbo.ElderlyProfiles e ON e.ElderlyID=m.ElderlyID
                    WHERE m.MedicalRecordID=? AND m.Status='SCHEDULED' AND e.Status='ACTIVE'
                      AND (m.DoctorID IS NULL OR m.DoctorID=?)
                    """, doctor.id(), findings, recommendation, exam, doctor.id()),
                    "Lịch khám đã hoàn tất hoặc được bác sĩ khác phụ trách.");
        }
    }


    public int create(Account manager, int resident, CarePlanDraft draft) throws SQLException {
        return transaction(connection -> {
            required(one(connection, """
                    SELECT ElderlyID FROM dbo.ElderlyProfiles WITH (UPDLOCK,HOLDLOCK) WHERE ElderlyID=? AND Status='ACTIVE'
                    """, resident));
            if (one(connection, """
                    SELECT TOP (1) ResidencyID FROM dbo.ResidencyRecords
                    WHERE ElderlyID=? AND Status='ACTIVE' AND CONVERT(date,StartDate)<=? AND PlannedEndDate>=?
                    """, resident, draft.starts(), draft.ends()).isEmpty()) {
                throw new IllegalStateException("Thời gian kế hoạch phải nằm trong kỳ lưu trú đang hoạt động.");
            }
            if (one(connection, """
                    SELECT TOP (1) MedicalRecordID FROM dbo.MedicalRecords
                    WHERE ElderlyID=? AND Status='COMPLETED' AND CareRecommendation IS NOT NULL
                    """, resident).isEmpty()) {
                throw new IllegalStateException("Cần khuyến nghị của bác sĩ trước khi lập kế hoạch.");
            }
            if (!one(connection, """
                    SELECT TOP (1) CarePlanID FROM dbo.CarePlans WHERE ElderlyID=? AND Status IN
                    ('DRAFT','WAITING_FEEDBACK','REVISION_REQUIRED','FAMILY_ACCEPTED','CONFIRMED','ACTIVE')
                    AND StartDate<=? AND (EndDate IS NULL OR EndDate>=?)
                    """, resident, draft.ends(), draft.starts()).isEmpty()) {
                throw new IllegalStateException("Đã có kế hoạch chăm sóc trùng thời gian cho cư dân này.");
            }
            return newPlan(connection, manager.id(), resident, null, draft, "DRAFT");
        });
    }

    private static int newPlan(Connection c, int manager, int resident, Integer previous, CarePlanDraft draft, String status)
            throws SQLException {
        return insert(c, """
                INSERT INTO dbo.CarePlans (ElderlyID, CreatedBy, PlanName, Description, StartDate, EndDate, PreviousPlanID, Status)
                OUTPUT inserted.CarePlanID VALUES (?,?,?,?,?,?,?,?)
                """, resident, manager, draft.title(), draft.description(), draft.starts(), draft.ends(), previous, status);
    }

    public int transition(Account actor, int id, String action, String feedback, CarePlanDraft draft) throws SQLException {
        return transaction(connection -> {
            var plan = lockPlan(connection, id);
            String state = (String) plan.get("status");
            int resident = (Integer) plan.get("resident");
            if (actor.role() == Role.FAMILY) {
                required(one(connection, PLAN + " WHERE p.CarePlanID=? AND p.Status<>'DRAFT' AND " + FAMILY, id, actor.id()));
                requireState(state, "WAITING_FEEDBACK");
                boolean additional = "feedback".equals(action);
                if (!additional && !"accept".equals(action)) {
                    throw new SecurityException();
                }
                update(connection, """
                        UPDATE dbo.CarePlans SET Status=?, HasAdditionalFeedback=?, FamilyFeedback=?, FeedbackBy=?,
                               FeedbackAt=SYSDATETIME() WHERE CarePlanID=?
                        """, additional ? "REVISION_REQUIRED" : "FAMILY_ACCEPTED", additional, feedback, actor.id(), id);
            } else if (actor.role() == Role.MANAGER) {
                switch (action) {
                    case "send" -> {
                        requireState(state, "DRAFT");
                        notifyFamily(connection, resident, id);
                        update(connection, "UPDATE dbo.CarePlans SET Status='WAITING_FEEDBACK' WHERE CarePlanID=?", id);
                    }
                    case "revise" -> {
                        requireState(state, "REVISION_REQUIRED");
                        update(connection, "UPDATE dbo.CarePlans SET Status='SUPERSEDED' WHERE CarePlanID=?", id);
                        int revised = newPlan(connection, actor.id(), resident, id, new CarePlanDraft(draft.title(), draft.description(),
                                dateValue(plan.get("starts")), dateValue(plan.get("ends"))), "WAITING_FEEDBACK");
                        notifyFamily(connection, resident, revised);
                        return revised;
                    }
                    case "confirm" -> {
                        requireState(state, "FAMILY_ACCEPTED");
                        update(connection, """
                                UPDATE dbo.CarePlans SET Status='CONFIRMED', ConfirmedBy=?, ConfirmedAt=SYSDATETIME()
                                WHERE CarePlanID=?
                                """, actor.id(), id);
                    }
                    default -> throw new SecurityException();
                }
            } else {
                throw new SecurityException();
            }
            return id;
        });
    }

    private static void notifyFamily(Connection c, int resident, int plan) throws SQLException {
        check(update(c, """
                INSERT INTO dbo.Notifications (UserID,Title,Content,NotificationType)
                SELECT u.UserID,N'Kế hoạch chăm sóc cần phản hồi',?, 'CARE_PLAN'
                FROM dbo.FamilyRelationships f JOIN dbo.Users u ON u.UserID=f.FamilyUserID
                WHERE f.ElderlyID=? AND f.VerificationStatus='VERIFIED' AND u.Status='ACTIVE'
                """, "Vui lòng xem kế hoạch chăm sóc #" + plan + " trong khu vực của bạn.", resident) > 0 ? 1 : 0,
                "Chưa có tài khoản người thân đang hoạt động và đã xác minh.");
    }


    public void assign(Account manager, int id, CareTaskAssignment task) throws SQLException {
        transaction(c -> {
            var plan = lockPlan(c, id);
            if (!List.of("CONFIRMED", "ACTIVE").contains(plan.get("status"))) {
                throw new IllegalStateException("Cần xác nhận kế hoạch trước khi phân công.");
            }
            LocalDate day = task.at().toLocalDate();
            if (day.isBefore(dateValue(plan.get("starts")))
                    || plan.get("ends") != null && day.isAfter(dateValue(plan.get("ends")))
                    || task.at().isBefore(LocalDateTime.now(CenterTime.ZONE).withSecond(0).withNano(0))) {
                throw new IllegalArgumentException("Thời điểm thực hiện phải nằm trong kế hoạch và chưa qua.");
            }
            var resident = one(c, """
                    SELECT TOP (1) r.FloorID AS floor FROM dbo.ResidencyRecords rr
                    JOIN dbo.Beds b ON b.BedID=rr.BedID JOIN dbo.Rooms r ON r.RoomID=b.RoomID
                    WHERE rr.ElderlyID=? AND rr.Status='ACTIVE' AND CONVERT(date,rr.StartDate)<=? AND rr.PlannedEndDate>=?
                    ORDER BY rr.ResidencyID DESC
                    """, plan.get("resident"), day, day);
            if (resident.isEmpty()) {
                throw new IllegalStateException("Cư dân không có lịch lưu trú đang hoạt động vào ngày này.");
            }
            String position = "NURSING".equals(task.type()) ? "Nurse" : "Caregiver";
            if (one(c, """
                    SELECT u.UserID FROM dbo.Users u WITH (UPDLOCK,HOLDLOCK) JOIN dbo.Roles r ON r.RoleID=u.RoleID
                    WHERE u.UserID=? AND r.RoleName='Staff' AND u.Status='ACTIVE' AND u.Position=?
                    """, task.employee(), position).isEmpty()) {
                throw new IllegalStateException("Nhân viên không khả dụng hoặc không đúng chức vụ cho loại công việc.");
            }
            int shift = assignShift(c, manager.id(), task, (Integer) resident.get("floor"));
            if (!one(c, """
                    SELECT TOP (1) TaskID FROM dbo.CareTasks WHERE AssignedEmployeeID=? AND ScheduledTime=? AND Status<>'CANCELLED'
                    """, task.employee(), task.at()).isEmpty()) {
                throw new IllegalStateException("Nhân viên đã có công việc vào cùng thời điểm.");
            }
            update(c, """
                    INSERT INTO dbo.CareTasks (CarePlanID, AssignedEmployeeID, TaskName, TaskType, Description, ScheduledTime, AssignmentID)
                    VALUES (?,?,?,?,?,?,?)
                    """, id, task.employee(), task.title(), task.type(), task.description(), task.at(), shift);
            update(c, "UPDATE dbo.CarePlans SET Status='ACTIVE' WHERE CarePlanID=?", id);
            update(c, """
                    INSERT INTO dbo.Notifications (UserID,Title,Content,NotificationType) VALUES (?,N'Công việc chăm sóc mới',?,'CARE_TASK')
                    """, task.employee(), task.title());
            return null;
        });
    }

    private static int assignShift(Connection c, int manager, CareTaskAssignment task, int floor) throws SQLException {
        LocalTime starts = switch (task.shift()) {
            case "Morning" -> LocalTime.of(6, 0);
            case "Afternoon" -> LocalTime.of(14, 0);
            case "Night" -> LocalTime.of(22, 0);
            default -> throw new IllegalArgumentException("Ca làm việc không hợp lệ.");
        };
        LocalTime ends = starts.plusHours(8);
        LocalDate workDate = task.at().toLocalDate();
        if ("Night".equals(task.shift()) && task.at().toLocalTime().isBefore(ends)) {
            workDate = workDate.minusDays(1);
        }
        LocalDateTime from = workDate.atTime(starts);
        LocalDateTime until = from.plusHours(8);
        if (task.at().isBefore(from) || !task.at().isBefore(until)) {
            throw new IllegalArgumentException("Giờ thực hiện không nằm trong ca đã chọn.");
        }
        var shifts = rows(c, """
                SELECT AssignmentID AS id, WorkDate AS day, StartTime AS starts, EndTime AS ends, FloorID AS floor,
                       ShiftName AS name, Status AS status FROM dbo.ShiftAssignments
                WHERE EmployeeID=? AND WorkDate BETWEEN ? AND ?
                """, task.employee(), workDate.minusDays(1), workDate.plusDays(1));
        Integer existing = null;
        for (var shift : shifts) {
            LocalDate day = dateValue(shift.get("day"));
            LocalTime start = LocalTime.parse(shift.get("starts").toString());
            LocalTime end = LocalTime.parse(shift.get("ends").toString());
            LocalDateTime a = day.atTime(start);
            LocalDateTime b = (end.isAfter(start) ? day : day.plusDays(1)).atTime(end);
            boolean sameKey = workDate.equals(day) && task.shift().equals(shift.get("name"));
            if (sameKey && "SCHEDULED".equals(shift.get("status")) && a.equals(from) && b.equals(until)
                    && Integer.valueOf(floor).equals(shift.get("floor"))) {
                existing = (Integer) shift.get("id");
            } else if (sameKey || !"CANCELLED".equals(shift.get("status")) && a.isBefore(until) && from.isBefore(b)) {
                throw new IllegalStateException("Ca làm việc bị trùng hoặc khác khu vực đã phân công.");
            }
        }
        if (existing != null) {
            return existing;
        }
        return insert(c, """
                INSERT INTO dbo.ShiftAssignments (EmployeeID,ShiftName,StartTime,EndTime,FloorID,AssignedBy,WorkDate)
                OUTPUT inserted.AssignmentID VALUES (?,?,?,?,?,?,?)
                """, task.employee(), task.shift(), starts, ends, floor, manager, workDate);
    }

    private static Map<String, Object> lockPlan(Connection c, int id) throws SQLException {
        return required(one(c, """
                SELECT ElderlyID AS resident,Status AS status,StartDate AS starts,EndDate AS ends
                FROM dbo.CarePlans WITH (UPDLOCK,HOLDLOCK) WHERE CarePlanID=?
                """, id));
    }

    private static LocalDate dateValue(Object date) { return date == null ? null : LocalDate.parse(date.toString()); }

    private static void requireState(String actual, String expected) {
        if (!expected.equals(actual)) {
            throw new IllegalStateException("Kế hoạch đã thay đổi hoặc chưa đến bước này.");
        }
    }

    private static void check(int count, String message) {
        if (count != 1) {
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

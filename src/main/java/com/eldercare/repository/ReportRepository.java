package com.eldercare.repository;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.eldercare.utils.Jdbc.one;
import static com.eldercare.utils.Jdbc.rows;
import static com.eldercare.utils.Jdbc.update;

/**
 * Aggregate SQL queries for Section 4.14 (Report Management for Manager) across the 29-table schema.
 * Read-only reporting queries plus payment-reminder notification insertion; zero schema changes required.
 */
public final class ReportRepository {

    // -------------------------------------------------------------------------
    // Screen 1: Financial, Cost & Debt Report (/reports/finance)
    // -------------------------------------------------------------------------

    public Map<String, Object> financeSummary(Connection connection, LocalDate fromDate, LocalDate toDateExcl)
            throws SQLException {
        return one(connection, """
                SELECT COUNT(*) AS invoiceCount,
                       COALESCE(SUM(TotalAmount), 0) AS totalBilled,
                       COALESCE(SUM(RoomFee), 0) AS roomFeeTotal,
                       COALESCE(SUM(CareFee), 0) AS careFeeTotal,
                       COALESCE(SUM(AdditionalFee), 0) AS additionalFeeTotal,
                       COALESCE(SUM(Discount), 0) AS discountTotal,
                       COALESCE(SUM(CASE WHEN Status = 'PAID' THEN 1 ELSE 0 END), 0) AS paidCount,
                       COALESCE(SUM(CASE WHEN Status = 'PAID' THEN TotalAmount ELSE 0 END), 0) AS paidInvoiceAmount,
                       COALESCE(SUM(CASE WHEN Status NOT IN ('PAID', 'CANCELLED') THEN 1 ELSE 0 END), 0) AS unpaidCount,
                       COALESCE(SUM(CASE WHEN Status NOT IN ('PAID', 'CANCELLED') THEN TotalAmount ELSE 0 END), 0) AS unpaidAmount,
                       COALESCE(SUM(CASE WHEN Status NOT IN ('PAID', 'CANCELLED')
                                          AND (Status = 'OVERDUE' OR DueDate < CONVERT(date, GETDATE())) THEN 1 ELSE 0 END), 0) AS overdueCount,
                       COALESCE(SUM(CASE WHEN Status NOT IN ('PAID', 'CANCELLED')
                                          AND (Status = 'OVERDUE' OR DueDate < CONVERT(date, GETDATE())) THEN TotalAmount ELSE 0 END), 0) AS overdueAmount
                FROM dbo.Invoices
                WHERE BillingMonth >= ? AND BillingMonth < ?
                """, fromDate, toDateExcl);
    }

    public Map<String, Object> paymentSummary(Connection connection, LocalDate fromDate, LocalDate toDateExcl)
            throws SQLException {
        return one(connection, """
                SELECT COUNT(p.PaymentID) AS paymentCount,
                       COALESCE(SUM(CASE WHEN p.Status = 'SUCCESS' THEN p.Amount ELSE 0 END), 0) AS collectedAmount,
                       COALESCE(SUM(CASE WHEN p.Status = 'PENDING' THEN p.Amount ELSE 0 END), 0) AS pendingPaymentAmount,
                       COALESCE(SUM(CASE WHEN p.Status = 'SUCCESS' AND p.PaymentMethod = 'CASH' THEN p.Amount ELSE 0 END), 0) AS cashAmount,
                       COALESCE(SUM(CASE WHEN p.Status = 'SUCCESS' AND p.PaymentMethod = 'BANK_TRANSFER' THEN p.Amount ELSE 0 END), 0) AS transferAmount
                FROM dbo.Payments p
                JOIN dbo.Invoices i ON i.InvoiceID = p.InvoiceID
                WHERE i.BillingMonth >= ? AND i.BillingMonth < ?
                """, fromDate, toDateExcl);
    }

    public List<Map<String, Object>> monthlyFinanceTrend(Connection connection, LocalDate fromDate, LocalDate toDateExcl)
            throws SQLException {
        return rows(connection, """
                SELECT YEAR(i.BillingMonth) AS yr,
                       MONTH(i.BillingMonth) AS mo,
                       CONCAT(YEAR(i.BillingMonth), '-', RIGHT('0' + CAST(MONTH(i.BillingMonth) AS VARCHAR(2)), 2)) AS periodKey,
                       COUNT(*) AS invoiceCount,
                       COALESCE(SUM(i.TotalAmount), 0) AS billed,
                       COALESCE(SUM(ISNULL(paid.paidAmount, 0)), 0) AS collected,
                       COALESCE(SUM(CASE WHEN i.Status NOT IN ('PAID', 'CANCELLED') THEN i.TotalAmount ELSE 0 END), 0) AS unpaid
                FROM dbo.Invoices i
                OUTER APPLY (
                    SELECT SUM(p.Amount) AS paidAmount
                    FROM dbo.Payments p
                    WHERE p.InvoiceID = i.InvoiceID AND p.Status = 'SUCCESS'
                ) paid
                WHERE i.BillingMonth >= ? AND i.BillingMonth < ?
                GROUP BY YEAR(i.BillingMonth), MONTH(i.BillingMonth)
                ORDER BY yr ASC, mo ASC
                """, fromDate, toDateExcl);
    }

    public List<Map<String, Object>> serviceRevenueBreakdown(Connection connection) throws SQLException {
        return rows(connection, """
                SELECT s.ServiceID AS id,
                       s.ServiceName AS name,
                       s.MonthlyPrice AS monthlyPrice,
                       s.IsActive AS active,
                       COUNT(DISTINCT c.ContractID) AS subscriberCount,
                       COALESCE(SUM(CASE WHEN c.ContractID IS NOT NULL THEN COALESCE(rs.AgreedMonthlyPrice, s.MonthlyPrice) ELSE 0 END), 0) AS monthlyRevenue
                FROM dbo.Services s
                LEFT JOIN dbo.RequestServices rs ON rs.ServiceID = s.ServiceID
                LEFT JOIN dbo.Contracts c ON c.RequestID = rs.RequestID AND c.Status IN ('ACTIVE', 'CONFIRMED', 'SIGNED')
                GROUP BY s.ServiceID, s.ServiceName, s.MonthlyPrice, s.IsActive
                ORDER BY monthlyRevenue DESC, subscriberCount DESC, s.ServiceName ASC
                """);
    }

    public List<Map<String, Object>> invoiceRows(Connection connection, LocalDate fromDate, LocalDate toDateExcl,
                                                 String statusFilter, String search) throws SQLException {
        var sql = new StringBuilder("""
                SELECT i.InvoiceID AS id,
                       i.InvoiceCode AS invoiceCode,
                       c.ContractCode AS contractCode,
                       i.BillingMonth AS billingMonth,
                       i.RoomFee AS roomFee,
                       i.CareFee AS careFee,
                       i.AdditionalFee AS additionalFee,
                       i.Discount AS discount,
                       i.TotalAmount AS totalAmount,
                       i.DueDate AS dueDate,
                       i.Status AS status,
                       e.FullName AS elderlyName,
                       uf.UserID AS familyUserId,
                       uf.FullName AS familyName,
                       uf.Phone AS familyPhone,
                       COALESCE(paid.paidAmount, 0) AS paidAmount,
                       paid.lastPaidAt AS lastPaidAt,
                       CASE WHEN i.Status NOT IN ('PAID', 'CANCELLED')
                             AND (i.Status = 'OVERDUE' OR i.DueDate < CONVERT(date, GETDATE())) THEN 1 ELSE 0 END AS isOverdue
                FROM dbo.Invoices i
                JOIN dbo.Contracts c ON c.ContractID = i.ContractID
                JOIN dbo.AdmissionRequests ar ON ar.RequestID = c.RequestID
                JOIN dbo.ElderlyProfiles e ON e.ElderlyID = ar.ElderlyID
                JOIN dbo.Users uf ON uf.UserID = ar.FamilyUserID
                OUTER APPLY (
                    SELECT SUM(p.Amount) AS paidAmount, MAX(p.PaymentDate) AS lastPaidAt
                    FROM dbo.Payments p
                    WHERE p.InvoiceID = i.InvoiceID AND p.Status = 'SUCCESS'
                ) paid
                WHERE i.BillingMonth >= ? AND i.BillingMonth < ?
                """);
        var params = new ArrayList<Object>();
        params.add(fromDate);
        params.add(toDateExcl);

        if ("PAID".equals(statusFilter)) {
            sql.append(" AND i.Status = 'PAID'");
        } else if ("UNPAID".equals(statusFilter)) {
            sql.append(" AND i.Status NOT IN ('PAID', 'CANCELLED')");
        } else if ("OVERDUE".equals(statusFilter)) {
            sql.append(" AND i.Status NOT IN ('PAID', 'CANCELLED') AND (i.Status = 'OVERDUE' OR i.DueDate < CONVERT(date, GETDATE()))");
        }

        if (search != null && !search.isBlank()) {
            String like = "%" + search.trim() + "%";
            sql.append(" AND (i.InvoiceCode LIKE ? OR c.ContractCode LIKE ? OR e.FullName LIKE ? OR uf.FullName LIKE ?)");
            params.add(like);
            params.add(like);
            params.add(like);
            params.add(like);
        }

        sql.append(" ORDER BY i.BillingMonth DESC, i.DueDate ASC, i.InvoiceID DESC");
        return rows(connection, sql.toString(), params.toArray());
    }

    public Map<String, Object> findInvoiceForReminder(Connection connection, int invoiceId) throws SQLException {
        return one(connection, """
                SELECT i.InvoiceID AS id,
                       i.InvoiceCode AS invoiceCode,
                       i.BillingMonth AS billingMonth,
                       i.TotalAmount AS totalAmount,
                       i.DueDate AS dueDate,
                       i.Status AS status,
                       e.FullName AS elderlyName,
                       ar.FamilyUserID AS familyUserId,
                       uf.FullName AS familyName
                FROM dbo.Invoices i
                JOIN dbo.Contracts c ON c.ContractID = i.ContractID
                JOIN dbo.AdmissionRequests ar ON ar.RequestID = c.RequestID
                JOIN dbo.ElderlyProfiles e ON e.ElderlyID = ar.ElderlyID
                JOIN dbo.Users uf ON uf.UserID = ar.FamilyUserID
                WHERE i.InvoiceID = ?
                """, invoiceId);
    }

    public void insertNotification(Connection connection, int userId, String title, String content,
                                   String notificationType, LocalDateTime createdAt) throws SQLException {
        update(connection, """
                INSERT INTO dbo.Notifications (UserID, Title, Content, NotificationType, CreatedAt)
                VALUES (?, ?, ?, ?, ?)
                """, userId, title, content, notificationType, createdAt);
    }

    // -------------------------------------------------------------------------
    // Screen 2: Users, Residents & Staff Performance Report (/reports/users)
    // -------------------------------------------------------------------------

    public Map<String, Object> userSummary(Connection connection, LocalDateTime fromAt, LocalDateTime toAtExcl)
            throws SQLException {
        return one(connection, """
                SELECT COUNT(*) AS totalUsers,
                       COALESCE(SUM(CASE WHEN Status = 'ACTIVE' THEN 1 ELSE 0 END), 0) AS activeUsers,
                       COALESCE(SUM(CASE WHEN Status <> 'ACTIVE' THEN 1 ELSE 0 END), 0) AS inactiveUsers,
                       COALESCE(SUM(CASE WHEN CreatedAt >= ? AND CreatedAt < ? THEN 1 ELSE 0 END), 0) AS newUsersInRange
                FROM dbo.Users
                """, fromAt, toAtExcl);
    }

    public Map<String, Object> residencySummary(Connection connection) throws SQLException {
        return one(connection, """
                SELECT COUNT(*) AS totalElderly,
                       COALESCE(SUM(CASE WHEN Status = 'ACTIVE' THEN 1 ELSE 0 END), 0) AS activeElderly,
                       COALESCE(SUM(CASE WHEN Status = 'PENDING' THEN 1 ELSE 0 END), 0) AS pendingElderly,
                       COALESCE(SUM(CASE WHEN Status = 'DISCHARGED' THEN 1 ELSE 0 END), 0) AS dischargedElderly,
                       (SELECT COUNT(*) FROM dbo.ResidencyRecords WHERE Status = 'ACTIVE') AS activeResidencies,
                       (SELECT COUNT(*) FROM dbo.ResidencyRecords WHERE Status = 'RESERVED') AS reservedResidencies
                FROM dbo.ElderlyProfiles
                """);
    }

    public Map<String, Object> relationshipSummary(Connection connection) throws SQLException {
        return one(connection, """
                SELECT COUNT(*) AS totalRelationships,
                       COALESCE(SUM(CASE WHEN VerificationStatus = 'VERIFIED' THEN 1 ELSE 0 END), 0) AS verifiedCount,
                       COALESCE(SUM(CASE WHEN VerificationStatus = 'PENDING' THEN 1 ELSE 0 END), 0) AS pendingCount,
                       COALESCE(SUM(CASE WHEN VerificationStatus = 'REJECTED' THEN 1 ELSE 0 END), 0) AS rejectedCount
                FROM dbo.FamilyRelationships
                """);
    }

    public Map<String, Object> careAndDiarySummary(Connection connection, LocalDateTime fromAt, LocalDateTime toAtExcl,
                                                   LocalDate fromDate, LocalDate toDateExcl) throws SQLException {
        return one(connection, """
                SELECT (SELECT COUNT(*) FROM dbo.CarePlans) AS totalPlans,
                       (SELECT COUNT(*) FROM dbo.CarePlans WHERE Status IN ('ACTIVE', 'CONFIRMED')) AS activePlans,
                       (SELECT COUNT(*) FROM dbo.CareTasks WHERE ScheduledTime >= ? AND ScheduledTime < ?) AS totalTasks,
                       (SELECT COUNT(*) FROM dbo.CareTasks WHERE ScheduledTime >= ? AND ScheduledTime < ? AND Status = 'COMPLETED') AS completedTasks,
                       (SELECT COUNT(*) FROM dbo.CareTasks WHERE ScheduledTime >= ? AND ScheduledTime < ? AND Status = 'NOT_COMPLETED') AS notCompletedTasks,
                       (SELECT COUNT(*) FROM dbo.DailyResidentDiaries WHERE DiaryDate >= ? AND DiaryDate < ?) AS totalDiaries,
                       (SELECT COUNT(*) FROM dbo.DailyResidentDiaries WHERE DiaryDate >= ? AND DiaryDate < ? AND Status = 'PUBLISHED') AS publishedDiaries,
                       (SELECT COUNT(*) FROM dbo.DailyResidentDiaries WHERE DiaryDate >= ? AND DiaryDate < ? AND Status IN ('DRAFT', 'PENDING_REVIEW')) AS pendingDiaries
                """, fromAt, toAtExcl, fromAt, toAtExcl, fromAt, toAtExcl,
                fromDate, toDateExcl, fromDate, toDateExcl, fromDate, toDateExcl);
    }

    public List<Map<String, Object>> usersByRole(Connection connection) throws SQLException {
        return rows(connection, """
                SELECT r.RoleName AS roleName,
                       COUNT(u.UserID) AS totalCount,
                       COALESCE(SUM(CASE WHEN u.Status = 'ACTIVE' THEN 1 ELSE 0 END), 0) AS activeCount
                FROM dbo.Roles r
                LEFT JOIN dbo.Users u ON u.RoleID = r.RoleID
                GROUP BY r.RoleName
                ORDER BY totalCount DESC, r.RoleName ASC
                """);
    }

    public List<Map<String, Object>> staffByPosition(Connection connection) throws SQLException {
        return rows(connection, """
                SELECT COALESCE(NULLIF(LTRIM(RTRIM(u.Position)), ''), 'Other') AS position,
                       COUNT(*) AS totalCount,
                       COALESCE(SUM(CASE WHEN u.Status = 'ACTIVE' THEN 1 ELSE 0 END), 0) AS activeCount
                FROM dbo.Users u
                JOIN dbo.Roles r ON r.RoleID = u.RoleID
                WHERE r.RoleName = 'Staff'
                GROUP BY COALESCE(NULLIF(LTRIM(RTRIM(u.Position)), ''), 'Other')
                ORDER BY totalCount DESC, position ASC
                """);
    }

    public List<Map<String, Object>> monthlyUserGrowth(Connection connection, LocalDateTime fromAt, LocalDateTime toAtExcl)
            throws SQLException {
        return rows(connection, """
                SELECT YEAR(CreatedAt) AS yr,
                       MONTH(CreatedAt) AS mo,
                       CONCAT(YEAR(CreatedAt), '-', RIGHT('0' + CAST(MONTH(CreatedAt) AS VARCHAR(2)), 2)) AS periodKey,
                       COUNT(*) AS userCount
                FROM dbo.Users
                WHERE CreatedAt >= ? AND CreatedAt < ?
                GROUP BY YEAR(CreatedAt), MONTH(CreatedAt)
                ORDER BY yr ASC, mo ASC
                """, fromAt, toAtExcl);
    }

    public List<Map<String, Object>> staffPerformance(Connection connection, LocalDate fromDate, LocalDate toDateExcl,
                                                      LocalDateTime fromAt, LocalDateTime toAtExcl) throws SQLException {
        return rows(connection, """
                SELECT u.UserID AS id,
                       u.FullName AS fullName,
                       u.Email AS email,
                       COALESCE(NULLIF(LTRIM(RTRIM(u.Position)), ''), 'Other') AS position,
                       u.Status AS status,
                       COALESCE(sh.shiftCount, 0) AS shiftCount,
                       COALESCE(tk.totalTasks, 0) AS totalTasks,
                       COALESCE(tk.completedTasks, 0) AS completedTasks,
                       COALESCE(tk.notCompletedTasks, 0) AS notCompletedTasks,
                       COALESCE(tk.pendingTasks, 0) AS pendingTasks,
                       COALESCE(vc.videoCallCount, 0) AS videoCallCount
                FROM dbo.Users u
                JOIN dbo.Roles r ON r.RoleID = u.RoleID
                OUTER APPLY (
                    SELECT COUNT(*) AS shiftCount
                    FROM dbo.ShiftAssignments s
                    WHERE s.EmployeeID = u.UserID AND s.WorkDate >= ? AND s.WorkDate < ?
                ) sh
                OUTER APPLY (
                    SELECT COUNT(*) AS totalTasks,
                           SUM(CASE WHEN t.Status = 'COMPLETED' THEN 1 ELSE 0 END) AS completedTasks,
                           SUM(CASE WHEN t.Status = 'NOT_COMPLETED' THEN 1 ELSE 0 END) AS notCompletedTasks,
                           SUM(CASE WHEN t.Status IN ('PENDING', 'IN_PROGRESS') THEN 1 ELSE 0 END) AS pendingTasks
                    FROM dbo.CareTasks t
                    WHERE t.AssignedEmployeeID = u.UserID AND t.ScheduledTime >= ? AND t.ScheduledTime < ?
                ) tk
                OUTER APPLY (
                    SELECT COUNT(*) AS videoCallCount
                    FROM dbo.FamilyAppointments fa
                    WHERE fa.StaffID = u.UserID AND fa.AppointmentType = 'VIDEO_CALL'
                      AND fa.RequestedAt >= ? AND fa.RequestedAt < ?
                ) vc
                WHERE r.RoleName = 'Staff'
                ORDER BY totalTasks DESC, shiftCount DESC, u.FullName ASC
                """, fromDate, toDateExcl, fromAt, toAtExcl, fromAt, toAtExcl);
    }

    public List<Map<String, Object>> residentSummaryRows(Connection connection) throws SQLException {
        return rows(connection, """
                SELECT e.ElderlyID AS id,
                       e.FullName AS fullName,
                       e.Gender AS gender,
                       e.DateOfBirth AS dob,
                       e.Status AS status,
                       loc.location AS location,
                       (SELECT COUNT(*) FROM dbo.FamilyRelationships fr WHERE fr.ElderlyID = e.ElderlyID AND fr.VerificationStatus = 'VERIFIED') AS verifiedFamilyCount,
                       (SELECT COUNT(*) FROM dbo.CarePlans cp WHERE cp.ElderlyID = e.ElderlyID AND cp.Status IN ('ACTIVE', 'CONFIRMED')) AS activePlanCount,
                       (SELECT COUNT(*) FROM dbo.DailyResidentDiaries dd WHERE dd.ElderlyID = e.ElderlyID AND dd.Status = 'PUBLISHED') AS publishedDiaryCount,
                       (SELECT COUNT(*) FROM dbo.FamilyAppointments fa WHERE fa.ElderlyID = e.ElderlyID AND fa.AppointmentType = 'VIDEO_CALL' AND fa.Status = 'COMPLETED') AS completedVideoCalls
                FROM dbo.ElderlyProfiles e
                OUTER APPLY (
                    SELECT TOP (1)
                           CONCAT(fl.BuildingName, N' · Tầng ', fl.FloorNumber, N' · P.', rm.RoomNumber, N' · G.', b.BedNumber) AS location
                    FROM dbo.ResidencyRecords rr
                    JOIN dbo.Beds b ON b.BedID = rr.BedID
                    JOIN dbo.Rooms rm ON rm.RoomID = b.RoomID
                    JOIN dbo.FacilityLocations fl ON fl.FloorID = rm.FloorID
                    WHERE rr.ElderlyID = e.ElderlyID
                    ORDER BY CASE WHEN rr.Status = 'ACTIVE' THEN 0 ELSE 1 END, rr.ResidencyID DESC
                ) loc
                ORDER BY CASE WHEN e.Status = 'ACTIVE' THEN 0 ELSE 1 END, e.FullName ASC
                """);
    }

    public List<Map<String, Object>> filteredUsers(Connection connection, String roleFilter, String statusFilter,
                                                   String search) throws SQLException {
        var sql = new StringBuilder("""
                SELECT u.UserID AS id,
                       u.FullName AS fullName,
                       u.Email AS email,
                       u.Phone AS phone,
                       r.RoleName AS roleName,
                       u.Position AS position,
                       u.Status AS status,
                       u.CreatedAt AS createdAt
                FROM dbo.Users u
                JOIN dbo.Roles r ON r.RoleID = u.RoleID
                WHERE 1 = 1
                """);
        var params = new ArrayList<Object>();
        if (roleFilter != null && !roleFilter.isBlank() && !"ALL".equals(roleFilter)) {
            sql.append(" AND r.RoleName = ?");
            params.add(roleFilter);
        }
        if (statusFilter != null && !statusFilter.isBlank() && !"ALL".equals(statusFilter)) {
            sql.append(" AND u.Status = ?");
            params.add(statusFilter);
        }
        if (search != null && !search.isBlank()) {
            String like = "%" + search.trim() + "%";
            sql.append(" AND (u.FullName LIKE ? OR u.Email LIKE ? OR u.Phone LIKE ?)");
            params.add(like);
            params.add(like);
            params.add(like);
        }
        sql.append(" ORDER BY u.CreatedAt DESC, u.UserID DESC");
        return rows(connection, sql.toString(), params.toArray());
    }

    // -------------------------------------------------------------------------
    // Screen 3: Room/Bed, Facility, Clinical & Incident Report (/reports/operations)
    // -------------------------------------------------------------------------

    public List<Map<String, Object>> floors(Connection connection) throws SQLException {
        return rows(connection, """
                SELECT FloorID AS id, BuildingName AS building, FloorNumber AS floorNumber, Status AS status
                FROM dbo.FacilityLocations
                ORDER BY BuildingName ASC, FloorNumber ASC
                """);
    }

    public List<Map<String, Object>> roomTypes(Connection connection) throws SQLException {
        return rows(connection, """
                SELECT RoomTypeID AS id, RoomType AS roomType, Quality AS quality,
                       Capacity AS capacity, MonthlyPrice AS monthlyPrice
                FROM dbo.RoomTypes
                ORDER BY MonthlyPrice ASC
                """);
    }

    public Map<String, Object> bedAndRoomSummary(Connection connection, Integer floorId, Integer roomTypeId)
            throws SQLException {
        var sql = new StringBuilder("""
                SELECT COUNT(DISTINCT rm.RoomID) AS totalRooms,
                       COUNT(b.BedID) AS totalBeds,
                       COALESCE(SUM(CASE WHEN b.Status = 'OCCUPIED' THEN 1 ELSE 0 END), 0) AS occupiedBeds,
                       COALESCE(SUM(CASE WHEN b.Status = 'AVAILABLE' THEN 1 ELSE 0 END), 0) AS availableBeds,
                       COALESCE(SUM(CASE WHEN b.Status = 'RESERVED' THEN 1 ELSE 0 END), 0) AS reservedBeds,
                       COALESCE(SUM(CASE WHEN b.Status NOT IN ('OCCUPIED', 'AVAILABLE', 'RESERVED') THEN 1 ELSE 0 END), 0) AS maintenanceBeds
                FROM dbo.Rooms rm
                LEFT JOIN dbo.Beds b ON b.RoomID = rm.RoomID
                WHERE 1 = 1
                """);
        var params = new ArrayList<Object>();
        if (floorId != null) {
            sql.append(" AND rm.FloorID = ?");
            params.add(floorId);
        }
        if (roomTypeId != null) {
            sql.append(" AND rm.RoomTypeID = ?");
            params.add(roomTypeId);
        }
        return one(connection, sql.toString(), params.toArray());
    }

    public List<Map<String, Object>> occupancyByRoomType(Connection connection, Integer floorId) throws SQLException {
        var sql = new StringBuilder("""
                SELECT rt.RoomTypeID AS id,
                       rt.RoomType AS roomType,
                       rt.Quality AS quality,
                       rt.MonthlyPrice AS monthlyPrice,
                       COUNT(DISTINCT rm.RoomID) AS roomCount,
                       COUNT(b.BedID) AS totalBeds,
                       COALESCE(SUM(CASE WHEN b.Status = 'OCCUPIED' THEN 1 ELSE 0 END), 0) AS occupiedBeds,
                       COALESCE(SUM(CASE WHEN b.Status = 'RESERVED' THEN 1 ELSE 0 END), 0) AS reservedBeds,
                       COALESCE(SUM(CASE WHEN b.Status = 'AVAILABLE' THEN 1 ELSE 0 END), 0) AS availableBeds,
                       COALESCE(SUM(CASE WHEN b.Status NOT IN ('OCCUPIED', 'AVAILABLE', 'RESERVED') THEN 1 ELSE 0 END), 0) AS maintenanceBeds
                FROM dbo.RoomTypes rt
                LEFT JOIN dbo.Rooms rm ON rm.RoomTypeID = rt.RoomTypeID
                """);
        var params = new ArrayList<Object>();
        if (floorId != null) {
            sql.append(" AND rm.FloorID = ?");
            params.add(floorId);
        }
        sql.append("""
                 LEFT JOIN dbo.Beds b ON b.RoomID = rm.RoomID
                 GROUP BY rt.RoomTypeID, rt.RoomType, rt.Quality, rt.MonthlyPrice
                 ORDER BY rt.MonthlyPrice ASC
                """);
        return rows(connection, sql.toString(), params.toArray());
    }

    public List<Map<String, Object>> roomOccupancyDetails(Connection connection, Integer floorId, Integer roomTypeId)
            throws SQLException {
        var sql = new StringBuilder("""
                SELECT rm.RoomID AS id,
                       fl.BuildingName AS building,
                       fl.FloorNumber AS floorNumber,
                       rm.RoomNumber AS roomNumber,
                       rt.RoomType AS roomType,
                       rt.Quality AS quality,
                       rt.MonthlyPrice AS monthlyPrice,
                       rm.Status AS roomStatus,
                       COUNT(b.BedID) AS totalBeds,
                       COALESCE(SUM(CASE WHEN b.Status = 'OCCUPIED' THEN 1 ELSE 0 END), 0) AS occupiedBeds,
                       COALESCE(SUM(CASE WHEN b.Status = 'RESERVED' THEN 1 ELSE 0 END), 0) AS reservedBeds,
                       COALESCE(SUM(CASE WHEN b.Status = 'AVAILABLE' THEN 1 ELSE 0 END), 0) AS availableBeds,
                       COALESCE(eq.totalEquipment, 0) AS equipmentCount,
                       COALESCE(eq.issueEquipment, 0) AS equipmentIssueCount
                FROM dbo.Rooms rm
                JOIN dbo.FacilityLocations fl ON fl.FloorID = rm.FloorID
                JOIN dbo.RoomTypes rt ON rt.RoomTypeID = rm.RoomTypeID
                LEFT JOIN dbo.Beds b ON b.RoomID = rm.RoomID
                OUTER APPLY (
                    SELECT COUNT(*) AS totalEquipment,
                           SUM(CASE WHEN e.Status NOT IN ('AVAILABLE', 'IN_USE', 'ACTIVE') THEN 1 ELSE 0 END) AS issueEquipment
                    FROM dbo.Equipment e
                    WHERE e.RoomID = rm.RoomID
                ) eq
                WHERE 1 = 1
                """);
        var params = new ArrayList<Object>();
        if (floorId != null) {
            sql.append(" AND rm.FloorID = ?");
            params.add(floorId);
        }
        if (roomTypeId != null) {
            sql.append(" AND rm.RoomTypeID = ?");
            params.add(roomTypeId);
        }
        sql.append("""
                 GROUP BY rm.RoomID, fl.BuildingName, fl.FloorNumber, rm.RoomNumber,
                          rt.RoomType, rt.Quality, rt.MonthlyPrice, rm.Status,
                          eq.totalEquipment, eq.issueEquipment
                 ORDER BY fl.BuildingName ASC, fl.FloorNumber ASC, rm.RoomNumber ASC
                """);
        return rows(connection, sql.toString(), params.toArray());
    }

    public List<Map<String, Object>> equipmentByStatus(Connection connection, Integer floorId) throws SQLException {
        var sql = new StringBuilder("""
                SELECT eq.Status AS status, COUNT(*) AS totalCount
                FROM dbo.Equipment eq
                LEFT JOIN dbo.Rooms rm ON rm.RoomID = eq.RoomID
                WHERE 1 = 1
                """);
        var params = new ArrayList<Object>();
        if (floorId != null) {
            sql.append(" AND rm.FloorID = ?");
            params.add(floorId);
        }
        sql.append(" GROUP BY eq.Status ORDER BY totalCount DESC");
        return rows(connection, sql.toString(), params.toArray());
    }

    public List<Map<String, Object>> equipmentList(Connection connection, Integer floorId) throws SQLException {
        var sql = new StringBuilder("""
                SELECT eq.EquipmentID AS id,
                       eq.EquipmentName AS name,
                       eq.Category AS category,
                       eq.Status AS status,
                       CASE WHEN rm.RoomID IS NOT NULL
                            THEN CONCAT(fl.BuildingName, N' · Tầng ', fl.FloorNumber, N' · P.', rm.RoomNumber)
                            ELSE N'Kho trung tâm' END AS location
                FROM dbo.Equipment eq
                LEFT JOIN dbo.Rooms rm ON rm.RoomID = eq.RoomID
                LEFT JOIN dbo.FacilityLocations fl ON fl.FloorID = rm.FloorID
                WHERE 1 = 1
                """);
        var params = new ArrayList<Object>();
        if (floorId != null) {
            sql.append(" AND rm.FloorID = ?");
            params.add(floorId);
        }
        sql.append("""
                 ORDER BY CASE WHEN eq.Status NOT IN ('AVAILABLE', 'IN_USE', 'ACTIVE') THEN 0 ELSE 1 END,
                          eq.EquipmentName ASC
                """);
        return rows(connection, sql.toString(), params.toArray());
    }

    public Map<String, Object> clinicalSummary(Connection connection, LocalDateTime fromAt, LocalDateTime toAtExcl)
            throws SQLException {
        return one(connection, """
                SELECT (SELECT COUNT(*) FROM dbo.HealthRecords WHERE MeasuredAt >= ? AND MeasuredAt < ?) AS healthRecordCount,
                       (SELECT COUNT(*) FROM dbo.MedicalRecords WHERE ScheduledAt >= ? AND ScheduledAt < ?) AS totalExams,
                       (SELECT COUNT(*) FROM dbo.MedicalRecords WHERE ScheduledAt >= ? AND ScheduledAt < ? AND Status = 'COMPLETED') AS completedExams,
                       (SELECT COUNT(*) FROM dbo.MedicalRecords WHERE ScheduledAt >= ? AND ScheduledAt < ? AND Status = 'SCHEDULED') AS scheduledExams,
                       (SELECT COUNT(*) FROM dbo.Prescriptions WHERE Status = 'ACTIVE') AS activePrescriptions,
                       (SELECT COUNT(*) FROM dbo.MedicationSchedules WHERE ScheduledTime >= ? AND ScheduledTime < ?) AS totalMedDoses,
                       (SELECT COUNT(*) FROM dbo.MedicationSchedules WHERE ScheduledTime >= ? AND ScheduledTime < ? AND Status IN ('ADMINISTERED', 'COMPLETED', 'GIVEN')) AS givenMedDoses,
                       (SELECT COUNT(*) FROM dbo.MedicationSchedules WHERE ScheduledTime >= ? AND ScheduledTime < ? AND Status IN ('MISSED', 'SKIPPED', 'REFUSED')) AS missedMedDoses
                """, fromAt, toAtExcl, fromAt, toAtExcl, fromAt, toAtExcl, fromAt, toAtExcl,
                fromAt, toAtExcl, fromAt, toAtExcl, fromAt, toAtExcl);
    }

    /** Readings measured in the period, keyed as HealthThresholds expects. */
    public List<Map<String, Object>> vitals(Connection connection, LocalDateTime fromAt, LocalDateTime toAtExcl)
            throws SQLException {
        return rows(connection, """
                SELECT HeartRate AS heart, SystolicBP AS systolic, DiastolicBP AS diastolic, SpO2 AS spo,
                       Temperature AS temperature, BloodGlucose AS glucose
                FROM dbo.HealthRecords WHERE MeasuredAt >= ? AND MeasuredAt < ?
                """, fromAt, toAtExcl);
    }

    public Map<String, Object> incidentSummary(Connection connection, LocalDateTime fromAt, LocalDateTime toAtExcl)
            throws SQLException {
        return one(connection, """
                SELECT COUNT(*) AS totalIncidents,
                       COALESCE(SUM(CASE WHEN Category = 'HEALTH' THEN 1 ELSE 0 END), 0) AS healthIncidents,
                       COALESCE(SUM(CASE WHEN Category = 'MAINTENANCE' THEN 1 ELSE 0 END), 0) AS maintenanceIncidents,
                       COALESCE(SUM(CASE WHEN Status IN ('OPEN', 'IN_PROGRESS') THEN 1 ELSE 0 END), 0) AS openIncidents,
                       COALESCE(SUM(CASE WHEN Status IN ('RESOLVED', 'CLOSED') THEN 1 ELSE 0 END), 0) AS resolvedIncidents
                FROM dbo.Incidents
                WHERE IncidentTime >= ? AND IncidentTime < ?
                """, fromAt, toAtExcl);
    }

    public List<Map<String, Object>> incidentsBySeverity(Connection connection, LocalDateTime fromAt, LocalDateTime toAtExcl)
            throws SQLException {
        return rows(connection, """
                SELECT COALESCE(NULLIF(LTRIM(RTRIM(Severity)), ''), 'MEDIUM') AS severity,
                       COUNT(*) AS totalCount
                FROM dbo.Incidents
                WHERE IncidentTime >= ? AND IncidentTime < ?
                GROUP BY COALESCE(NULLIF(LTRIM(RTRIM(Severity)), ''), 'MEDIUM')
                ORDER BY totalCount DESC
                """, fromAt, toAtExcl);
    }

    public List<Map<String, Object>> recentIncidents(Connection connection, LocalDateTime fromAt, LocalDateTime toAtExcl)
            throws SQLException {
        return rows(connection, """
                SELECT TOP (30)
                       inc.IncidentID AS id,
                       inc.Category AS category,
                       inc.IncidentType AS incidentType,
                       COALESCE(inc.Severity, 'MEDIUM') AS severity,
                       inc.Status AS status,
                       inc.IncidentTime AS incidentTime,
                       inc.Description AS description,
                       inc.Resolution AS resolution,
                       e.FullName AS elderlyName,
                       rm.RoomNumber AS roomNumber,
                       eq.EquipmentName AS equipmentName,
                       ur.FullName AS reporterName,
                       uh.FullName AS handlerName
                FROM dbo.Incidents inc
                LEFT JOIN dbo.ElderlyProfiles e ON e.ElderlyID = inc.ElderlyID
                LEFT JOIN dbo.Rooms rm ON rm.RoomID = inc.RoomID
                LEFT JOIN dbo.Equipment eq ON eq.EquipmentID = inc.EquipmentID
                JOIN dbo.Users ur ON ur.UserID = inc.ReportedBy
                LEFT JOIN dbo.Users uh ON uh.UserID = inc.HandledBy
                WHERE inc.IncidentTime >= ? AND inc.IncidentTime < ?
                ORDER BY CASE WHEN inc.Status IN ('OPEN', 'IN_PROGRESS') THEN 0 ELSE 1 END,
                         inc.IncidentTime DESC, inc.IncidentID DESC
                """, fromAt, toAtExcl);
    }
}

package com.eldercare.main;

import com.eldercare.constants.CenterTime;
import com.eldercare.utils.Database;
import com.eldercare.utils.Jdbc;
import com.eldercare.utils.Passwords;
import com.eldercare.utils.SepayConfig;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Local CLI tool that idempotently seeds demo accounts and an unpaid CONFIRMED admission invoice
 * ready for immediate SePay sandbox checkout testing. Has no HTTP mapping.
 */
public final class SeedSepayDemo {
    public static final String DEMO_PASSWORD = "ElderCareDemo@2026";
    private static final String DEMO_CONTRACT_CODE = "EC-DEMO-001";
    private static final String DEMO_INVOICE_CODE = "IN-DEMO-001";

    private SeedSepayDemo() {}

    public static void main(String[] args) throws Exception {
        var result = Jdbc.transaction(connection -> {
            String passwordHash = Passwords.hash(DEMO_PASSWORD);
            int adminId = ensureUser(connection, "Administrator", null, "Quản trị viên Phan Anh Tú", "admin@eldercare.demo", passwordHash);
            int managerId = ensureUser(connection, "Manager", null, "Quản lý Trần Quốc Bảo", "manager@eldercare.demo", passwordHash);
            int receptionId = ensureUser(connection, "Staff", "Receptionist", "Tiếp nhận Lý Thu Trang", "reception@eldercare.demo", passwordHash);
            int cashierId = ensureUser(connection, "Staff", "Cashier", "Thu ngân Hoàng Mỹ Linh", "cashier@eldercare.demo", passwordHash);
            int familyId = ensureUser(connection, "Family", null, "Nguyễn Thị Lan (Người thân)", "family@eldercare.demo", passwordHash);

            var existingContract = Jdbc.one(connection, """
                    SELECT c.ContractID AS contractId, c.RequestID AS requestId, i.InvoiceID AS invoiceId
                    FROM dbo.Contracts c
                    LEFT JOIN dbo.Invoices i ON i.ContractID = c.ContractID AND i.InvoiceCode = ?
                    WHERE c.ContractCode = ?
                    """, DEMO_INVOICE_CODE, DEMO_CONTRACT_CODE);
            if (!existingContract.isEmpty()) {
                int requestId = (Integer) existingContract.get("requestId");
                Integer invoiceId = (Integer) existingContract.get("invoiceId");
                return new SeedResult(adminId, managerId, receptionId, cashierId, familyId, requestId, invoiceId, false);
            }

            int roomTypeId = (Integer) Jdbc.one(connection,
                    "SELECT TOP (1) RoomTypeID AS id FROM dbo.RoomTypes ORDER BY RoomTypeID").get("id");
            int floorId = ensureFloor(connection, "Tòa A", 1);
            int roomId = ensureRoom(connection, floorId, "101", roomTypeId);
            int bedId = ensureBed(connection, roomId, "A1");
            ensureAvailableBed(connection, floorId, "102", roomTypeId, "A1");

            LocalDate today = LocalDate.now(CenterTime.ZONE);
            LocalDate ends = today.plusMonths(6);

            int elderlyId = Jdbc.insert(connection, """
                    INSERT INTO dbo.ElderlyProfiles (FullName, DateOfBirth, Gender, Address, Status)
                    OUTPUT inserted.ElderlyID
                    VALUES (N'Nguyễn Văn An', '1945-05-10', N'Nam', N'123 Đường Demo, Hà Nội', 'PENDING')
                    """);

            Jdbc.update(connection, """
                    INSERT INTO dbo.FamilyRelationships (
                        FamilyUserID, ElderlyID, RelationshipType, IsPrimaryContact,
                        VerificationStatus, VerifiedBy, VerifiedAt
                    ) VALUES (?, ?, N'Con', 1, 'VERIFIED', ?, SYSUTCDATETIME())
                    """, familyId, elderlyId, receptionId);

            Jdbc.update(connection, "UPDATE dbo.Beds SET Status = 'RESERVED' WHERE BedID = ?", bedId);

            int requestId = Jdbc.insert(connection, """
                    INSERT INTO dbo.AdmissionRequests (
                        ElderlyID, FamilyUserID, ReviewedBy, ExpectedAdmissionDate, CareRequirements,
                        Status, ReviewedAt, RoomTypeID, ExpectedEndDate, RegisteredBy, RequestType, RequestedBedID
                    ) OUTPUT inserted.RequestID
                    VALUES (?, ?, ?, ?, N'Hỗ trợ sinh hoạt và theo dõi sức khỏe định kỳ', 'CONFIRMED', GETDATE(), ?, ?, ?, 'ADMISSION', ?)
                    """, elderlyId, familyId, managerId, today, roomTypeId, ends, familyId, bedId);

            int residencyId = Jdbc.insert(connection, """
                    INSERT INTO dbo.ResidencyRecords (
                        ElderlyID, RequestID, BedID, AssignedBy, StartDate, PlannedEndDate, Status
                    ) OUTPUT inserted.ResidencyID
                    VALUES (?, ?, ?, ?, ?, ?, 'RESERVED')
                    """, elderlyId, requestId, bedId, receptionId, LocalDateTime.of(today, java.time.LocalTime.MIDNIGHT), ends);

            int contractId = Jdbc.insert(connection, """
                    INSERT INTO dbo.Contracts (
                        RequestID, CreatedBy, ContractCode, StartDate, EndDate, RoomFee, CareFee,
                        Terms, Status, ResidencyID, ConfirmedAt, ApprovedBy, ApprovedAt
                    ) OUTPUT inserted.ContractID
                    VALUES (?, ?, ?, ?, ?, 8000000, 0, N'Hợp đồng lưu trú mẫu dùng kiểm thử thanh toán SePay.', 'CONFIRMED', ?, GETDATE(), ?, SYSUTCDATETIME())
                    """, requestId, receptionId, DEMO_CONTRACT_CODE, today, ends, residencyId, managerId);

            int invoiceId = Jdbc.insert(connection, """
                    INSERT INTO dbo.Invoices (
                        ContractID, InvoiceCode, BillingMonth, RoomFee, CareFee, DueDate, Status, CreatedBy
                    ) OUTPUT inserted.InvoiceID
                    VALUES (?, ?, ?, 50000, 0, ?, 'UNPAID', ?)
                    """, contractId, DEMO_INVOICE_CODE, today.withDayOfMonth(1), today, cashierId);

            return new SeedResult(adminId, managerId, receptionId, cashierId, familyId, requestId, invoiceId, true);
        });

        String paymentCode = result.invoiceId() == null ? "N/A" : SepayConfig.fromEnvironment().paymentCode(result.invoiceId());
        System.out.println(result.created() ? "Seeded SePay demo records." : "Demo records already exist.");
        System.out.println("Password (all demo accounts): " + DEMO_PASSWORD);
        System.out.println("Family     : family@eldercare.demo");
        System.out.println("Cashier    : cashier@eldercare.demo");
        System.out.println("Reception  : reception@eldercare.demo");
        System.out.println("Manager    : manager@eldercare.demo");
        System.out.println("Admin      : admin@eldercare.demo");
        System.out.println("RequestID  : " + result.requestId() + " | InvoiceID: " + result.invoiceId() + " (" + paymentCode + ", 50.000 VND)");
        System.out.println("SePay URL  : /admissions/" + result.requestId() + "/sepay");
    }

    private record SeedResult(int adminId, int managerId, int receptionId, int cashierId, int familyId,
                              int requestId, Integer invoiceId, boolean created) {}

    private static int ensureUser(
            Connection connection, String roleName, String position,
            String fullName, String email, String passwordHash
    ) throws SQLException {
        var existing = Jdbc.one(connection, "SELECT UserID AS id FROM dbo.Users WHERE Email = ?", email);
        if (!existing.isEmpty()) {
            return (Integer) existing.get("id");
        }
        return Jdbc.insert(connection, """
                INSERT INTO dbo.Users (RoleID, FullName, Email, PasswordHash, Position, Status)
                OUTPUT inserted.UserID
                SELECT RoleID, ?, ?, ?, ?, 'ACTIVE' FROM dbo.Roles WHERE RoleName = ?
                """, fullName, email, passwordHash, position, roleName);
    }

    private static int ensureFloor(Connection connection, String building, int floor) throws SQLException {
        var existing = Jdbc.one(connection,
                "SELECT FloorID AS id FROM dbo.FacilityLocations WHERE BuildingName = ? AND FloorNumber = ?", building, floor);
        if (!existing.isEmpty()) {
            return (Integer) existing.get("id");
        }
        return Jdbc.insert(connection,
                "INSERT INTO dbo.FacilityLocations (BuildingName, FloorNumber) OUTPUT inserted.FloorID VALUES (?, ?)",
                building, floor);
    }

    private static int ensureRoom(Connection connection, int floorId, String roomNumber, int roomTypeId) throws SQLException {
        var existing = Jdbc.one(connection,
                "SELECT RoomID AS id FROM dbo.Rooms WHERE FloorID = ? AND RoomNumber = ?", floorId, roomNumber);
        if (!existing.isEmpty()) {
            return (Integer) existing.get("id");
        }
        return Jdbc.insert(connection,
                "INSERT INTO dbo.Rooms (FloorID, RoomNumber, RoomTypeID) OUTPUT inserted.RoomID VALUES (?, ?, ?)",
                floorId, roomNumber, roomTypeId);
    }

    private static int ensureBed(Connection connection, int roomId, String bedNumber) throws SQLException {
        var existing = Jdbc.one(connection,
                "SELECT BedID AS id FROM dbo.Beds WHERE RoomID = ? AND BedNumber = ?", roomId, bedNumber);
        if (!existing.isEmpty()) {
            return (Integer) existing.get("id");
        }
        return Jdbc.insert(connection,
                "INSERT INTO dbo.Beds (RoomID, BedNumber) OUTPUT inserted.BedID VALUES (?, ?)", roomId, bedNumber);
    }

    private static void ensureAvailableBed(Connection connection, int floorId, String roomNumber, int roomTypeId, String bedNumber)
            throws SQLException {
        int roomId = ensureRoom(connection, floorId, roomNumber, roomTypeId);
        ensureBed(connection, roomId, bedNumber);
    }
}

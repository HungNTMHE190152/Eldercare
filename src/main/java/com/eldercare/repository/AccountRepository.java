package com.eldercare.repository;

import com.eldercare.dto.AccountCredential;
import com.eldercare.dto.ManagedUser;
import com.eldercare.model.Account;
import com.eldercare.model.Role;
import com.eldercare.utils.DataProtection;
import com.eldercare.utils.Jdbc;
import com.eldercare.utils.Validation;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * SQL for dbo.Users and dbo.Roles. Every method runs on the connection the service passes in.
 */
public final class AccountRepository {
    private static final String ACTIVE_USERS = """
            FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID = u.RoleID
            WHERE u.Status = N'ACTIVE'
            """;
    private static final String UNLINKED_RESIDENT = """
            WHERE e.UserID IS NULL AND e.Status = 'ACTIVE'
              AND EXISTS (SELECT 1 FROM dbo.ResidencyRecords r WHERE r.ElderlyID = e.ElderlyID AND r.Status = 'ACTIVE')
            """;

    /** Active account with this email and its password hash. The account is null if its role is unknown. */
    public Optional<AccountCredential> findCredentialByEmail(Connection connection, String email) throws SQLException {
        String query = "SELECT u.UserID, u.FullName, r.RoleName, u.Position, u.PasswordHash " + ACTIVE_USERS + " AND u.Email = ?";
        try (var statement = connection.prepareStatement(query)) {
            statement.setNString(1, email);
            try (var rows = statement.executeQuery()) {
                if (!rows.next()) {
                    return Optional.empty();
                }
                String hash = rows.getNString("PasswordHash");
                return Optional.of(new AccountCredential(read(rows).orElse(null), hash));
            }
        }
    }

    public Optional<AccountCredential> findCredentialById(Connection connection, int id) throws SQLException {
        String query = "SELECT u.UserID, u.FullName, r.RoleName, u.Position, u.PasswordHash "
                + ACTIVE_USERS + " AND u.UserID = ?";
        try (var statement = connection.prepareStatement(query)) {
            statement.setInt(1, id);
            try (var rows = statement.executeQuery()) {
                if (!rows.next()) {
                    return Optional.empty();
                }
                String hash = rows.getNString("PasswordHash");
                return read(rows).map(account -> new AccountCredential(account, hash));
            }
        }
    }

    public Optional<Account> findActiveById(Connection connection, int id) throws SQLException {
        try (var statement = connection.prepareStatement("SELECT u.UserID, u.FullName, r.RoleName, u.Position "
                + ACTIVE_USERS + " AND u.UserID = ?")) {
            statement.setInt(1, id);
            try (var rows = statement.executeQuery()) {
                return rows.next() ? read(rows) : Optional.empty();
            }
        }
    }

    /** Inserts a user with the named role. Throws SQLException for a duplicate email. */
    public void insert(Connection connection, String name, String email, String phone, String passwordHash,
                       String role, String position) throws SQLException {
        insertWithCitizenId(connection, name, email, phone, null, passwordHash, role, position);
    }

    public int insertWithCitizenId(Connection connection, String name, String email, String phone, String citizenId,
                                   String passwordHash, String role, String position) throws SQLException {
        return Jdbc.insert(connection, """
                INSERT INTO dbo.Users (RoleID, FullName, Email, Phone, CitizenId, PasswordHash, Position)
                OUTPUT inserted.UserID
                SELECT RoleID, ?, ?, ?, ?, ?, ? FROM dbo.Roles WHERE RoleName = ?
                """, name, email, DataProtection.encrypt(phone),
                citizenId == null || citizenId.isEmpty() ? null : citizenId, passwordHash, position, role);
    }

    public boolean elderlyUserExistsByCitizenId(Connection connection, String citizenId) throws SQLException {
        return !Jdbc.one(connection, """
                SELECT TOP (1) u.UserID AS id
                FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID = u.RoleID
                WHERE r.RoleName = 'Elderly' AND u.CitizenId = ?
                """, citizenId).isEmpty();
    }

    public int linkElderlyProfilesByCitizenId(Connection connection, String citizenId, int userId) throws SQLException {
        return Jdbc.update(connection, """
                UPDATE dbo.ElderlyProfiles SET UserID = ?
                WHERE CitizenId = ? AND UserID IS NULL
                """, userId, citizenId);
    }

    public List<Map<String, Object>> unlinkedResidents(Connection connection) throws SQLException {
        return Jdbc.rows(connection, """
                SELECT e.ElderlyID AS id, e.FullName AS name FROM dbo.ElderlyProfiles e
                """ + UNLINKED_RESIDENT + " ORDER BY e.FullName, e.ElderlyID");
    }

    /** Locks an active resident without a login. Returns an empty map when there is none. */
    public Map<String, Object> lockUnlinkedResident(Connection connection, int resident) throws SQLException {
        return Jdbc.one(connection, """
                SELECT e.FullName AS name FROM dbo.ElderlyProfiles e WITH (UPDLOCK,HOLDLOCK)
                """ + UNLINKED_RESIDENT + " AND e.ElderlyID = ?", resident);
    }

    public int insertResidentUser(Connection connection, Object name, String email, String phone, String passwordHash)
            throws SQLException {
        return Jdbc.insert(connection, """
                INSERT INTO dbo.Users (RoleID, FullName, Email, Phone, PasswordHash)
                OUTPUT inserted.UserID
                SELECT RoleID, ?, ?, ?, ? FROM dbo.Roles WHERE RoleName = 'Elderly'
                """, name, email, DataProtection.encrypt(phone), passwordHash);
    }

    public void linkResident(Connection connection, int resident, int user) throws SQLException {
        Jdbc.update(connection, "UPDATE dbo.ElderlyProfiles SET UserID = ? WHERE ElderlyID = ?", user, resident);
    }

    public List<ManagedUser> search(Connection connection, String search) throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT u.UserID, u.FullName, u.Email, u.Status, r.RoleName, u.Position
                FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID = u.RoleID
                WHERE ? = N'' OR CHARINDEX(?, u.FullName) > 0 OR CHARINDEX(?, u.Email) > 0
                ORDER BY u.FullName, u.UserID
                """)) {
            statement.setNString(1, search);
            statement.setNString(2, search);
            statement.setNString(3, search);
            try (var rows = statement.executeQuery()) {
                var users = new ArrayList<ManagedUser>();
                while (rows.next()) {
                    users.add(new ManagedUser(rows.getInt(1), rows.getNString(2), rows.getNString(3),
                            rows.getNString(4), rows.getNString(5), rows.getNString(6)));
                }
                return users;
            }
        }
    }

    /** Switches between ACTIVE and LOCKED. Administrators are never changed. Returns true if one row changed. */
    public boolean updateStatus(Connection connection, int id, boolean active) throws SQLException {
        try (var statement = connection.prepareStatement("""
                UPDATE u SET Status = ? FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID = u.RoleID
                WHERE u.UserID = ? AND r.RoleName <> 'Administrator' AND u.Status = ?
                """)) {
            statement.setNString(1, active ? "ACTIVE" : "LOCKED");
            statement.setInt(2, id);
            statement.setNString(3, active ? "LOCKED" : "ACTIVE");
            return statement.executeUpdate() == 1;
        }
    }

    /** Changes the position of a Staff account. Returns true if one row changed. */
    public boolean updatePosition(Connection connection, int id, String position) throws SQLException {
        try (var statement = connection.prepareStatement("""
                UPDATE u SET Position = ? FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID = u.RoleID
                WHERE u.UserID = ? AND r.RoleName = 'Staff'
                """)) {
            statement.setNString(1, position);
            statement.setInt(2, id);
            return statement.executeUpdate() == 1;
        }
    }

    public Map<String, Object> profile(Connection connection, int id) throws SQLException {
        var row = Jdbc.one(connection, """
                SELECT u.FullName AS name,u.Email AS email,u.Phone AS phone,u.CitizenId AS citizenId,u.Position AS position,u.Specialization AS specialization,
                       u.CreatedAt AS created,r.ElderlyID AS residentId,r.DateOfBirth AS birth,r.Gender AS gender,
                       r.Address AS address
                FROM dbo.Users u
                LEFT JOIN dbo.Roles roles ON u.RoleID=roles.RoleID
                OUTER APPLY (SELECT TOP (1) e.ElderlyID,e.DateOfBirth,e.Gender,e.Address FROM dbo.ElderlyProfiles e
                             WHERE e.UserID=u.UserID AND roles.RoleName='Elderly'
                             ORDER BY CASE WHEN e.Status='ACTIVE' THEN 0 ELSE 1 END,e.ElderlyID DESC) r
                WHERE u.UserID=? AND u.Status='ACTIVE'
                """, id);
        DataProtection.decryptField(row, "phone");
        return row;
    }

    /** Email and password hash of an active account, or an empty map. */
    public Map<String, Object> credential(Connection connection, int id) throws SQLException {
        return Jdbc.one(connection, """
                SELECT Email AS email, PasswordHash AS hash FROM dbo.Users WHERE UserID=? AND Status='ACTIVE'
                """, id);
    }

    /** Updates the profile only if email and password hash are still the ones read before. */
    public int updateProfile(Connection connection, int id, String name, String email, String phone,
                             String specialty, String citizenId, Object previousEmail, Object previousHash)
            throws SQLException {
        return Jdbc.update(connection, """
                UPDATE u SET FullName=?, Email=?, Phone=?, CitizenId=?,
                    Specialization=CASE WHEN r.RoleName='Doctor' AND ? IS NOT NULL THEN NULLIF(?, N'') ELSE u.Specialization END
                FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID=u.RoleID
                WHERE u.UserID=? AND u.Status='ACTIVE' AND u.Email=? AND u.PasswordHash=?
                """, name, email, DataProtection.encrypt(phone),
                citizenId == null || citizenId.isEmpty() ? null : citizenId,
                specialty, specialty, id, previousEmail, previousHash);
    }

    /** Replaces the password hash only if it is still the one read before. */
    public int replacePasswordHash(Connection connection, int id, String newHash, Object previousHash) throws SQLException {
        return Jdbc.update(connection, """
                UPDATE dbo.Users SET PasswordHash=? WHERE UserID=? AND Status='ACTIVE' AND PasswordHash=?
                """, newHash, id, previousHash);
    }

    public void setPasswordHash(Connection connection, int id, String hash) throws SQLException {
        Jdbc.update(connection, "UPDATE dbo.Users SET PasswordHash=? WHERE UserID=?", hash, id);
    }

    public boolean phoneExists(Connection connection, String phone, int excludeUserId) throws SQLException {
        String target = Validation.normalizePhone(phone);
        if (target.isEmpty()) {
            return false;
        }
        for (var row : Jdbc.rows(connection, """
                SELECT Phone AS phone FROM dbo.Users
                WHERE Phone IS NOT NULL AND LTRIM(RTRIM(Phone)) <> N'' AND UserID <> ?
                """, excludeUserId)) {
            if (row.get("phone") instanceof String stored
                    && target.equals(Validation.normalizePhone(DataProtection.decrypt(stored)))) {
                return true;
            }
        }
        return false;
    }

    public boolean citizenIdExists(Connection connection, String citizenId, int excludeUserId) throws SQLException {
        if (citizenId == null || citizenId.isEmpty()) {
            return false;
        }
        return !Jdbc.one(connection, """
                SELECT TOP (1) 1 AS ok FROM dbo.Users WHERE CitizenId = ? AND UserID <> ?
                """, citizenId, excludeUserId).isEmpty();
    }

    private static Optional<Account> read(ResultSet rows) throws SQLException {
        int id = rows.getInt("UserID");
        String name = rows.getNString("FullName");
        String position = rows.getNString("Position");
        return Role.fromDatabase(rows.getNString("RoleName")).map(role -> new Account(id, name, role, position));
    }
}

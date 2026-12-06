package com.eldercare.repository;

import com.eldercare.dto.LoginResult;
import com.eldercare.dto.ManagedUser;
import com.eldercare.model.Account;
import com.eldercare.model.Role;
import com.eldercare.utils.Passwords;

import com.eldercare.utils.Jdbc;

import com.eldercare.utils.Database;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class Accounts {
    private static final String ACTIVE_USERS = """
            FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID = u.RoleID
            WHERE u.Status = N'ACTIVE'
            """;
    private static final String DUMMY_HASH = Passwords.hash("no-account-placeholder");


    public Optional<LoginResult> authenticate(String email, String password) throws SQLException {
        String query = "SELECT u.UserID, u.FullName, r.RoleName, u.Position, u.PasswordHash "
                + ACTIVE_USERS + " AND u.Email = ?";
        Optional<Account> account = Optional.empty();
        String hash = DUMMY_HASH;
        try (var connection = Database.connect(); var statement = connection.prepareStatement(query)) {
            statement.setNString(1, email);
            try (var rows = statement.executeQuery()) {
                if (rows.next()) {
                    hash = rows.getNString("PasswordHash");
                    account = read(rows);
                }
            }
        }
        if (!Passwords.matches(password, hash) || account.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new LoginResult(account.get(), PasswordResetStore.digest(hash)));
    }

    public Optional<Account> findActive(int id) throws SQLException {
        try (var connection = Database.connect();
             var statement = connection.prepareStatement("SELECT u.UserID, u.FullName, r.RoleName, u.Position "
                     + ACTIVE_USERS + " AND u.UserID = ?")) {
            statement.setInt(1, id);
            try (var rows = statement.executeQuery()) {
                return rows.next() ? read(rows) : Optional.empty();
            }
        }
    }

    public boolean registerFamily(String name, String email, String phone, String password) throws SQLException {
        return create(name, email, phone, password, "Family", null);
    }

    public boolean create(String name, String email, String phone, String password, String role, String position) throws SQLException {
        String query = """
                INSERT INTO dbo.Users (RoleID, FullName, Email, Phone, PasswordHash, Position)
                SELECT RoleID, ?, ?, ?, ?, ? FROM dbo.Roles WHERE RoleName = ?
                """;
        String hash = Passwords.hash(password);
        try (var connection = Database.connect(); var statement = connection.prepareStatement(query)) {
            statement.setNString(1, name);
            statement.setNString(2, email);
            statement.setNString(3, phone == null || phone.isEmpty() ? null : phone);
            statement.setNString(4, hash);
            statement.setNString(5, position);
            statement.setNString(6, role);
            if (statement.executeUpdate() != 1) {
                throw new SQLException("Account role is missing from dbo.Roles");
            }
            return true;
        } catch (SQLException exception) {
            if (exception.getErrorCode() == 2601 || exception.getErrorCode() == 2627) {
                return false;
            }
            throw exception;
        }
    }

    private static final String UNLINKED_RESIDENT = """
            WHERE e.UserID IS NULL AND e.Status = 'ACTIVE'
              AND EXISTS (SELECT 1 FROM dbo.ResidencyRecords r WHERE r.ElderlyID = e.ElderlyID AND r.Status = 'ACTIVE')
            """;

    public List<Map<String, Object>> unlinkedResidents() throws SQLException {
        try (var connection = Database.connect()) {
            return Jdbc.rows(connection, """
                    SELECT e.ElderlyID AS id, e.FullName AS name FROM dbo.ElderlyProfiles e
                    """ + UNLINKED_RESIDENT + " ORDER BY e.FullName, e.ElderlyID");
        }
    }

    public boolean createResident(int resident, String email, String phone, String password) throws SQLException {
        String hash = Passwords.hash(password);
        try {
            return Jdbc.transaction(connection -> {
                var profile = Jdbc.one(connection, """
                        SELECT e.FullName AS name FROM dbo.ElderlyProfiles e WITH (UPDLOCK,HOLDLOCK)
                        """ + UNLINKED_RESIDENT + " AND e.ElderlyID = ?", resident);
                if (profile.isEmpty()) {
                    throw new IllegalArgumentException("Cư dân đã có tài khoản hoặc chưa có hồ sơ lưu trú đang hoạt động.");
                }
                int user = Jdbc.insert(connection, """
                        INSERT INTO dbo.Users (RoleID, FullName, Email, Phone, PasswordHash)
                        OUTPUT inserted.UserID
                        SELECT RoleID, ?, ?, ?, ? FROM dbo.Roles WHERE RoleName = 'Elderly'
                        """, profile.get("name"), email, phone.isEmpty() ? null : phone, hash);
                Jdbc.update(connection, "UPDATE dbo.ElderlyProfiles SET UserID = ? WHERE ElderlyID = ?", user, resident);
                return true;
            });
        } catch (SQLException exception) {
            if (exception.getErrorCode() == 2601 || exception.getErrorCode() == 2627) {
                return false;
            }
            throw exception;
        }
    }


    public List<ManagedUser> managedUsers(String search) throws SQLException {
        try (var connection = Database.connect(); var statement = connection.prepareStatement("""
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

    public boolean updateStatus(int id, boolean active) throws SQLException {
        try (var connection = Database.connect(); var statement = connection.prepareStatement("""
                UPDATE u SET Status = ? FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID = u.RoleID
                WHERE u.UserID = ? AND r.RoleName <> 'Administrator' AND u.Status = ?
                """)) {
            statement.setNString(1, active ? "ACTIVE" : "LOCKED");
            statement.setInt(2, id);
            statement.setNString(3, active ? "LOCKED" : "ACTIVE");
            return statement.executeUpdate() == 1;
        }
    }

    public boolean updatePosition(int id, String position) throws SQLException {
        try (var connection = Database.connect(); var statement = connection.prepareStatement("""
                UPDATE u SET Position = ? FROM dbo.Users u JOIN dbo.Roles r ON r.RoleID = u.RoleID
                WHERE u.UserID = ? AND r.RoleName = 'Staff'
                """)) {
            statement.setNString(1, position);
            statement.setInt(2, id);
            return statement.executeUpdate() == 1;
        }
    }

    public Map<String, Object> profile(int id) throws SQLException {
        try (var connection = Database.connect()) {
            return Jdbc.one(connection, """
                    SELECT FullName AS name, Email AS email, Phone AS phone, Position AS position,
                           Specialization AS specialization FROM dbo.Users WHERE UserID=? AND Status='ACTIVE'
                    """, id);
        }
    }

    public boolean updateProfile(int id, String name, String email, String phone, String currentPassword) throws SQLException {
        try (var connection = Database.connect()) {
            var current = credential(connection, id);
            if (current.isEmpty()) {
                return false;
            }
            if (!email.equalsIgnoreCase((String) current.get("email"))
                    && !Passwords.matches(currentPassword, (String) current.get("hash"))) {
                throw new IllegalArgumentException("Nhập đúng mật khẩu hiện tại để thay đổi email đăng nhập.");
            }
            return Jdbc.update(connection, """
                    UPDATE dbo.Users SET FullName=?, Email=?, Phone=?
                    WHERE UserID=? AND Status='ACTIVE' AND Email=? AND PasswordHash=?
                    """, name, email, phone.isEmpty() ? null : phone, id, current.get("email"), current.get("hash")) == 1;
        } catch (SQLException exception) {
            if (exception.getErrorCode() == 2601 || exception.getErrorCode() == 2627) {
                throw new IllegalArgumentException("Email này đã được sử dụng.");
            }
            throw exception;
        }
    }

    public boolean changePassword(int id, String currentPassword, String newPassword) throws SQLException {
        try (var connection = Database.connect()) {
            var current = credential(connection, id);
            if (current.isEmpty() || !Passwords.matches(currentPassword, (String) current.get("hash"))) {
                return false;
            }
            return Jdbc.update(connection, """
                    UPDATE dbo.Users SET PasswordHash=? WHERE UserID=? AND Status='ACTIVE' AND PasswordHash=?
                    """, Passwords.hash(newPassword), id, current.get("hash")) == 1;
        }
    }

    private static Map<String, Object> credential(java.sql.Connection connection, int id) throws SQLException {
        return Jdbc.one(connection, """
                SELECT Email AS email, PasswordHash AS hash FROM dbo.Users WHERE UserID=? AND Status='ACTIVE'
                """, id);
    }

    public boolean sessionIsCurrent(int id, String stamp) throws SQLException {
        try (var connection = Database.connect()) {
            var credentials = credential(connection, id);
            return !credentials.isEmpty() && PasswordResetStore.digest((String) credentials.get("hash")).equals(stamp);
        }
    }

    private Optional<Account> read(ResultSet rows) throws SQLException {
        int id = rows.getInt("UserID");
        String name = rows.getNString("FullName");
        String position = rows.getNString("Position");
        return Role.fromDatabase(rows.getNString("RoleName")).map(role -> new Account(id, name, role, position));
    }
}

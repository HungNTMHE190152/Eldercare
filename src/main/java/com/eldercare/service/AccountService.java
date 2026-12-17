package com.eldercare.service;

import com.eldercare.constants.Message;
import com.eldercare.dto.LoginResult;
import com.eldercare.dto.ManagedUser;
import com.eldercare.model.Account;
import com.eldercare.repository.AccountRepository;
import com.eldercare.utils.Database;
import com.eldercare.utils.Jdbc;
import com.eldercare.utils.Passwords;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Sign-in, registration, profiles and account administration.
 */
public final class AccountService {
    /** Checked when the email is unknown, so a wrong email takes as long as a wrong password. */
    private static final String DUMMY_HASH = Passwords.hash("no-account-placeholder");
    private final AccountRepository accounts = new AccountRepository();

    /** Returns the account and its session stamp when the email and password match an active account. */
    public Optional<LoginResult> authenticate(String email, String password) throws SQLException {
        Account account = null;
        String hash = DUMMY_HASH;
        try (var connection = Database.connect()) {
            var found = accounts.findCredentialByEmail(connection, email);
            if (found.isPresent()) {
                hash = found.get().passwordHash();
                account = found.get().account();
            }
        }
        if (!Passwords.matches(password, hash) || account == null) {
            return Optional.empty();
        }
        return Optional.of(new LoginResult(account, sessionStamp(hash)));
    }

    public Optional<Account> findActive(int id) throws SQLException {
        try (var connection = Database.connect()) {
            return accounts.findActiveById(connection, id);
        }
    }

    /** Returns the current account while its sign-in credentials remain valid. */
    public Optional<Account> sessionAccount(int id, String stamp) throws SQLException {
        try (var connection = Database.connect()) {
            return accounts.findCredentialById(connection, id)
                    .filter(credential -> sessionStamp(credential.passwordHash()).equals(stamp))
                    .map(credential -> credential.account());
        }
    }

    /** Public sign-up always creates a Family account. Returns false when the email is taken. */
    public boolean registerFamily(String name, String email, String phone, String password) throws SQLException {
        return create(name, email, phone, password, "Family", null);
    }

    /** Public elderly self-registration with CCCD 12 digits; links existing unlinked ElderlyProfiles matching CCCD. */
    public boolean registerElderly(String name, String email, String phone, String citizenId, String password)
            throws SQLException {
        String hash = Passwords.hash(password);
        try {
            return Jdbc.transaction(connection -> {
                if (accounts.elderlyUserExistsByCitizenId(connection, citizenId)
                        || accounts.citizenIdExists(connection, citizenId, 0)) {
                    throw new IllegalArgumentException(Message.CCCD_TAKEN);
                }
                if (accounts.phoneExists(connection, phone, 0)) {
                    throw new IllegalArgumentException(Message.PHONE_TAKEN);
                }
                int userId = accounts.insertWithCitizenId(
                        connection, name, email, phone, citizenId, hash, "Elderly", null);
                accounts.linkElderlyProfilesByCitizenId(connection, citizenId, userId);
                return true;
            });
        } catch (SQLException exception) {
            if (Jdbc.isDuplicateKey(exception)) {
                return false;
            }
            throw exception;
        }
    }

    /** Creates an account with the given role. Returns false when the email is taken. */
    public boolean create(String name, String email, String phone, String password, String role, String position)
            throws SQLException {
        String hash = Passwords.hash(password);
        try (var connection = Database.connect()) {
            if (accounts.phoneExists(connection, phone, 0)) {
                throw new IllegalArgumentException(Message.PHONE_TAKEN);
            }
            accounts.insert(connection, name, email, phone, hash, role, position);
            return true;
        } catch (SQLException exception) {
            if (Jdbc.isDuplicateKey(exception)) {
                return false;
            }
            throw exception;
        }
    }

    public List<Map<String, Object>> unlinkedResidents() throws SQLException {
        try (var connection = Database.connect()) {
            return accounts.unlinkedResidents(connection);
        }
    }

    /** Creates an Elderly login for a checked-in resident. Returns false when the email is taken. */
    public boolean createResident(int resident, String email, String phone, String password) throws SQLException {
        String hash = Passwords.hash(password);
        try {
            return Jdbc.transaction(connection -> {
                var profile = accounts.lockUnlinkedResident(connection, resident);
                if (profile.isEmpty()) {
                    throw new IllegalArgumentException(Message.RESIDENT_NOT_LINKABLE);
                }
                if (accounts.phoneExists(connection, phone, 0)) {
                    throw new IllegalArgumentException(Message.PHONE_TAKEN);
                }
                int user = accounts.insertResidentUser(connection, profile.get("name"), email, phone, hash);
                accounts.linkResident(connection, resident, user);
                return true;
            });
        } catch (SQLException exception) {
            if (Jdbc.isDuplicateKey(exception)) {
                return false;
            }
            throw exception;
        }
    }

    public List<ManagedUser> managedUsers(String search) throws SQLException {
        try (var connection = Database.connect()) {
            return accounts.search(connection, search);
        }
    }

    public boolean updateStatus(int id, boolean active) throws SQLException {
        try (var connection = Database.connect()) {
            return accounts.updateStatus(connection, id, active);
        }
    }

    public boolean updatePosition(int id, String position) throws SQLException {
        try (var connection = Database.connect()) {
            return accounts.updatePosition(connection, id, position);
        }
    }

    public Map<String, Object> profile(int id) throws SQLException {
        try (var connection = Database.connect()) {
            return accounts.profile(connection, id);
        }
    }

    /**
     * Saves name, email, phone and citizen ID.
     * Returns false when the account changed in the meantime.
     */
    public boolean updateProfile(int id, String name, String email, String phone, String specialty, String citizenId)
            throws SQLException {
        try (var connection = Database.connect()) {
            var current = accounts.credential(connection, id);
            if (current.isEmpty()) {
                return false;
            }
            if (accounts.phoneExists(connection, phone, id)) {
                throw new IllegalArgumentException(Message.PHONE_TAKEN);
            }
            if (accounts.citizenIdExists(connection, citizenId, id)) {
                throw new IllegalArgumentException(Message.CCCD_TAKEN);
            }
            return accounts.updateProfile(connection, id, name, email, phone, specialty, citizenId,
                    current.get("email"), current.get("hash")) == 1;
        } catch (SQLException exception) {
            if (Jdbc.isDuplicateKey(exception)) {
                throw new IllegalArgumentException(Message.EMAIL_TAKEN);
            }
            throw exception;
        }
    }

    /** Returns false when the current password is wrong or the account changed in the meantime. */
    public boolean changePassword(int id, String currentPassword, String newPassword) throws SQLException {
        try (var connection = Database.connect()) {
            var current = accounts.credential(connection, id);
            if (current.isEmpty() || !Passwords.matches(currentPassword, (String) current.get("hash"))) {
                return false;
            }
            return accounts.replacePasswordHash(connection, id, Passwords.hash(newPassword), current.get("hash")) == 1;
        }
    }

    /** Value kept in the session so that a password change signs out older sessions. */
    private static String sessionStamp(String passwordHash) {
        return Passwords.digest(passwordHash);
    }
}

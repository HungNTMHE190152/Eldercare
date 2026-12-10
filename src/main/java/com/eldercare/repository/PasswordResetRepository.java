package com.eldercare.repository;

import com.eldercare.constants.Constants;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Map;

import static com.eldercare.utils.Jdbc.one;
import static com.eldercare.utils.Jdbc.update;

/**
 * SQL for dbo.PasswordResetTokens.
 */
public final class PasswordResetRepository {

    /** Locks the active account with this email. Returns id, email and hash, or an empty map. */
    public Map<String, Object> lockActiveUserByEmail(Connection connection, String email) throws SQLException {
        return one(connection, """
                SELECT UserID AS id, Email AS email, PasswordHash AS hash
                FROM dbo.Users WITH (UPDLOCK,HOLDLOCK) WHERE Status='ACTIVE' AND Email=?
                """, email);
    }

    /** True when a code was issued to this account during the last 60 seconds. */
    public boolean issuedRecently(Connection connection, int user) throws SQLException {
        return !one(connection, """
                SELECT UserID FROM dbo.PasswordResetTokens
                WHERE UserID=? AND RequestedAt>DATEADD(SECOND,-60,SYSUTCDATETIME())
                """, user).isEmpty();
    }

    public void delete(Connection connection, int user) throws SQLException {
        update(connection, "DELETE FROM dbo.PasswordResetTokens WHERE UserID=?", user);
    }

    /** Stores a code that expires after {@link Constants#OTP_VALID_MINUTES} minutes. */
    public void insert(Connection connection, int user, String tokenHash, String credentialStamp, String challengeHash)
            throws SQLException {
        update(connection, """
                INSERT INTO dbo.PasswordResetTokens (UserID,TokenHash,CredentialStamp,ChallengeHash,ExpiresAt)
                VALUES (?,?,?,?,DATEADD(MINUTE,?,SYSUTCDATETIME()))
                """, user, tokenHash, credentialStamp, challengeHash, Constants.OTP_VALID_MINUTES);
    }

    /** The unexpired code for this browser challenge with fewer than 5 failed attempts, or an empty map. */
    public Map<String, Object> findUsable(Connection connection, int user, String challengeHash) throws SQLException {
        return one(connection, """
                SELECT TokenHash AS hash, CredentialStamp AS stamp FROM dbo.PasswordResetTokens
                WHERE UserID=? AND ChallengeHash=? AND ExpiresAt>SYSUTCDATETIME() AND Attempts<5
                """, user, challengeHash);
    }

    public void addFailedAttempt(Connection connection, int user) throws SQLException {
        update(connection, "UPDATE dbo.PasswordResetTokens SET Attempts=Attempts+1 WHERE UserID=?", user);
    }
}

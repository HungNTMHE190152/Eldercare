package com.eldercare.repository;

import com.eldercare.dto.ResetDelivery;
import com.eldercare.utils.Passwords;


import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.SQLException;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;

import static com.eldercare.utils.Jdbc.one;
import static com.eldercare.utils.Jdbc.transaction;
import static com.eldercare.utils.Jdbc.update;

public final class PasswordResetStore {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String ACTIVE_CREDENTIAL = """
            SELECT UserID AS id, Email AS email, PasswordHash AS hash
            FROM dbo.Users WITH (UPDLOCK,HOLDLOCK) WHERE Status='ACTIVE' AND
            """;


    public Optional<ResetDelivery> issue(String email, String challenge) throws SQLException {
        return transaction(connection -> {
            var user = one(connection, ACTIVE_CREDENTIAL + " Email=?", email);
            if (user.isEmpty()) {
                return Optional.empty();
            }
            int id = (Integer) user.get("id");
            if (!one(connection, """
                    SELECT UserID FROM dbo.PasswordResetTokens
                    WHERE UserID=? AND RequestedAt>DATEADD(SECOND,-60,SYSUTCDATETIME())
                    """, id).isEmpty()) {
                return Optional.empty();
            }
            String code = String.format(java.util.Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
            update(connection, "DELETE FROM dbo.PasswordResetTokens WHERE UserID=?", id);
            update(connection, """
                    INSERT INTO dbo.PasswordResetTokens (UserID,TokenHash,CredentialStamp,ChallengeHash,ExpiresAt)
                    VALUES (?,?,?,?,DATEADD(MINUTE,10,SYSUTCDATETIME()))
                    """, id, digest(challenge + ":" + code), stamp(user), digest(challenge));
            return Optional.of(new ResetDelivery((String) user.get("email"), code));
        });
    }

    public boolean reset(String email, String challenge, String code, String password) throws SQLException {
        return transaction(connection -> {
            var user = one(connection, ACTIVE_CREDENTIAL + " Email=?", email);
            if (user.isEmpty()) {
                return false;
            }
            int id = (Integer) user.get("id");
            var current = one(connection, """
                    SELECT TokenHash AS hash, CredentialStamp AS stamp FROM dbo.PasswordResetTokens
                    WHERE UserID=? AND ChallengeHash=? AND ExpiresAt>SYSUTCDATETIME() AND Attempts<5
                    """, id, digest(challenge));
            if (current.isEmpty() || !stamp(user).equals(current.get("stamp"))) {
                return false;
            }
            if (!MessageDigest.isEqual(digest(challenge + ":" + code).getBytes(StandardCharsets.US_ASCII),
                    ((String) current.get("hash")).getBytes(StandardCharsets.US_ASCII))) {
                update(connection, "UPDATE dbo.PasswordResetTokens SET Attempts=Attempts+1 WHERE UserID=?", id);
                return false;
            }
            update(connection, "DELETE FROM dbo.PasswordResetTokens WHERE UserID=?", id);
            update(connection, "UPDATE dbo.Users SET PasswordHash=? WHERE UserID=?", Passwords.hash(password), id);
            return true;
        });
    }

    static String stamp(Map<String, Object> user) {
        return digest(user.get("email") + "\n" + user.get("hash"));
    }

    static String digest(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}

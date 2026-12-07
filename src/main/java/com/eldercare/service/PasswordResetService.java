package com.eldercare.service;

import com.eldercare.dto.ResetDelivery;
import com.eldercare.repository.AccountRepository;
import com.eldercare.repository.PasswordResetRepository;
import com.eldercare.utils.Passwords;
import com.eldercare.utils.ResetMailer;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.SQLException;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static com.eldercare.utils.Jdbc.transaction;

/**
 * Forgotten password: issue a 6-digit code by email and reset the password with it.
 * A code is single use, expires after 10 minutes and allows 5 wrong attempts.
 */
public final class PasswordResetService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final PasswordResetRepository tokens = new PasswordResetRepository();
    private final AccountRepository accounts = new AccountRepository();
    private final ResetMailer mailer = new ResetMailer();

    public boolean canDeliver() {
        return mailer.configured();
    }

    /** Issues a code for the email and sends it. Unknown emails are ignored without telling the caller. */
    public void deliver(String email, String challenge) throws Exception {
        var message = issue(email, challenge);
        if (message.isPresent()) {
            mailer.send(message.get());
        }
    }

    /** Creates a new code unless the email is unknown or a code was issued less than a minute ago. */
    public Optional<ResetDelivery> issue(String email, String challenge) throws SQLException {
        return transaction(connection -> {
            var user = tokens.lockActiveUserByEmail(connection, email);
            if (user.isEmpty()) {
                return Optional.empty();
            }
            int id = (Integer) user.get("id");
            if (tokens.issuedRecently(connection, id)) {
                return Optional.empty();
            }
            String code = String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
            tokens.delete(connection, id);
            tokens.insert(connection, id, Passwords.digest(challenge + ":" + code), stamp(user), Passwords.digest(challenge));
            return Optional.of(new ResetDelivery((String) user.get("email"), code));
        });
    }

    /** Sets the new password when the code matches. Returns false for a wrong, expired or used code. */
    public boolean reset(String email, String challenge, String code, String password) throws SQLException {
        return transaction(connection -> {
            var user = tokens.lockActiveUserByEmail(connection, email);
            if (user.isEmpty()) {
                return false;
            }
            int id = (Integer) user.get("id");
            var current = tokens.findUsable(connection, id, Passwords.digest(challenge));
            if (current.isEmpty() || !stamp(user).equals(current.get("stamp"))) {
                return false;
            }
            if (!MessageDigest.isEqual(Passwords.digest(challenge + ":" + code).getBytes(StandardCharsets.US_ASCII),
                    ((String) current.get("hash")).getBytes(StandardCharsets.US_ASCII))) {
                tokens.addFailedAttempt(connection, id);
                return false;
            }
            tokens.delete(connection, id);
            accounts.setPasswordHash(connection, id, Passwords.hash(password));
            return true;
        });
    }

    /** Changes when the email or password changes, which invalidates codes issued before. */
    private static String stamp(Map<String, Object> user) {
        return Passwords.digest(user.get("email") + "\n" + user.get("hash"));
    }
}

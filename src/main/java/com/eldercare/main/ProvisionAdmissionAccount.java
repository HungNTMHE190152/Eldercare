package com.eldercare.main;

import com.eldercare.constants.Constants;
import com.eldercare.service.AccountService;
import com.eldercare.utils.Validation;

import java.util.Arrays;
import java.util.Locale;

/**
 * Local bootstrap command for a database operator. This class has no HTTP mapping.
 */
public final class ProvisionAdmissionAccount {
    private ProvisionAdmissionAccount() {}

    public static void main(String[] args) throws Exception {
        String role = args.length == 1 ? switch (args[0].toLowerCase(Locale.ROOT)) {
            case "administrator" -> "Administrator";
            case "manager" -> "Manager";
            case "staff" -> "Staff";
            default -> null;
        } : null;
        if (role == null || System.console() == null) {
            System.err.println("Run in an interactive terminal with Administrator, Manager or Staff.");
            System.exit(2);
            return;
        }
        var console = System.console();
        String name = console.readLine("Full name: ").strip();
        String email = console.readLine("Email: ").strip().toLowerCase(Locale.ROOT);
        char[] password = console.readPassword("Password (8 to 128 chars, 1 uppercase, 1 special): ");
        if (password == null) {
            return;
        }
        try {
            String rawPassword = new String(password);
            if (name.isBlank() || name.length() > Constants.MAX_NAME || !Validation.isEmail(email)
                    || !Validation.isValidPassword(rawPassword)) {
                throw new IllegalArgumentException("Invalid full name, email or password.");
            }
            if (!new AccountService().create(name, email, null, rawPassword, role,
                    "Staff".equals(role) ? "Receptionist" : null)) {
                System.err.println("Email is already in use.");
                System.exit(1);
                return;
            }
            System.out.println("Account created.");
        } finally {
            Arrays.fill(password, '\0');
        }
    }
}

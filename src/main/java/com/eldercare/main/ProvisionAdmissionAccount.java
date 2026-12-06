package com.eldercare.main;

import com.eldercare.model.Account;
import com.eldercare.repository.Accounts;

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
        char[] password = console.readPassword("Password (15 to 128 characters): ");
        if (password == null) {
            return;
        }
        try {
            if (name.isBlank() || name.length() > 150 || email.length() > 254 || !email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")
                    || password.length < 15 || password.length > 128) {
                throw new IllegalArgumentException("Invalid full name, email or password length.");
            }
            if (!new Accounts().create(name, email, null, new String(password), role,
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

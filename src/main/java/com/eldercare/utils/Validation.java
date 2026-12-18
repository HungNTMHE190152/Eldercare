package com.eldercare.utils;

import com.eldercare.constants.Constants;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Objects;

/**
 * Format checks for form input. Business rules that depend on stored data belong in the service layer.
 */
public final class Validation {
    private Validation() {}

    /** Returns the value, or an empty string when the parameter is missing. */
    public static String raw(String value) {
        return Objects.toString(value, "");
    }

    /** Returns the value without surrounding spaces, or an empty string when the parameter is missing. */
    public static String trimmed(String value) {
        return raw(value).strip();
    }

    /**
     * Returns the trimmed text, or null when it is empty and optional.
     * Throws IllegalArgumentException with the given message when it is too long or required but empty.
     */
    public static String text(String value, int max, boolean required, String message) {
        String text = trimmed(value);
        if (text.length() > max || required && text.isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return text.isEmpty() ? null : text;
    }

    public static boolean isEmail(String email) {
        return email != null && email.length() <= Constants.MAX_EMAIL && !email.contains("..")
                && Constants.EMAIL.matcher(email).matches();
    }

    public static boolean isValidPassword(String password) {
        if (password == null || password.length() < Constants.MIN_PASSWORD || password.length() > Constants.MAX_PASSWORD) {
            return false;
        }
        boolean hasUpper = false;
        boolean hasSpecial = false;
        for (int i = 0; i < password.length(); i++) {
            char c = password.charAt(i);
            if (Character.isISOControl(c)) {
                return false;
            }
            if (Character.isUpperCase(c)) {
                hasUpper = true;
            } else if (!Character.isLetterOrDigit(c) && !Character.isWhitespace(c)) {
                hasSpecial = true;
            }
        }
        return hasUpper && hasSpecial;
    }

    public static boolean isPersonName(String name) {
        return name != null && Constants.PERSON_NAME.matcher(name).matches();
    }

    public static boolean isPhone(String phone) {
        return phone != null && Constants.PHONE.matcher(phone).matches();
    }

    public static boolean isOptionalPhone(String phone) {
        return phone == null || phone.isEmpty() || isPhone(phone);
    }

    /** Normalizes Vietnamese phone numbers (+84xxxxxxxxx -> 0xxxxxxxxx) for duplicate comparisons. */
    public static String normalizePhone(String phone) {
        String trimmed = trimmed(phone);
        if (trimmed.startsWith("+84") && trimmed.length() > 3) {
            return "0" + trimmed.substring(3);
        }
        return trimmed;
    }

    /** Parses a positive integer identifier, or throws IllegalArgumentException with the given message. */
    public static int positiveId(String value, String message) {
        try {
            int number = Integer.parseInt(value);
            if (number > 0) {
                return number;
            }
        } catch (NumberFormatException ignored) {
            // All invalid identifiers receive the same response.
        }
        throw new IllegalArgumentException(message);
    }

    /** Parses an ISO date (yyyy-MM-dd), or throws IllegalArgumentException with the given message. */
    public static LocalDate date(String value, String message) {
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException(message);
        }
    }

    /** Parses an ISO date and time (yyyy-MM-ddTHH:mm), or throws IllegalArgumentException with the given message. */
    public static LocalDateTime dateTime(String value, String message) {
        try {
            return LocalDateTime.parse(value);
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException(message);
        }
    }
}

package com.obliviongram.shared.util;

import java.util.regex.Pattern;

/**
 * RegEx-based strong password validator as recommended by the project specification.
 * Requires at least 8 characters including uppercase, lowercase, digit, and special symbol.
 */
public final class PasswordValidator {
    private static final Pattern STRONG_PASSWORD = Pattern.compile(
            "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9\\s]).{8,128}$"
    );

    private PasswordValidator() {
    }

    public static boolean isStrong(String password) {
        return password != null && STRONG_PASSWORD.matcher(password).matches();
    }

    public static String requirementsMessage() {
        return "Password must be 8+ characters and include uppercase, lowercase, a digit, and a symbol.";
    }
}

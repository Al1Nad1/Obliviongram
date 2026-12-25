package com.obliviongram.shared.util;

import java.util.regex.Pattern;

/**
 * RegEx validator for unique usernames and public channel/group handles.
 */
public final class UsernameValidator {
    private static final Pattern VALID_HANDLE = Pattern.compile("^[a-zA-Z][a-zA-Z0-9_]{2,31}$");

    private UsernameValidator() {
    }

    public static boolean isValid(String username) {
        return username != null && VALID_HANDLE.matcher(username.trim()).matches();
    }

    public static String normalize(String username) {
        return username == null ? "" : username.trim().toLowerCase();
    }

    public static String requirementsMessage() {
        return "Username must be 3-32 characters, start with a letter, and contain only letters, numbers, or underscores.";
    }
}

package com.protrack.util;

import java.util.regex.Pattern;

/**
 * Validation and sanitization helper for input safety and XSS protection.
 */
public class ValidationUtil {

    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,6}$"
    );

    public static boolean isValidEmail(String email) {
        if (email == null) return false;
        return EMAIL_PATTERN.matcher(email.trim()).matches();
    }

    public static boolean isStrongPassword(String password) {
        if (password == null || password.length() < 8) return false;
        return password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= PasswordHasher.MAX_PASSWORD_BYTES;
    }

    public static boolean isNotEmpty(String value) {
        return value != null && !value.trim().isEmpty();
    }

    /**
     * Contextual XML/HTML output escaping for XSS defense.
     * Converts raw text characters (&, <, >, ", ') into safe XML entities for safe JSP rendering.
     * Prevents XSS while keeping raw database records uncorrupted.
     */
    public static String escapeXml(String input) {
        if (input == null) return "";
        return input.replace("&", "&amp;")
                    .replace("<", "&lt;")
                    .replace(">", "&gt;")
                    .replace("\"", "&quot;")
                    .replace("'", "&#x27;")
                    .trim();
    }

    /**
     * Alias for escapeXml to maintain backward compatibility.
     */
    public static String sanitize(String input) {
        return escapeXml(input);
    }

    public static int parsePositiveInt(String val, int defaultVal) {
        if (val == null) return defaultVal;
        try {
            int parsed = Integer.parseInt(val.trim());
            return parsed > 0 ? parsed : defaultVal;
        } catch (NumberFormatException e) {
            return defaultVal;
        }
    }

    /**
     * Escapes SQL LIKE wildcards (%, _, \) to prevent wildcard injection in search queries.
     */
    public static String escapeLikePattern(String input) {
        if (input == null) return "";
        return input.replace("\\", "\\\\")
                    .replace("%", "\\%")
                    .replace("_", "\\_");
    }
}

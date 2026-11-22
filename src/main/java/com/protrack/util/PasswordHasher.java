package com.protrack.util;

import at.favre.lib.crypto.bcrypt.BCrypt;
import com.protrack.exception.AppException;

import java.nio.charset.StandardCharsets;

/**
 * Standard-compliant BCrypt password hashing utility using cost factor 12.
 * Backed by at.favre.lib:bcrypt for robust, open-standard OpenBSD Blowfish password hashing.
 */
public class PasswordHasher {

    public static final int BCRYPT_COST = 12;
    public static final int MAX_PASSWORD_BYTES = 72;

    /**
     * Validates raw password requirements: minimum 8 characters, maximum 72 bytes.
     * Operates strictly on raw un-trimmed password to ensure exact length bounds.
     */
    public static void validatePassword(String password) throws AppException {
        if (password == null || password.length() < 8) {
            throw new AppException("Password must be at least 8 characters long.");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new AppException("Password exceeds maximum allowed length of 72 bytes.");
        }
    }

    /**
     * Generates a modern standard BCrypt hash with cost factor 12.
     */
    public static String hash(String rawPassword) {
        if (rawPassword == null) {
            throw new IllegalArgumentException("Password cannot be null");
        }
        return BCrypt.withDefaults().hashToString(BCRYPT_COST, rawPassword.toCharArray());
    }

    /**
     * Verifies raw password against a standard BCrypt hash.
     */
    public static boolean verify(String rawPassword, String hashedPassword) {
        if (rawPassword == null || hashedPassword == null || hashedPassword.isEmpty()) {
            return false;
        }
        BCrypt.Result result = BCrypt.verifyer().verify(rawPassword.toCharArray(), hashedPassword.toCharArray());
        return result.verified;
    }

    /**
     * Verifies raw password against the legacy custom Blowfish/BCrypt implementation.
     * Retained strictly for on-login hash migration.
     */
    public static boolean checkLegacy(String rawPassword, String hashedPassword) {
        return LegacyBrokenBCrypt.checkpw(rawPassword, hashedPassword);
    }

    /**
     * Determines whether a stored hash requires upgrading to cost factor 12.
     */
    public static boolean needsRehash(String hashedPassword) {
        if (hashedPassword == null || (!hashedPassword.startsWith("$2a$") && !hashedPassword.startsWith("$2b$") && !hashedPassword.startsWith("$2y$"))) {
            return true;
        }
        String[] parts = hashedPassword.split("\\$");
        if (parts.length >= 3) {
            try {
                int cost = Integer.parseInt(parts[2]);
                return cost < BCRYPT_COST;
            } catch (NumberFormatException ignored) {
                return true;
            }
        }
        return true;
    }
}

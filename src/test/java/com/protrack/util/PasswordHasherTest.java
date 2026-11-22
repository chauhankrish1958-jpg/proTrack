package com.protrack.util;

import com.protrack.exception.AppException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

public class PasswordHasherTest {

    @Test
    @DisplayName("Standard OpenBSD BCrypt test vectors must pass verification")
    public void testStandardBCryptVectors() {
        String hash1 = "$2a$06$DCq7YPn5Rq63x1Lad4cll.TV4S6ytwfsfvkgY8jIucDrjc8deX1s.";
        String hash2 = "$2a$06$m0CrhHm10qJ3lXRY.5zDGO3rS2KdeeWLuGmsfGlMfOxih58VYVfxe";

        assertTrue(PasswordHasher.verify("", hash1),
                "Vector 1: empty string with salt $2a$06$DCq7YPn5Rq63x1Lad4cll. must verify");
        assertTrue(PasswordHasher.verify("a", hash2),
                "Vector 2: single char 'a' with salt $2a$06$m0CrhHm10qJ3lXRY.5zDGO must verify");

        // Verify wrong passwords against these standard vectors fail
        assertFalse(PasswordHasher.verify("wrong", hash1));
        assertFalse(PasswordHasher.verify("b", hash2));
    }

    @Test
    @DisplayName("Verify round-trip hashing and verification with cost 12")
    public void testRoundTripHashAndVerify() {
        String rawPassword = "CorrectHorseBatteryStaple!";
        String hashed = PasswordHasher.hash(rawPassword);

        assertNotNull(hashed);
        assertTrue(hashed.startsWith("$2a$12$") || hashed.startsWith("$2b$12$"),
                "Hash must use bcrypt cost 12: " + hashed);

        assertTrue(PasswordHasher.verify(rawPassword, hashed));
        assertFalse(PasswordHasher.verify("WrongPassword", hashed));
        assertFalse(PasswordHasher.needsRehash(hashed));
    }

    @Test
    @DisplayName("Verify password validation enforces raw length >= 8 characters and <= 72 bytes")
    public void testPasswordByteLengthValidation() {
        // Less than 8 chars
        AppException exShort = assertThrows(AppException.class, () -> {
            PasswordHasher.validatePassword("1234567");
        });
        assertTrue(exShort.getMessage().contains("at least 8 characters"));

        // Exactly 8 chars raw
        assertDoesNotThrow(() -> PasswordHasher.validatePassword("12345678"));

        // Password with spaces: checking raw, not trimmed
        assertDoesNotThrow(() -> PasswordHasher.validatePassword("   abc  "));

        // Password longer than 72 bytes
        String seventyThreeBytes = "a".repeat(73);
        assertEquals(73, seventyThreeBytes.getBytes(StandardCharsets.UTF_8).length);

        AppException exLong = assertThrows(AppException.class, () -> {
            PasswordHasher.validatePassword(seventyThreeBytes);
        });
        assertTrue(exLong.getMessage().contains("72 bytes"), "Must clearly reject passwords over 72 bytes");

        // Exactly 72 bytes
        String seventyTwoBytes = "a".repeat(72);
        assertDoesNotThrow(() -> PasswordHasher.validatePassword(seventyTwoBytes));
    }

    @Test
    @DisplayName("Verify needsRehash identifies legacy or low-cost hashes")
    public void testNeedsRehash() {
        // Cost 10 should need rehash
        assertTrue(PasswordHasher.needsRehash("$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy"));
        // Cost 06 should need rehash
        assertTrue(PasswordHasher.needsRehash("$2a$06$DCq7YPn5Rq63x1Lad4cll.TV4S6ytwfsfvkgY8jIucDrjc8deX1s."));
        // Null or invalid should need rehash
        assertTrue(PasswordHasher.needsRehash(null));
        assertTrue(PasswordHasher.needsRehash("plaintext"));
        // Cost 12 should not need rehash
        assertFalse(PasswordHasher.needsRehash("$2a$12$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy"));
    }

    @Test
    @DisplayName("Verify seed hashes for demo accounts in database.sql")
    public void testSeedHashes() {
        String adminHash = "$2a$12$MsQU/dB1CjArgXxhM0BzgOA84kqbPHzPIBqSwjZdIDzM8C1W/uFBy";
        String managerHash = "$2a$12$GX.qvvspEmolGAgz4TCqP.qv25dYVmdnbR6iARGjhe1gTinZ6dfRC";
        String memberHash = "$2a$12$7pGEgIj65ZSol8EKQlkdpecQgnV/RXwqJlCXCfLyCKXZi7a00Xp5u";

        assertTrue(PasswordHasher.verify("admin123", adminHash));
        assertTrue(PasswordHasher.verify("manager123", managerHash));
        assertTrue(PasswordHasher.verify("member123", memberHash));

        assertFalse(PasswordHasher.verify("wrongpass", adminHash));
        assertFalse(PasswordHasher.needsRehash(adminHash));
        assertFalse(PasswordHasher.needsRehash(managerHash));
        assertFalse(PasswordHasher.needsRehash(memberHash));
    }
}

package com.protrack.util;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class LoginAttemptTrackerTest {

    private LoginAttemptTracker tracker;

    @BeforeEach
    public void setup() {
        tracker = LoginAttemptTracker.getInstance();
        tracker.clear();
    }

    @Test
    @DisplayName("Verify that initial state is not locked")
    public void testInitialStateNotLocked() {
        assertFalse(tracker.isLocked("user@example.com", "127.0.0.1"));
    }

    @Test
    @DisplayName("Verify that 1 to 4 failed attempts do not lock the user")
    public void testFailedAttemptsBelowThresholdNotLocked() {
        String email = "manager@protrack.com";
        String ip = "192.168.1.10";

        for (int i = 1; i <= 4; i++) {
            tracker.recordFailedAttempt(email, ip);
            assertFalse(tracker.isLocked(email, ip), "Should not be locked after " + i + " failed attempts");
        }
    }

    @Test
    @DisplayName("Verify that the 5th failed attempt triggers account lockout")
    public void testFifthFailedAttemptLocksTracker() {
        String email = "admin@protrack.com";
        String ip = "10.0.0.1";

        for (int i = 1; i <= 4; i++) {
            tracker.recordFailedAttempt(email, ip);
        }
        assertFalse(tracker.isLocked(email, ip));

        // 5th attempt
        tracker.recordFailedAttempt(email, ip);
        assertTrue(tracker.isLocked(email, ip), "Should be locked after 5 failed attempts");
    }

    @Test
    @DisplayName("Verify that successful login resets failed attempt counter")
    public void testSuccessfulLoginResetsAttempts() {
        String email = "member@protrack.com";
        String ip = "127.0.0.1";

        tracker.recordFailedAttempt(email, ip);
        tracker.recordFailedAttempt(email, ip);
        tracker.recordFailedAttempt(email, ip);

        tracker.resetAttempts(email, ip);

        // 2 more failed attempts should not lock since counter was reset
        tracker.recordFailedAttempt(email, ip);
        tracker.recordFailedAttempt(email, ip);

        assertFalse(tracker.isLocked(email, ip));
    }

    @Test
    @DisplayName("Lockout triggers when IP threshold is reached across rotating emails")
    public void testLockTriggersOnIpThreshold() {
        String ip = "203.0.113.50";

        for (int i = 1; i <= 5; i++) {
            tracker.recordFailedAttempt("user" + i + "@example.com", ip);
        }

        // Even with a brand new, unattempted email, attempts from this IP must be blocked
        assertTrue(tracker.isLocked("brandnewuser@example.com", ip),
                "Lockout must trigger when IP threshold is reached, preventing credential stuffing");
    }

    @Test
    @DisplayName("Lockout triggers when Email threshold is reached across rotating IPs")
    public void testLockTriggersOnEmailThreshold() {
        String email = "victim@protrack.com";

        for (int i = 1; i <= 5; i++) {
            tracker.recordFailedAttempt(email, "198.51.100." + i);
        }

        // Even with a brand new, unattempted IP, attempts against this email must be blocked
        assertTrue(tracker.isLocked(email, "198.51.100.99"),
                "Lockout must trigger when Email threshold is reached, preventing distributed brute force");
    }

    @Test
    @DisplayName("Tracking locks email and IP separately: rotating does not bypass lock")
    public void testDifferentEmailOrIpIsIndependent() {
        String email1 = "user1@example.com";
        String email2 = "user2@example.com";
        String ip1 = "192.168.1.1";
        String ip2 = "192.168.1.2";

        // Lock user1 from ip1
        for (int i = 0; i < 5; i++) {
            tracker.recordFailedAttempt(email1, ip1);
        }
        assertTrue(tracker.isLocked(email1, ip1));

        // Because ip1 failed 5 times, any attempt from ip1 is locked
        assertTrue(tracker.isLocked(email2, ip1), "ip1 must be locked for any email");

        // Because user1 failed 5 times, any attempt on user1 from another IP is locked
        assertTrue(tracker.isLocked(email1, ip2), "user1 must be locked from any IP");

        // Unrelated user from unrelated IP is NOT locked
        assertFalse(tracker.isLocked(email2, ip2), "Clean email from clean IP must not be locked");
    }

    @Test
    @DisplayName("Failed attempts and locks decay/expire after the 15-minute window")
    public void testTrackerExpiresAfter15Minutes() {
        String email = "decay@protrack.com";
        String ip = "10.10.10.10";

        long t0 = 1_000_000_000L;
        // 5 failures at t0
        for (int i = 0; i < 5; i++) {
            tracker.recordFailedAttemptAt(email, ip, t0);
        }
        assertTrue(tracker.isLockedAt(email, ip, t0 + 1000)); // Still locked 1 second later

        // 15 minutes and 1 millisecond later
        long t1 = t0 + (15 * 60 * 1000L) + 1L;
        assertFalse(tracker.isLockedAt(email, ip, t1), "Lock must expire after 15 minutes");
    }

    @Test
    @DisplayName("Tracker map is strictly bounded and does not grow without limit")
    public void testTrackerBoundedDoesNotGrowWithoutLimit() {
        // Add 20,000 unique records
        for (int i = 0; i < 20_000; i++) {
            tracker.recordFailedAttempt("user" + i + "@domain.com", "10.0." + (i / 256) + "." + (i % 256));
        }

        int size = tracker.size();
        assertTrue(size <= LoginAttemptTracker.MAX_ENTRIES,
                "Tracker internal cache size (" + size + ") must not exceed bounded limit (" + LoginAttemptTracker.MAX_ENTRIES + ")");
    }
}

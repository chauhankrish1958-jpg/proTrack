package com.protrack.util;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * In-memory brute-force protection tracking failed login attempts per email and per remote IP address.
 * Attempts decay after a 15-minute sliding window, lockout lasts 15 minutes, and internal storage is bounded.
 */
public class LoginAttemptTracker {

    public static final int MAX_ATTEMPTS = 5;
    public static final long WINDOW_DURATION_MS = 15 * 60 * 1000L; // 15 minutes
    public static final long LOCK_DURATION_MS = 15 * 60 * 1000L;   // 15 minutes
    public static final int MAX_ENTRIES = 5000;

    private static final LoginAttemptTracker INSTANCE = new LoginAttemptTracker();

    private final ConcurrentMap<String, AttemptRecord> attempts = new ConcurrentHashMap<>();

    public static LoginAttemptTracker getInstance() {
        return INSTANCE;
    }

    public static class AttemptRecord {
        private final int failedCount;
        private final long firstAttemptTime;
        private final long lastAttemptTime;
        private final long lockExpiry;

        public AttemptRecord(int failedCount, long firstAttemptTime, long lastAttemptTime, long lockExpiry) {
            this.failedCount = failedCount;
            this.firstAttemptTime = firstAttemptTime;
            this.lastAttemptTime = lastAttemptTime;
            this.lockExpiry = lockExpiry;
        }

        public int getFailedCount() {
            return failedCount;
        }

        public long getFirstAttemptTime() {
            return firstAttemptTime;
        }

        public long getLastAttemptTime() {
            return lastAttemptTime;
        }

        public long getLockExpiry() {
            return lockExpiry;
        }
    }

    private String emailKey(String email) {
        return (email != null && !email.trim().isEmpty()) ? "email:" + email.trim().toLowerCase() : null;
    }

    private String ipKey(String ip) {
        return (ip != null && !ip.trim().isEmpty()) ? "ip:" + ip.trim() : null;
    }

    private boolean isKeyLocked(String key, long now) {
        if (key == null) {
            return false;
        }
        AttemptRecord record = attempts.get(key);
        if (record == null) {
            return false;
        }
        if (record.lockExpiry > now) {
            return true;
        }
        // Lock expired or window expired: clean up on access
        if (record.lockExpiry > 0 || (now - record.firstAttemptTime) > WINDOW_DURATION_MS) {
            attempts.remove(key, record);
        }
        return false;
    }

    /**
     * Checks if either the email OR the IP address is currently locked out.
     */
    public boolean isLocked(String email, String ip) {
        return isLockedAt(email, ip, System.currentTimeMillis());
    }

    public boolean isLockedAt(String email, String ip, long now) {
        evictIfOverCapacity(now);
        boolean emailLocked = isKeyLocked(emailKey(email), now);
        boolean ipLocked = isKeyLocked(ipKey(ip), now);
        return emailLocked || ipLocked;
    }

    private void recordKeyFailure(String key, long now) {
        if (key == null) {
            return;
        }
        attempts.compute(key, (k, record) -> {
            if (record == null) {
                return new AttemptRecord(1, now, now, 0L);
            }
            // Already locked and lock hasn't expired yet
            if (record.lockExpiry > now) {
                return record;
            }
            // Window has expired since first attempt: reset counter to 1
            if ((now - record.firstAttemptTime) > WINDOW_DURATION_MS || (record.lockExpiry > 0 && record.lockExpiry <= now)) {
                return new AttemptRecord(1, now, now, 0L);
            }
            int newCount = record.failedCount + 1;
            long newExpiry = (newCount >= MAX_ATTEMPTS) ? (now + LOCK_DURATION_MS) : 0L;
            return new AttemptRecord(newCount, record.firstAttemptTime, now, newExpiry);
        });
    }

    /**
     * Records a failed login attempt for the specified email and remote IP separately.
     */
    public void recordFailedAttempt(String email, String ip) {
        recordFailedAttemptAt(email, ip, System.currentTimeMillis());
    }

    public void recordFailedAttemptAt(String email, String ip, long now) {
        recordKeyFailure(emailKey(email), now);
        recordKeyFailure(ipKey(ip), now);
        evictIfOverCapacity(now);
    }

    /**
     * Resets failed attempts upon a successful login for both the email and the IP.
     */
    public void resetAttempts(String email, String ip) {
        String ek = emailKey(email);
        if (ek != null) {
            attempts.remove(ek);
        }
        String ik = ipKey(ip);
        if (ik != null) {
            attempts.remove(ik);
        }
    }

    /**
     * Evicts expired records and caps the internal cache to MAX_ENTRIES.
     */
    private synchronized void evictIfOverCapacity(long now) {
        if (attempts.size() <= MAX_ENTRIES) {
            return;
        }
        // 1. Remove expired entries
        attempts.entrySet().removeIf(entry -> {
            AttemptRecord r = entry.getValue();
            return (r.lockExpiry > 0 && r.lockExpiry <= now) || ((now - r.firstAttemptTime) > WINDOW_DURATION_MS);
        });

        // 2. If still over capacity, remove oldest by lastAttemptTime
        if (attempts.size() > MAX_ENTRIES) {
            int toRemove = attempts.size() - MAX_ENTRIES + 100;
            List<Map.Entry<String, AttemptRecord>> sorted = new ArrayList<>(attempts.entrySet());
            sorted.sort(Comparator.comparingLong(e -> e.getValue().getLastAttemptTime()));
            for (int i = 0; i < Math.min(toRemove, sorted.size()); i++) {
                attempts.remove(sorted.get(i).getKey());
            }
        }
    }

    public int size() {
        return attempts.size();
    }

    /**
     * Clears all attempt tracking records (used for test setup).
     */
    public void clear() {
        attempts.clear();
    }
}

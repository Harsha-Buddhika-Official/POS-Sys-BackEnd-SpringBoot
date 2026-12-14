package com.pos.backend.auth;

import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class LoginAttemptService {

    private static final int MAX_FAILURES = 5;
    private static final Duration LOCK_DURATION = Duration.ofMinutes(15); //lock for 15 minutes after 5 failed attempts
    private static final int CLEANUP_THRESHOLD = 10_000;

    // Represents a failed login attempt for a user
    private record Attempt(int failures, Instant lastFailure, Instant lockedUntil) {
        boolean isStale(Instant now) {
            Instant expiry = (lockedUntil != null) ? lockedUntil : lastFailure.plus(LOCK_DURATION);
            return now.isAfter(expiry);
        }
    }

    private final ConcurrentHashMap<String, Attempt> attempts = new ConcurrentHashMap<>();

    //checks if the user is blocked due to too many failed login attempts
    public boolean isBlocked(String username) {
        Attempt attempt = attempts.get(key(username));
        return attempt != null && attempt.lockedUntil() != null
                && Instant.now().isBefore(attempt.lockedUntil());
    }

    //records a failed login attempt for the user
    public void recordFailure(String username) {
        Instant now = Instant.now();
        if (attempts.size() > CLEANUP_THRESHOLD) {
            attempts.entrySet().removeIf(e -> e.getValue().isStale(now));   // bound memory use
        }
        attempts.compute(key(username), (k, current) -> {
            Attempt base = (current == null || current.isStale(now)) ? null : current;
            int failures = (base == null ? 0 : base.failures()) + 1;
            Instant lockedUntil = (failures >= MAX_FAILURES) ? now.plus(LOCK_DURATION) : null;
            return new Attempt(failures, now, lockedUntil);
        });
    }

    public void recordSuccess(String username) {
        attempts.remove(key(username));
    }

    // Also applied to usernames that don't exist, so the lock never reveals whether an account exists
    private String key(String username) {
        return username.trim().toLowerCase(Locale.ROOT);
    }
}
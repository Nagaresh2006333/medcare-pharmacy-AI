package com.example.medcare.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory sliding-window rate limiter for password reset endpoints.
 * Tracks IP keys and hashed email keys identically whether or not an account exists,
 * preventing account enumeration via HTTP 429 responses.
 */
@Component
public class PasswordResetRateLimiter {

    private final int maxPerIp;
    private final int maxPerEmail;
    private final Duration window;

    private final ConcurrentHashMap<String, Deque<Instant>> ipBuckets = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Deque<Instant>> emailBuckets = new ConcurrentHashMap<>();

    public PasswordResetRateLimiter(
            @Value("${medcare.password-reset.rate-limit-per-ip:5}") int maxPerIp,
            @Value("${medcare.password-reset.rate-limit-per-email:3}") int maxPerEmail,
            @Value("${medcare.password-reset.rate-limit-window-minutes:15}") long windowMinutes) {
        this.maxPerIp = Math.max(1, maxPerIp);
        this.maxPerEmail = Math.max(1, maxPerEmail);
        this.window = Duration.ofMinutes(Math.max(1, windowMinutes));
    }

    public boolean allowForgotRequest(String clientIp, String emailHash) {
        Instant now = Instant.now();
        boolean ipAllowed = consume(ipBuckets, safeKey(clientIp), maxPerIp, now);
        boolean emailAllowed = consume(emailBuckets, safeKey(emailHash), maxPerEmail, now);
        cleanupIfLarge(ipBuckets, now);
        cleanupIfLarge(emailBuckets, now);
        return ipAllowed && emailAllowed;
    }

    public boolean allowResetAttempt(String clientIp) {
        Instant now = Instant.now();
        boolean allowed = consume(ipBuckets, "reset:" + safeKey(clientIp), maxPerIp * 2, now);
        cleanupIfLarge(ipBuckets, now);
        return allowed;
    }

    public void clearAll() {
        ipBuckets.clear();
        emailBuckets.clear();
    }

    private boolean consume(ConcurrentHashMap<String, Deque<Instant>> buckets, String key, int maxAllowed, Instant now) {
        Instant cutoff = now.minus(window);
        Deque<Instant> timestamps = buckets.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst().isBefore(cutoff)) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= maxAllowed) {
                return false;
            }
            timestamps.addLast(now);
            return true;
        }
    }

    private void cleanupIfLarge(ConcurrentHashMap<String, Deque<Instant>> buckets, Instant now) {
        if (buckets.size() <= 5000) {
            return;
        }
        Instant cutoff = now.minus(window);
        buckets.entrySet().removeIf(entry -> {
            Deque<Instant> q = entry.getValue();
            synchronized (q) {
                while (!q.isEmpty() && q.peekFirst().isBefore(cutoff)) {
                    q.pollFirst();
                }
                return q.isEmpty();
            }
        });
    }

    private String safeKey(String key) {
        return (key == null || key.isBlank()) ? "unknown" : key.trim();
    }
}

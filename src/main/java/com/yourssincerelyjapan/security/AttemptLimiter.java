package com.yourssincerelyjapan.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Counts attempts per key (an email address or an IP address) in a sliding time window, and says when a key
 * has had too many. Kept in memory: a restart clears it, which is fine for slowing down password guessing
 * and email flooding.
 */
public class AttemptLimiter {

    /** Above this many keys, entries with no recent attempts are dropped, so memory stays small. */
    private static final int PRUNE_ABOVE = 10_000;

    private final int maxAttempts;
    private final Duration window;
    private final Clock clock;
    private final Map<String, Deque<Instant>> attempts = new ConcurrentHashMap<>();

    public AttemptLimiter(int maxAttempts, Duration window) {
        this(maxAttempts, window, Clock.systemUTC());
    }

    AttemptLimiter(int maxAttempts, Duration window, Clock clock) {
        this.maxAttempts = maxAttempts;
        this.window = window;
        this.clock = clock;
    }

    /** True when the key has used up its attempts in the current window. */
    public boolean isBlocked(String key) {
        if (key == null || key.isBlank()) {
            return false;
        }
        final Deque<Instant> times = this.attempts.get(normalize(key));
        if (times == null) {
            return false;
        }
        synchronized (times) {
            dropOld(times);
            return times.size() >= this.maxAttempts;
        }
    }

    public void record(String key) {
        if (key == null || key.isBlank()) {
            return;
        }
        if (this.attempts.size() > PRUNE_ABOVE) {
            this.prune();
        }
        final Deque<Instant> times = this.attempts.computeIfAbsent(normalize(key), k -> new ArrayDeque<>());
        synchronized (times) {
            dropOld(times);
            times.addLast(this.clock.instant());
        }
    }

    /** Forgets the key's attempts, e.g. after a successful sign-in. */
    public void reset(String key) {
        if (key != null) {
            this.attempts.remove(normalize(key));
        }
    }

    public Duration getWindow() {
        return this.window;
    }

    private void dropOld(Deque<Instant> times) {
        final Instant cutoff = this.clock.instant().minus(this.window);
        while (!times.isEmpty() && !times.peekFirst().isAfter(cutoff)) {
            times.pollFirst();
        }
    }

    private void prune() {
        this.attempts.entrySet().removeIf(entry -> {
            synchronized (entry.getValue()) {
                dropOld(entry.getValue());
                return entry.getValue().isEmpty();
            }
        });
    }

    private static String normalize(String key) {
        return key.trim().toLowerCase(Locale.ROOT);
    }
}

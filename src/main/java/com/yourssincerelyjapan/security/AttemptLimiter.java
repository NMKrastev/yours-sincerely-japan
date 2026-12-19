package com.yourssincerelyjapan.security;

import com.yourssincerelyjapan.utils.SecretTokens;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Counts attempts per key (an email address or an IP address) in a sliding time window, and says when a key
 * has had too many. Kept in memory: a restart clears it, which is fine for slowing down password guessing
 * and email flooding.
 */
public class AttemptLimiter {

    /** Above this many keys, entries with no recent attempts are dropped, so memory stays small. */
    private static final int PRUNE_ABOVE = 10_000;

    private static final int MAX_KEY_LENGTH = 255;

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
        this.attempts.compute(normalize(key), (k, known) -> {
            final Deque<Instant> times = known == null ? new ArrayDeque<>() : known;
            synchronized (times) {
                dropOld(times);
                times.addLast(this.clock.instant());
            }
            return times;
        });
    }

    /**
     * Records an attempt only if the key has some left, in one step: requests sent at the same moment can't all
     * slip through between a check and a record. True when it was recorded.
     */
    public boolean tryRecord(String key) {
        if (key == null || key.isBlank()) {
            return true;
        }
        if (this.attempts.size() > PRUNE_ABOVE) {
            this.prune();
        }
        final boolean[] recorded = {false};
        this.attempts.compute(normalize(key), (k, known) -> {
            final Deque<Instant> times = known == null ? new ArrayDeque<>() : known;
            synchronized (times) {
                dropOld(times);
                if (times.size() < this.maxAttempts) {
                    times.addLast(this.clock.instant());
                    recorded[0] = true;
                }
            }
            return times;
        });
        return recorded[0];
    }

    /** Takes back one attempt that turned out not to count. */
    public void giveBack(String key) {
        if (key == null || key.isBlank()) {
            return;
        }
        this.attempts.computeIfPresent(normalize(key), (k, times) -> {
            synchronized (times) {
                times.pollLast();
                return times.isEmpty() ? null : times;
            }
        });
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

    /** Forgets every key with no attempts in the current window. */
    void prune() {
        // Key by key, so an attempt recorded at the same moment isn't lost.
        this.attempts.keySet().forEach(key -> this.attempts.computeIfPresent(key, (k, times) -> {
            synchronized (times) {
                dropOld(times);
                return times.isEmpty() ? null : times;
            }
        }));
    }

    Set<String> keys() {
        return this.attempts.keySet();
    }

    int size() {
        return this.attempts.size();
    }

    private static String normalize(String key) {
        final String normal = key.trim().toLowerCase(Locale.ROOT);
        // Longer than any real email: only its hash is kept, so made-up ones can't fill the memory.
        return normal.length() > MAX_KEY_LENGTH ? SecretTokens.hash(normal) : normal;
    }
}

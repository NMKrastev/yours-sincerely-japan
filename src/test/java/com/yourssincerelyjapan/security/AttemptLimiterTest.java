package com.yourssincerelyjapan.security;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class AttemptLimiterTest {

    /** A clock the test can move forward. */
    private static final class MovableClock extends Clock {
        private Instant now = Instant.parse("2026-12-12T10:00:00Z");
        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
        void advance(Duration d) { now = now.plus(d); }
    }

    private final MovableClock clock = new MovableClock();
    private final AttemptLimiter limiter = new AttemptLimiter(3, Duration.ofMinutes(15), clock);

    @Test
    void blocksAfterTheLimitAndIgnoresCase() {
        limiter.record("anna@test.bg");
        limiter.record("Anna@Test.bg");
        assertThat(limiter.isBlocked("anna@test.bg")).isFalse();
        limiter.record(" ANNA@test.bg ");
        assertThat(limiter.isBlocked("anna@test.bg")).isTrue();
        assertThat(limiter.isBlocked("someone@test.bg")).isFalse();
    }

    @Test
    void oldAttemptsExpireWithTheWindow() {
        limiter.record("1.2.3.4");
        limiter.record("1.2.3.4");
        clock.advance(Duration.ofMinutes(10));
        limiter.record("1.2.3.4");
        assertThat(limiter.isBlocked("1.2.3.4")).isTrue();

        clock.advance(Duration.ofMinutes(6));
        assertThat(limiter.isBlocked("1.2.3.4")).isFalse();
    }

    @Test
    void resetForgetsAKey() {
        limiter.record("k");
        limiter.record("k");
        limiter.record("k");
        limiter.reset("K");
        assertThat(limiter.isBlocked("k")).isFalse();
    }

    @Test
    void missingKeysAreNeverBlocked() {
        limiter.record(null);
        limiter.record(" ");
        assertThat(limiter.isBlocked(null)).isFalse();
        assertThat(limiter.isBlocked("")).isFalse();
    }
}

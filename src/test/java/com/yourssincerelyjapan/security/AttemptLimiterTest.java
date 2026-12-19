package com.yourssincerelyjapan.security;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;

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
    void pruningForgetsOnlyKeysWithNoRecentAttempts() {
        limiter.record("1.2.3.4");
        limiter.record("5.6.7.8");
        clock.advance(Duration.ofMinutes(10));
        limiter.record("5.6.7.8");
        limiter.record("5.6.7.8");
        limiter.prune();
        assertThat(limiter.size()).isEqualTo(2);
        assertThat(limiter.isBlocked("5.6.7.8")).isTrue();

        clock.advance(Duration.ofMinutes(6));
        limiter.prune();
        assertThat(limiter.size()).isEqualTo(1);

        clock.advance(Duration.ofMinutes(10));
        limiter.prune();
        assertThat(limiter.size()).isZero();
    }

    @Test
    void noAttemptIsLostWhilePruning() {
        final AttemptLimiter many = new AttemptLimiter(20_000, Duration.ofMinutes(15), clock);
        final CompletableFuture<Void> pruning = CompletableFuture.runAsync(() -> {
            for (int i = 0; i < 20_000; i++) {
                many.prune();
            }
        });
        IntStream.range(0, 20_000).parallel().forEach(i -> many.record("1.2.3.4"));
        pruning.join();
        assertThat(many.isBlocked("1.2.3.4")).isTrue();
    }

    @Test
    void aVeryLongKeyIsCountedButNotKept() {
        final String tooLong = "a".repeat(900_000) + "@test.bg";
        for (int i = 0; i < 3; i++) {
            limiter.record(tooLong);
        }
        assertThat(limiter.isBlocked(tooLong.toUpperCase())).isTrue();
        assertThat(limiter.isBlocked("b" + tooLong)).isFalse();
        assertThat(limiter.keys()).allMatch(key -> key.length() <= 255);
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
    void oneAttemptCanBeTakenBack() {
        for (int i = 0; i < 3; i++) {
            assertThat(limiter.tryRecord("k")).isTrue();
        }
        limiter.giveBack("K ");
        assertThat(limiter.tryRecord("k")).isTrue();
        assertThat(limiter.tryRecord("k")).isFalse();

        limiter.tryRecord("once");
        limiter.giveBack("once");
        limiter.giveBack("once");
        limiter.giveBack(null);
        assertThat(limiter.size()).isEqualTo(1);
    }

    @Test
    void missingKeysAreNeverBlocked() {
        limiter.record(null);
        limiter.record(" ");
        assertThat(limiter.isBlocked(null)).isFalse();
        assertThat(limiter.isBlocked("")).isFalse();
    }

    @Test
    void requestsSentAtTheSameMomentGetExactlyTheAttemptsLeft() throws Exception {
        final AttemptLimiter limiter = new AttemptLimiter(10, java.time.Duration.ofDays(1));
        final var pool = java.util.concurrent.Executors.newFixedThreadPool(16);
        final var start = new java.util.concurrent.CountDownLatch(1);
        final var allowed = new java.util.concurrent.atomic.AtomicInteger();
        try {
            final var done = new java.util.ArrayList<java.util.concurrent.Future<?>>();
            for (int i = 0; i < 64; i++) {
                done.add(pool.submit(() -> {
                    start.await();
                    if (limiter.tryRecord("writer@test.bg")) {
                        allowed.incrementAndGet();
                    }
                    return null;
                }));
            }
            start.countDown();
            for (var task : done) {
                task.get();
            }
        } finally {
            pool.shutdownNow();
        }

        org.assertj.core.api.Assertions.assertThat(allowed.get()).isEqualTo(10);
        org.assertj.core.api.Assertions.assertThat(limiter.isBlocked("writer@test.bg")).isTrue();
    }
}

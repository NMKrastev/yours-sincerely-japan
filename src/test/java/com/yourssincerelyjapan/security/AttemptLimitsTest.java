package com.yourssincerelyjapan.security;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntPredicate;

import static org.assertj.core.api.Assertions.assertThat;

class AttemptLimitsTest {

    /** A limit missing from the list would remember IP addresses longer than the privacy policy says. */
    @Test
    void everyLimitForgetsOldAttempts() {

        final AttemptLimits limits = limits();
        final long limiters = Arrays.stream(AttemptLimits.class.getDeclaredFields())
                .filter(field -> field.getType() == AttemptLimiter.class).count();

        assertThat(limits.all()).hasSize((int) limiters).doesNotHaveDuplicates();
    }

    private static AttemptLimits limits() {
        return new AttemptLimits(5, 20, 3, 10, 10, 5, 50, 30, 10, 20, 5, 5, 10, 20);
    }

    /** How many of 64 tries sent at the same moment are let through. */
    private static int atTheSameMoment(IntPredicate attempt) throws Exception {
        final CountDownLatch start = new CountDownLatch(1);
        final List<Future<Boolean>> answers = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(64)) {
            for (int i = 0; i < 64; i++) {
                final int number = i;
                answers.add(pool.submit(() -> {
                    start.await();
                    return attempt.test(number);
                }));
            }
            start.countDown();
            int allowed = 0;
            for (Future<Boolean> answer : answers) {
                allowed += answer.get() ? 1 : 0;
            }
            return allowed;
        }
    }

    @Test
    void triesSentAtTheSameMomentDoNotPassTheLimits() throws Exception {
        final AttemptLimits limits = limits();

        assertThat(atTheSameMoment(i -> limits.trySignIn("owner@test.bg", "10.0.0." + i))).isEqualTo(5);
        assertThat(atTheSameMoment(i -> limits.trySignIn("guess" + i + "@test.bg", "10.0.1.1"))).isEqualTo(20);
        assertThat(atTheSameMoment(i -> limits.trySignInOfKnownBrowser("browser", "10.0.2.1"))).isEqualTo(5);
        assertThat(atTheSameMoment(i -> limits.tryOwnPassword(1L))).isEqualTo(5);
        assertThat(atTheSameMoment(i -> limits.tryResetRequest("owner@test.bg", "10.0.3." + i))).isEqualTo(3);
        assertThat(atTheSameMoment(i -> limits.tryReport("10.0.4.1"))).isEqualTo(10);
        assertThat(atTheSameMoment(i -> limits.tryContact("10.0.5." + i))).isEqualTo(50);
    }

    @Test
    void emailsAboutCommentsAreOnePerMemberUntilSeenAndAHundredForEverybody() throws Exception {
        final AttemptLimits limits = limits();

        assertThat(atTheSameMoment(i -> limits.tryCommentEmail(1L))).isEqualTo(1);
        limits.notificationsSeen(1L);
        assertThat(limits.tryCommentEmail(1L)).isTrue();
        assertThat(limits.tryCommentEmail(1L)).isFalse();

        assertThat(atTheSameMoment(i -> limits.tryCommentEmail(100L + i))).isEqualTo(64);
        assertThat(atTheSameMoment(i -> limits.tryCommentEmail(200L + i))).isEqualTo(34);
    }

    @Test
    void aRefusedTryUsesUpNothing() {
        final AttemptLimits limits = limits();
        for (int i = 0; i < 5; i++) {
            limits.trySignIn("owner@test.bg", "10.0.0.1");
        }
        for (int i = 0; i < 30; i++) {
            assertThat(limits.trySignIn("owner@test.bg", "10.0.0.2")).isFalse();
        }
        assertThat(limits.trySignIn("other@test.bg", "10.0.0.2")).isTrue();
    }

    @Test
    void signingInManyTimesFromOneConnectionIsNoProblem() {
        final AttemptLimits limits = limits();
        for (int i = 0; i < 50; i++) {
            assertThat(limits.trySignIn("member" + i + "@test.bg", "10.0.0.1")).isTrue();
            limits.signedIn("member" + i + "@test.bg", "10.0.0.1");
        }
    }
}

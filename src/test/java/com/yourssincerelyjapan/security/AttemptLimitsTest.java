package com.yourssincerelyjapan.security;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class AttemptLimitsTest {

    /** A limit missing from the list would remember IP addresses longer than the privacy policy says. */
    @Test
    void everyLimitForgetsOldAttempts() {

        final AttemptLimits limits = new AttemptLimits(5, 20, 3, 10, 10, 5, 50, 30, 10, 20, 5, 5, 10, 20);
        final long limiters = Arrays.stream(AttemptLimits.class.getDeclaredFields())
                .filter(field -> field.getType() == AttemptLimiter.class).count();

        assertThat(limits.all()).hasSize((int) limiters).doesNotHaveDuplicates();
    }
}

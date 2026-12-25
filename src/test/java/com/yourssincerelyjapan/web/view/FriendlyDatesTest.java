package com.yourssincerelyjapan.web.view;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

class FriendlyDatesTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 11, 19, 30);
    private static final ZoneId ZONE = ZoneId.of("Europe/Sofia");
    private final FriendlyDates dates = new FriendlyDates(Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE));

    @Test
    void recentTimesAreRelative() {
        assertThat(dates.relative(NOW.minusSeconds(20))).isEqualTo("just now");
        assertThat(dates.relative(NOW.minusMinutes(1))).isEqualTo("1 minute ago");
        assertThat(dates.relative(NOW.minusMinutes(45))).isEqualTo("45 minutes ago");
        assertThat(dates.relative(NOW.minusHours(1))).isEqualTo("1 hour ago");
        assertThat(dates.relative(NOW.minusHours(5))).isEqualTo("5 hours ago");
    }

    @Test
    void daysCountByCalendarDay() {
        assertThat(dates.relative(LocalDateTime.of(2026, 12, 10, 23, 50))).isEqualTo("yesterday");
        assertThat(dates.relative(NOW.minusDays(3))).isEqualTo("3 days ago");
        assertThat(dates.relative(NOW.minusDays(6))).isEqualTo("6 days ago");
    }

    @Test
    void olderDatesShowTheDayAndMonth() {
        assertThat(dates.relative(NOW.minusDays(7))).isEqualTo("4 Dec");
        assertThat(dates.relative(LocalDateTime.of(2026, 3, 1, 8, 0))).isEqualTo("1 Mar");
        assertThat(dates.relative(LocalDateTime.of(2025, 12, 1, 8, 0))).isEqualTo("1 Dec 2025");
    }

    @Test
    void futureAndMissingDatesAreSafe() {
        assertThat(dates.relative(NOW.plusMinutes(5))).isEqualTo("just now");
        assertThat(dates.relative(null)).isEmpty();
        assertThat(dates.full(null)).isEmpty();
    }

    @Test
    void fullAndMachineFormats() {
        assertThat(dates.full(NOW)).isEqualTo("11 December 2026, 19:30");
        assertThat(dates.machine(NOW)).isEqualTo("2026-12-11T19:30");
        assertThat(dates.day(NOW)).isEqualTo("11 Dec 2026");
    }
}

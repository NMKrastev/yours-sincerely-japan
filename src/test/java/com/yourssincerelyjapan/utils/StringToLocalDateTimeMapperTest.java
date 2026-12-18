package com.yourssincerelyjapan.utils;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class StringToLocalDateTimeMapperTest {

    private final StringToLocalDateTimeMapper mapper = new StringToLocalDateTimeMapper();

    @Test
    void newsTimesInUtcAreMovedToTheServersTimeZone() {
        final LocalDateTime expected = LocalDateTime.of(2023, 1, 1, 12, 34, 56)
                .atOffset(ZoneOffset.UTC).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();

        assertThat(this.mapper.convertToLocalDateTime("2023-01-01 12:34:56")).isEqualTo(expected);
    }

    @Test
    void inSofiaANewsTimeIsTwoHoursLaterInWinterAndThreeInSummer() {
        final ZoneId sofia = ZoneId.of("Europe/Sofia");
        assertThat(StringToLocalDateTimeMapper.convert("2026-12-18 08:00:00", sofia))
                .isEqualTo(LocalDateTime.of(2026, 12, 18, 10, 0));
        assertThat(StringToLocalDateTimeMapper.convert("2026-07-01 08:00:00", sofia))
                .isEqualTo(LocalDateTime.of(2026, 7, 1, 11, 0));
    }

    @Test
    void aMissingOrOddDateGivesNothingInsteadOfAnError() {
        assertThat(this.mapper.convertToLocalDateTime(null)).isNull();
        assertThat(this.mapper.convertToLocalDateTime("  ")).isNull();
        assertThat(this.mapper.convertToLocalDateTime("2023-01-01")).isNull();
        assertThat(this.mapper.convertToLocalDateTime("yesterday")).isNull();
    }
}

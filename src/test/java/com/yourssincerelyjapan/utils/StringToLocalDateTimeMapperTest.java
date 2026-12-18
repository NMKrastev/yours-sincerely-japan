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
    void aMissingOrOddDateGivesNothingInsteadOfAnError() {
        assertThat(this.mapper.convertToLocalDateTime(null)).isNull();
        assertThat(this.mapper.convertToLocalDateTime("  ")).isNull();
        assertThat(this.mapper.convertToLocalDateTime("2023-01-01")).isNull();
        assertThat(this.mapper.convertToLocalDateTime("yesterday")).isNull();
    }
}

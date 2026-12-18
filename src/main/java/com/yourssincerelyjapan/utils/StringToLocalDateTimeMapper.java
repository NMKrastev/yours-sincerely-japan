package com.yourssincerelyjapan.utils;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;

@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class StringToLocalDateTimeMapper {

    /**
     * NewsData gives times like "2026-12-18 08:00:00" in UTC; the site keeps times in the server's own time zone
     * (Sofia), so they are moved to it. A missing or odd date gives null instead of stopping the whole batch.
     */
    @StringToLocalDateTimeMapping
    public LocalDateTime convertToLocalDateTime(String value) {

        return convert(value, ZoneId.systemDefault());
    }

    static LocalDateTime convert(String value, ZoneId zone) {

        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            final LocalDateTime utc = LocalDateTime.parse(value.strip().replaceFirst("\\s+", "T"));
            return utc.atOffset(ZoneOffset.UTC).atZoneSameInstant(zone).toLocalDateTime();
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}

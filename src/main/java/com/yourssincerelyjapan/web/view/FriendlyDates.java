package com.yourssincerelyjapan.web.view;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

/**
 * Human-friendly dates for the pages, used as {@code ${@friendlyDates.relative(date)}} in templates:
 * "just now", "5 minutes ago", "yesterday", "3 days ago", then "11 Dec" or "11 Dec 2025".
 */
@Component("friendlyDates")
public class FriendlyDates {

    private static final DateTimeFormatter THIS_YEAR = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);
    private static final DateTimeFormatter OTHER_YEAR = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter FULL = DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", Locale.ENGLISH);
    private static final DateTimeFormatter MACHINE = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");

    private final Clock clock;

    public FriendlyDates() {
        this(Clock.systemDefaultZone());
    }

    FriendlyDates(Clock clock) {
        this.clock = clock;
    }

    public String relative(LocalDateTime date) {

        if (date == null) {
            return "";
        }

        final LocalDateTime now = LocalDateTime.now(this.clock);
        final Duration ago = Duration.between(date, now);

        if (ago.isNegative() || ago.toMinutes() < 1) {
            return "just now";
        }
        if (ago.toMinutes() < 60) {
            return plural(ago.toMinutes(), "minute") + " ago";
        }

        final long days = ChronoUnit.DAYS.between(date.toLocalDate(), now.toLocalDate());

        if (days == 0) {
            return plural(ago.toHours(), "hour") + " ago";
        }
        if (days == 1) {
            return "yesterday";
        }
        if (days < 7) {
            return days + " days ago";
        }

        final LocalDate today = now.toLocalDate();
        return (date.getYear() == today.getYear() ? THIS_YEAR : OTHER_YEAR).format(date);
    }

    /** For the hover title, e.g. "11 December 2026, 19:05". */
    public String full(LocalDateTime date) {
        return date == null ? "" : FULL.format(date);
    }

    /** E.g. "11 Dec 2026". */
    public String day(LocalDateTime date) {
        return date == null ? "" : OTHER_YEAR.format(date);
    }

    /** For the {@code datetime} attribute of a {@code <time>} element. */
    public String machine(LocalDateTime date) {
        return date == null ? "" : MACHINE.format(date);
    }

    private static String plural(long amount, String unit) {
        return amount + " " + unit + (amount == 1 ? "" : "s");
    }
}

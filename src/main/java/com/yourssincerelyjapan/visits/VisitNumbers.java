package com.yourssincerelyjapan.visits;

import com.yourssincerelyjapan.repository.DailyVisitsRepository;
import com.yourssincerelyjapan.repository.StoryVisitsRepository;
import com.yourssincerelyjapan.repository.StoryVisitsRepository.StoryTotal;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The visit counts for the admin page. */
@Service
public class VisitNumbers {

    private final VisitCounter visitCounter;
    private final StoryVisitsRepository storyVisits;
    private final DailyVisitsRepository dailyVisits;

    public VisitNumbers(VisitCounter visitCounter, StoryVisitsRepository storyVisits, DailyVisitsRepository dailyVisits) {

        this.visitCounter = visitCounter;
        this.storyVisits = storyVisits;
        this.dailyVisits = dailyVisits;
    }

    /** The stories opened in the last days, today included, the most visitors first. */
    public List<StoryTotal> stories(int days) {

        this.visitCounter.save();
        return this.storyVisits.findStoriesSince(since(days));
    }

    /** Each of the last days, today first, for all stories together. */
    public List<Day> days(int days) {

        this.visitCounter.save();
        final Map<LocalDate, Day> counted = new HashMap<>();
        this.dailyVisits.findByDateGreaterThanEqual(since(days))
                .forEach(day -> counted.put(day.getDate(), new Day(day.getDate(), day.getOpened(), day.getVisitors())));
        return everyDay(days, counted);
    }

    /** Each of the last days, today first, for one story. */
    public List<Day> days(int days, Long storyId) {

        this.visitCounter.save();
        final Map<LocalDate, Day> counted = new HashMap<>();
        this.storyVisits.findByArticle_IdAndDateGreaterThanEqual(storyId, since(days))
                .forEach(day -> counted.put(day.getDate(), new Day(day.getDate(), day.getOpened(), day.getVisitors())));
        return everyDay(days, counted);
    }

    /** With the days nobody came, but not those before counting began: nobody knows about them. */
    private List<Day> everyDay(int days, Map<LocalDate, Day> counted) {

        final LocalDate today = LocalDate.now();
        final LocalDate began = this.dailyVisits.findFirstDate().orElse(today);
        final LocalDate from = began.isAfter(since(days)) ? began : since(days);

        return from.datesUntil(today.plusDays(1))
                .map(date -> counted.getOrDefault(date, new Day(date, 0, 0)))
                .toList().reversed();
    }

    private static LocalDate since(int days) {
        return LocalDate.now().minusDays(days - 1L);
    }

    public record Day(LocalDate date, int opened, int visitors) {
    }
}

package com.yourssincerelyjapan.visits;

import com.yourssincerelyjapan.model.entity.SiteVisits;
import com.yourssincerelyjapan.model.entity.StoryVisits;
import com.yourssincerelyjapan.model.enums.VisitedPart;
import com.yourssincerelyjapan.repository.SiteVisitsRepository;
import com.yourssincerelyjapan.repository.StoryVisitsRepository;
import com.yourssincerelyjapan.repository.StoryVisitsRepository.StoryTotal;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The visit counts for the admin page. */
@Service
public class VisitNumbers {

    private final VisitCounter visitCounter;
    private final StoryVisitsRepository storyVisits;
    private final SiteVisitsRepository siteVisits;

    public VisitNumbers(VisitCounter visitCounter, StoryVisitsRepository storyVisits, SiteVisitsRepository siteVisits) {

        this.visitCounter = visitCounter;
        this.storyVisits = storyVisits;
        this.siteVisits = siteVisits;
    }

    /** The whole site in the last days, today included. */
    public Site site(int days) {

        this.visitCounter.save();
        final Map<VisitedPart, List<SiteVisits>> parts = this.siteVisits.findByDateGreaterThanEqual(since(days))
                .stream().collect(Collectors.groupingBy(SiteVisits::getPart));
        final Map<LocalDate, SiteVisits> all = byDate(parts.get(VisitedPart.SITE), SiteVisits::getDate);
        final Map<LocalDate, SiteVisits> readers = byDate(parts.get(VisitedPart.STORIES), SiteVisits::getDate);
        final List<SiteVisits> home = parts.getOrDefault(VisitedPart.HOME, List.of());

        return new Site(
                everyDay(days).stream().map(date -> {
                    final SiteVisits day = all.get(date);
                    final SiteVisits read = readers.get(date);
                    return new Day(date, day == null ? 0 : day.getVisitors(), day == null ? 0 : day.getOpened(),
                            read == null ? 0 : read.getVisitors());
                }).toList(),
                home.stream().mapToLong(SiteVisits::getVisitors).sum(),
                home.stream().mapToLong(SiteVisits::getOpened).sum(),
                this.storyVisits.findStoriesSince(since(days)));
    }

    /** One story in the last days, today first. All its visitors are readers. */
    public List<Day> story(int days, Long storyId) {

        this.visitCounter.save();
        final Map<LocalDate, StoryVisits> counted = byDate(
                this.storyVisits.findByArticle_IdAndDateGreaterThanEqual(storyId, since(days)), StoryVisits::getDate);

        return everyDay(days).stream().map(date -> {
            final StoryVisits day = counted.get(date);
            return day == null ? new Day(date, 0, 0, 0) : new Day(date, day.getVisitors(), day.getOpened(), day.getVisitors());
        }).toList();
    }

    private static <T> Map<LocalDate, T> byDate(List<T> visits, Function<T, LocalDate> date) {
        return visits == null ? Map.of() : visits.stream().collect(Collectors.toMap(date, Function.identity()));
    }

    /** Today first. With the days nobody came, but not those before counting began: nobody knows about them. */
    private List<LocalDate> everyDay(int days) {

        final LocalDate today = LocalDate.now();
        final LocalDate began = this.siteVisits.findFirstDate().orElse(today);

        return (began.isAfter(since(days)) ? began : since(days)).datesUntil(today.plusDays(1)).toList().reversed();
    }

    private static LocalDate since(int days) {
        return LocalDate.now().minusDays(days - 1L);
    }

    /** The stories with the most visitors first. */
    public record Site(List<Day> days, long homeVisitors, long homeOpened, List<StoryTotal> stories) {
    }

    /** readers: the visitors who opened at least one story. */
    public record Day(LocalDate date, int visitors, int opened, int readers) {
    }
}

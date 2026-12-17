package com.yourssincerelyjapan.visits;

import com.yourssincerelyjapan.model.entity.SiteVisits;
import com.yourssincerelyjapan.model.entity.StoryVisits;
import com.yourssincerelyjapan.model.enums.VisitedPart;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.SiteVisitsRepository;
import com.yourssincerelyjapan.repository.StoryVisitsRepository;
import jakarta.annotation.PreDestroy;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpHeaders;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Counts how often the site, the home page and each story are opened, and by how many different visitors a day.
 * <p>
 * To know a visitor again on the same day, it turns their IP address and browser name into a code with a random key.
 * Codes and key are only ever in memory and are thrown away after midnight, as the privacy policy says: only the numbers
 * are saved. So somebody who comes back after a restart of the site counts as a new visitor.
 * <p>
 * The numbers are saved once a minute, all together, so opening a page never waits for this.
 */
@Component
public class VisitCounter {

    private static final Logger LOGGER = LoggerFactory.getLogger(VisitCounter.class);
    /** For about 70,000 visitors a day. Keeps a flood of made-up visitors from filling the memory. */
    static final int MOST_CODES = 200_000;

    private final StoryVisitsRepository storyVisits;
    private final SiteVisitsRepository siteVisits;
    private final ArticleRepository stories;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final Object saving = new Object();

    // All of these are guarded by "this".
    private final SecureRandom random = new SecureRandom();
    private LocalDate today;
    private SecretKeySpec key;
    private final Set<Seen> seen = new HashSet<>();
    private Map<PlaceDay, Count> unsaved = new HashMap<>();

    @Autowired
    public VisitCounter(StoryVisitsRepository storyVisits, SiteVisitsRepository siteVisits, ArticleRepository stories,
                        TransactionTemplate transaction) {

        this(storyVisits, siteVisits, stories, transaction, Clock.systemDefaultZone());
    }

    VisitCounter(StoryVisitsRepository storyVisits, SiteVisitsRepository siteVisits, ArticleRepository stories,
                 TransactionTemplate transaction, Clock clock) {

        this.storyVisits = storyVisits;
        this.siteVisits = siteVisits;
        this.stories = stories;
        this.transaction = transaction;
        this.clock = clock;
    }

    void countStory(Long storyId, HttpServletRequest request) {
        count(request, new Place(VisitedPart.SITE, null), new Place(VisitedPart.STORIES, null), new Place(null, storyId));
    }

    void countHome(HttpServletRequest request) {
        count(request, new Place(VisitedPart.SITE, null), new Place(VisitedPart.HOME, null));
    }

    /** Any other page. */
    void countOther(HttpServletRequest request) {
        count(request, new Place(VisitedPart.SITE, null));
    }

    private synchronized void count(HttpServletRequest request, Place... places) {

        forgetYesterday();
        final long visitor = code(request.getRemoteAddr() + '\n' + request.getHeader(HttpHeaders.USER_AGENT));

        for (final Place place : places) {
            final boolean isNew = this.seen.size() < MOST_CODES && this.seen.add(new Seen(place, visitor));
            this.unsaved.merge(new PlaceDay(place, this.today), new Count(1, isNew ? 1 : 0), Count::plus);
        }
    }

    private synchronized void forgetYesterday() {

        final LocalDate now = LocalDate.now(this.clock);
        if (now.equals(this.today)) {
            return;
        }
        this.today = now;
        this.seen.clear();
        final byte[] bytes = new byte[32];
        this.random.nextBytes(bytes);
        this.key = new SecretKeySpec(bytes, "HmacSHA256");
    }

    private long code(String visitor) {
        try {
            final Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(this.key);
            return ByteBuffer.wrap(mac.doFinal(visitor.getBytes(StandardCharsets.UTF_8))).getLong();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Once a minute, before an admin looks at the numbers, and twice when the site stops: at once, because Docker stops
     * waiting after 10 seconds and a slow page or job can take longer, and at the end for the visits in between.
     */
    @Scheduled(fixedDelay = 1, initialDelay = 1, timeUnit = TimeUnit.MINUTES)
    @EventListener(ContextClosedEvent.class)
    @PreDestroy
    public void save() {

        synchronized (this.saving) {
            forgetYesterday();
            final Map<PlaceDay, Count> counts = takeUnsaved();
            if (counts.isEmpty()) {
                return;
            }
            try {
                this.transaction.executeWithoutResult(status -> counts.forEach(this::save));
            } catch (RuntimeException e) {
                LOGGER.warn("Could not save the visit counts; trying again in a minute", e);
                putBack(counts);
            }
        }
    }

    private synchronized Map<PlaceDay, Count> takeUnsaved() {

        final Map<PlaceDay, Count> counts = this.unsaved;
        this.unsaved = new HashMap<>();
        return counts;
    }

    private synchronized void putBack(Map<PlaceDay, Count> counts) {
        counts.forEach((at, count) -> this.unsaved.merge(at, count, Count::plus));
    }

    private void save(PlaceDay at, Count count) {

        final Long storyId = at.place().storyId();
        if (storyId == null) {
            final VisitedPart part = at.place().part();
            if (this.siteVisits.add(part, at.date(), count.opened(), count.visitors()) == 0) {
                this.siteVisits.save(new SiteVisits(part, at.date(), count.opened(), count.visitors()));
            }
        } else if (this.storyVisits.add(storyId, at.date(), count.opened(), count.visitors()) == 0) {
            // Not there any more: deleted after it was opened.
            this.stories.findById(storyId).ifPresent(story ->
                    this.storyVisits.save(new StoryVisits(story, at.date(), count.opened(), count.visitors())));
        }
    }

    /** One story, or a part of the site. */
    private record Place(VisitedPart part, Long storyId) {
    }

    private record Seen(Place place, long visitor) {
    }

    private record PlaceDay(Place place, LocalDate date) {
    }

    private record Count(int opened, int visitors) {

        Count plus(Count other) {
            return new Count(this.opened + other.opened, this.visitors + other.visitors);
        }
    }
}

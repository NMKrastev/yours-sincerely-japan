package com.yourssincerelyjapan.visits;

import com.yourssincerelyjapan.model.entity.DailyVisits;
import com.yourssincerelyjapan.model.entity.StoryVisits;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.DailyVisitsRepository;
import com.yourssincerelyjapan.repository.StoryVisitsRepository;
import jakarta.annotation.PreDestroy;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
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
 * Counts how often each story is opened, and by how many different visitors a day.
 * <p>
 * To know a visitor again on the same day, it turns their IP address and browser name into a code with a random key.
 * Codes and key are only ever in memory and are thrown away after midnight, as the privacy policy says: only the numbers
 * are saved. So somebody who comes back after a restart of the site counts as a new visitor.
 * <p>
 * The numbers are saved once a minute, all together, so opening a story never waits for this.
 */
@Component
public class VisitCounter {

    private static final Logger LOGGER = LoggerFactory.getLogger(VisitCounter.class);
    /** Far more than the site gets in a day. Keeps a flood of made-up visitors from filling the memory. */
    static final int MOST_CODES = 200_000;

    private final StoryVisitsRepository storyVisits;
    private final DailyVisitsRepository dailyVisits;
    private final ArticleRepository stories;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final Object saving = new Object();

    // All of these are guarded by "this".
    private final SecureRandom random = new SecureRandom();
    private LocalDate today;
    private SecretKeySpec key;
    private final Set<Reading> readings = new HashSet<>();
    private final Set<Long> visitors = new HashSet<>();
    private Map<StoryDay, Count> unsaved = new HashMap<>();

    @Autowired
    public VisitCounter(StoryVisitsRepository storyVisits, DailyVisitsRepository dailyVisits, ArticleRepository stories,
                        TransactionTemplate transaction) {

        this(storyVisits, dailyVisits, stories, transaction, Clock.systemDefaultZone());
    }

    VisitCounter(StoryVisitsRepository storyVisits, DailyVisitsRepository dailyVisits, ArticleRepository stories,
                 TransactionTemplate transaction, Clock clock) {

        this.storyVisits = storyVisits;
        this.dailyVisits = dailyVisits;
        this.stories = stories;
        this.transaction = transaction;
        this.clock = clock;
    }

    /** Somebody opened this story. Search engines and other programs are left out. */
    public void count(Long storyId, HttpServletRequest request) {

        if (RealReader.opens(request)) {
            count(storyId, request.getRemoteAddr() + '\n' + request.getHeader(HttpHeaders.USER_AGENT));
        }
    }

    private synchronized void count(Long storyId, String visitor) {

        forgetYesterday();
        final long code = code(visitor);
        final boolean room = this.readings.size() < MOST_CODES;

        add(new StoryDay(storyId, this.today), 1, room && this.readings.add(new Reading(storyId, code)) ? 1 : 0);
        // No story: all of them together.
        add(new StoryDay(null, this.today), 1, room && this.visitors.add(code) ? 1 : 0);
    }

    private void add(StoryDay storyDay, int opened, int visitors) {
        this.unsaved.merge(storyDay, new Count(opened, visitors), Count::plus);
    }

    private synchronized void forgetYesterday() {

        final LocalDate now = LocalDate.now(this.clock);
        if (now.equals(this.today)) {
            return;
        }
        this.today = now;
        this.readings.clear();
        this.visitors.clear();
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

    /** Once a minute, when the site stops, and before an admin looks at the numbers. */
    @Scheduled(fixedDelay = 1, initialDelay = 1, timeUnit = TimeUnit.MINUTES)
    @PreDestroy
    public void save() {

        synchronized (this.saving) {
            forgetYesterday();
            final Map<StoryDay, Count> counts = takeUnsaved();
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

    private synchronized Map<StoryDay, Count> takeUnsaved() {

        final Map<StoryDay, Count> counts = this.unsaved;
        this.unsaved = new HashMap<>();
        return counts;
    }

    private synchronized void putBack(Map<StoryDay, Count> counts) {
        counts.forEach((storyDay, count) -> this.unsaved.merge(storyDay, count, Count::plus));
    }

    private void save(StoryDay at, Count count) {

        if (at.storyId() == null) {
            if (this.dailyVisits.add(at.date(), count.opened(), count.visitors()) == 0) {
                this.dailyVisits.save(new DailyVisits(at.date(), count.opened(), count.visitors()));
            }
        } else if (this.storyVisits.add(at.storyId(), at.date(), count.opened(), count.visitors()) == 0) {
            // Not there any more: deleted after it was opened.
            this.stories.findById(at.storyId()).ifPresent(story ->
                    this.storyVisits.save(new StoryVisits(story, at.date(), count.opened(), count.visitors())));
        }
    }

    private record Reading(Long storyId, long visitor) {
    }

    private record StoryDay(Long storyId, LocalDate date) {
    }

    private record Count(int opened, int visitors) {

        Count plus(Count other) {
            return new Count(this.opened + other.opened, this.visitors + other.visitors);
        }
    }
}

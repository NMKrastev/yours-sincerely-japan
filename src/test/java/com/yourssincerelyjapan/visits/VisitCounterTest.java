package com.yourssincerelyjapan.visits;

import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.SiteVisits;
import com.yourssincerelyjapan.model.entity.StoryVisits;
import com.yourssincerelyjapan.model.enums.VisitedPart;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.SiteVisitsRepository;
import com.yourssincerelyjapan.repository.StoryVisitsRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.SmartLifecycle;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/** Counting with the real database, in years no other test uses. */
@SpringBootTest
class VisitCounterTest {

    private static final LocalDate DAY = LocalDate.of(2040, 3, 1);

    @Autowired private StoryVisitsRepository storyVisits;
    @Autowired private SiteVisitsRepository siteVisits;
    @Autowired private ArticleRepository stories;
    @Autowired private TransactionTemplate transaction;

    private final TestClock clock = new TestClock();
    private VisitCounter counter;
    private Article first;
    private Article second;

    @BeforeEach
    void setUp() {
        this.counter = new VisitCounter(this.storyVisits, this.siteVisits, this.stories, this.transaction, this.clock);
        this.first = newStory();
        this.second = newStory();
    }

    /** Other tests expect no days in the future. */
    @AfterEach
    void cleanUp() {
        this.siteVisits.deleteAll(this.siteVisits.findByDateGreaterThanEqual(DAY));
        this.stories.deleteAll(List.of(this.first, this.second));
    }

    private Article newStory() {
        return this.stories.save(Article.builder().title("Counted").content("A quiet week on the islands of Goto.")
                .pictures(new ArrayList<>()).createdOn(LocalDateTime.now()).build());
    }

    private static MockHttpServletRequest from(String address) {
        final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/");
        request.setRemoteAddr(address);
        request.addHeader("User-Agent", "Mozilla/5.0 (iPhone) Safari/604.1");
        request.addHeader("Accept-Language", "bg");
        return request;
    }

    private void assertStory(Article story, org.assertj.core.groups.Tuple... days) {
        assertThat(this.storyVisits.findByArticle_IdAndDateGreaterThanEqual(story.getId(), DAY))
                .extracting(StoryVisits::getDate, StoryVisits::getOpened, StoryVisits::getVisitors)
                .containsExactlyInAnyOrder(days);
    }

    private void assertAllStories(org.assertj.core.groups.Tuple... days) {
        assertPart(VisitedPart.STORIES, days);
    }

    private void assertPart(VisitedPart part, org.assertj.core.groups.Tuple... days) {
        assertThat(this.siteVisits.findByDateGreaterThanEqual(DAY)).filteredOn(visits -> visits.getPart() == part)
                .extracting(SiteVisits::getDate, SiteVisits::getOpened, SiteVisits::getVisitors)
                .containsExactlyInAnyOrder(days);
    }

    @Test
    void aVisitorCountsOnceADayPerStoryAndOnceInAll() {

        this.counter.countStory(this.first.getId(), from("1.1.1.1"));
        this.counter.countStory(this.first.getId(), from("1.1.1.1"));
        this.counter.save();
        // After saving, still the same visitor.
        this.counter.countStory(this.first.getId(), from("1.1.1.1"));
        this.counter.countStory(this.second.getId(), from("1.1.1.1"));
        this.counter.countStory(this.first.getId(), from("2.2.2.2"));
        this.counter.save();
        this.counter.save();

        assertStory(this.first, tuple(DAY, 4, 2));
        assertStory(this.second, tuple(DAY, 1, 1));
        assertAllStories(tuple(DAY, 5, 2));
    }

    @Test
    void theWholeSiteCountsAVisitorOnceWhateverTheyOpen() {

        this.counter.countHome(from("1.1.1.1"));
        this.counter.countStory(this.first.getId(), from("1.1.1.1"));
        this.counter.countOther(from("1.1.1.1"));
        this.counter.countHome(from("2.2.2.2"));
        this.counter.save();

        assertPart(VisitedPart.SITE, tuple(DAY, 4, 2));
        assertPart(VisitedPart.HOME, tuple(DAY, 2, 2));
        assertAllStories(tuple(DAY, 1, 1));
    }

    @Test
    void theNextDayStartsAgainAndLateVisitsStayOnTheirDay() {

        this.counter.countStory(this.first.getId(), from("1.1.1.1"));
        this.clock.day = DAY.plusDays(1);
        this.counter.countStory(this.first.getId(), from("1.1.1.1"));
        this.counter.save();

        assertStory(this.first, tuple(DAY, 1, 1), tuple(DAY.plusDays(1), 1, 1));
        assertAllStories(tuple(DAY, 1, 1), tuple(DAY.plusDays(1), 1, 1));
    }

    @Test
    void aFailedSaveIsTriedAgain() {

        final boolean[] broken = {true};
        final TransactionTemplate unreliable = new TransactionTemplate(this.transaction.getTransactionManager()) {
            @Override
            public <T> T execute(org.springframework.transaction.support.TransactionCallback<T> action) {
                return super.execute(status -> {
                    final T result = action.doInTransaction(status);
                    if (broken[0]) {
                        throw new IllegalStateException("The database is away");
                    }
                    return result;
                });
            }
        };
        this.counter = new VisitCounter(this.storyVisits, this.siteVisits, this.stories, unreliable, this.clock);

        this.counter.countStory(this.first.getId(), from("1.1.1.1"));
        this.counter.save();
        assertStory(this.first);

        broken[0] = false;
        this.counter.countStory(this.first.getId(), from("2.2.2.2"));
        this.counter.save();

        assertStory(this.first, tuple(DAY, 2, 2));
        assertAllStories(tuple(DAY, 2, 2));
    }

    @Test
    void aStoryDeletedInTheMeantimeDoesNotStopTheOthers() {

        final Article deleted = newStory();
        this.counter.countStory(deleted.getId(), from("1.1.1.1"));
        this.counter.save();
        this.counter.countStory(deleted.getId(), from("2.2.2.2"));
        this.counter.countStory(this.first.getId(), from("2.2.2.2"));
        // Its counts go with it.
        this.stories.delete(deleted);
        this.counter.save();

        assertStory(deleted);
        assertStory(this.first, tuple(DAY, 1, 1));
        assertAllStories(tuple(DAY, 3, 2));
    }

    @Test
    void manyAtOnceAreAllCounted() {

        CompletableFuture.allOf(IntStream.range(0, 2_000).mapToObj(i -> CompletableFuture.runAsync(() -> {
            this.counter.countStory(this.first.getId(), from("10.0.0." + i % 50));
            if (i % 100 == 0) {
                this.counter.save();
            }
        })).toArray(CompletableFuture[]::new)).join();
        this.counter.save();

        assertStory(this.first, tuple(DAY, 2_000, 50));
    }

    @Test
    void stoppingSavesAtOnceAndAgainAtTheEnd() {

        final List<Integer> saved = new ArrayList<>();
        final GenericApplicationContext site = new AnnotationConfigApplicationContext();
        site.registerBean(VisitCounter.class, () -> this.counter);
        // A page or job that is still busy: it stops after the first save, and another visit comes in meanwhile.
        site.registerBean("busy", SmartLifecycle.class, () -> new SmartLifecycle() {

            private boolean running;

            @Override
            public void start() {
                this.running = true;
            }

            @Override
            public void stop() {
                saved.add(opened());
                counter.countStory(first.getId(), from("2.2.2.2"));
                this.running = false;
            }

            @Override
            public boolean isRunning() {
                return this.running;
            }
        });
        site.refresh();
        this.counter.countStory(this.first.getId(), from("1.1.1.1"));
        site.close();

        assertThat(saved).containsExactly(1);
        assertStory(this.first, tuple(DAY, 2, 2));
    }

    private int opened() {
        return this.storyVisits.findByArticle_IdAndDateGreaterThanEqual(this.first.getId(), DAY).stream()
                .mapToInt(StoryVisits::getOpened).sum();
    }

    private static class TestClock extends Clock {

        private LocalDate day = DAY;

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return this.day.atTime(12, 0).toInstant(ZoneOffset.UTC);
        }
    }
}

package com.yourssincerelyjapan.storyqueue;

import com.yourssincerelyjapan.exception.PicturesBusyException;
import com.yourssincerelyjapan.model.dto.ArticleDTO;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.service.ArticleService;
import com.yourssincerelyjapan.service.UserService;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.dao.TransientDataAccessResourceException;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class StoryQueuePublisherTest {

    private static final String AUTHOR = "author@test.bg";
    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    @TempDir
    private Path queue;
    private ArticleService articleService;
    private UserService userService;
    private StoryQueuePublisher publisher;

    @BeforeEach
    void setUp() {
        this.articleService = mock(ArticleService.class);
        this.userService = mock(UserService.class);
        when(this.userService.findUserByEmail(AUTHOR)).thenReturn(Optional.of(new User()));
        this.publisher = publisherFor(AUTHOR);
    }

    @Test
    void postsOneStoryPerRunInNameOrder() throws IOException {
        story("02-second", "Title: Second\nCategory: Food\n\nThe second story is long enough.");
        story("01-first", "Title: First\nCategory: Travel, Tips\n\nFirst paragraph, long enough.\n\nSecond paragraph.\n");
        Files.write(this.queue.resolve("waiting/01-first/photo-2.jpg"), new byte[]{2});
        Files.write(this.queue.resolve("waiting/01-first/photo-1.jpg"), new byte[]{1});
        Files.write(this.queue.resolve("waiting/01-first/.DS_Store"), new byte[]{9});

        assertThat(this.publisher.publishNext()).isTrue();

        final ArgumentCaptor<ArticleDTO> posted = ArgumentCaptor.forClass(ArticleDTO.class);
        verify(this.articleService, times(1)).createArticle(posted.capture(), eq(AUTHOR));
        assertThat(posted.getValue().getTitle()).isEqualTo("First");
        assertThat(posted.getValue().getSelected()).containsExactly("TRAVEL", "TIPS");
        assertThat(posted.getValue().getContent()).isEqualTo("First paragraph, long enough.\n\nSecond paragraph.");
        assertThat(posted.getValue().getUploadImages())
                .extracting(MultipartFile::getOriginalFilename).containsExactly("photo-1.jpg", "photo-2.jpg");
        // The story has its photos now, so the queue keeps only the text.
        assertThat(this.queue.resolve("posted/01-first")).isDirectoryNotContaining(file -> !file.endsWith("story.txt"));
        assertThat(this.queue.resolve("posted/01-first/story.txt")).exists();
        assertThat(this.queue.resolve("waiting/02-second")).isDirectory();

        assertThat(this.publisher.publishNext()).isTrue();
        assertThat(this.publisher.publishNext()).isFalse();
        verify(this.articleService, times(2)).createArticle(any(), any());
    }

    @Test
    void readsThePlaceAndTheTagsWhenTheyAreThere() throws IOException {
        story("01-onsen", "Title: Steam\nCategory: Travel\nPlace: Oita\nTags: onsen, winter\n\nThis story is long enough.");
        story("02-nowhere", "Title: Steam\nCategory: Travel\nPlace: Atlantis\n\nThis story is long enough.");

        assertThat(this.publisher.publishNext()).isTrue();

        final ArgumentCaptor<ArticleDTO> posted = ArgumentCaptor.forClass(ArticleDTO.class);
        verify(this.articleService).createArticle(posted.capture(), eq(AUTHOR));
        assertThat(posted.getValue().getPlace()).isEqualTo(com.yourssincerelyjapan.model.enums.Prefecture.OITA);
        assertThat(posted.getValue().getTags()).isEqualTo("onsen, winter");

        assertThat(this.publisher.publishNext()).isFalse();
        assertThat(this.queue.resolve("failed/02-nowhere")).isDirectory();
    }

    @Test
    void readsWhatThePhotosShow() throws IOException {
        story("01-two", "Title: Steam\nCategory: Travel\nPhoto 2: Steam over a river, at dawn\n\nThis story is long enough.");
        Files.write(this.queue.resolve("waiting/01-two/photo-1.jpg"), new byte[]{1});
        Files.write(this.queue.resolve("waiting/01-two/photo-2.jpg"), new byte[]{2});
        story("02-none", "Title: Steam\nCategory: Travel\nPhoto 1: A river\n\nThis story is long enough.");
        story("03-long", "Title: Steam\nCategory: Travel\nPhoto 1: " + "x".repeat(201) + "\n\nThis story is long enough.");
        Files.write(this.queue.resolve("waiting/03-long/photo-1.jpg"), new byte[]{1});

        assertThat(this.publisher.publishNext()).isTrue();

        final ArgumentCaptor<ArticleDTO> posted = ArgumentCaptor.forClass(ArticleDTO.class);
        verify(this.articleService).createArticle(posted.capture(), eq(AUTHOR));
        assertThat(posted.getValue().getNewDescriptions()).isEqualTo(java.util.Map.of(1, "Steam over a river, at dawn"));

        assertThat(this.publisher.publishNext()).isFalse();
        assertThat(this.publisher.publishNext()).isFalse();
        assertThat(this.queue.resolve("failed/02-none")).isDirectory();
        assertThat(this.queue.resolve("failed/03-long")).isDirectory();
    }

    @Test
    void setsAsideAStoryThatBreaksTheSiteRulesAndGoesOnWithTheNext() throws IOException {
        story("01-long-title", "Title: " + "x".repeat(51) + "\nCategory: Food\n\nThis story is long enough.");
        story("02-no-category", "Title: Fine\n\nThis story is long enough.");
        story("03-good", "Title: Fine\nCategory: Food\n\nThis story is long enough.");

        assertThat(this.publisher.publishNext()).isFalse();
        assertThat(this.publisher.publishNext()).isFalse();
        verifyNoInteractions(this.articleService);
        assertThat(this.queue.resolve("failed/01-long-title")).isDirectory();
        assertThat(this.queue.resolve("failed/02-no-category")).isDirectory();

        assertThat(this.publisher.publishNext()).isTrue();
    }

    @Test
    void setsAsideAStoryTheSiteCouldNotSave() throws IOException {
        story("01-story", "Title: Fine\nCategory: Food\n\nThis story is long enough.");
        Files.write(this.queue.resolve("waiting/01-story/photo-1.jpg"), new byte[]{1});
        when(this.articleService.createArticle(any(), any())).thenThrow(new IllegalArgumentException("could not save"));

        assertThat(this.publisher.publishNext()).isFalse();
        assertThat(this.queue.resolve("failed/01-story/photo-1.jpg")).exists();
        assertThat(this.queue.resolve("posted/01-story")).doesNotExist();
    }

    @Test
    void aFolderNameUsedBeforeDoesNotStopTheQueue() throws IOException {
        story("01-story", "Title: First\nCategory: Food\n\nThis story is long enough.");
        assertThat(this.publisher.publishNext()).isTrue();
        story("01-story", "Title: Second\nCategory: Food\n\nThis story is long enough.");
        story("02-story", "Title: Third\nCategory: Food\n\nThis story is long enough.");

        assertThat(this.publisher.publishNext()).isTrue();
        assertThat(this.queue.resolve("posted/01-story-2/story.txt")).content().contains("Second");

        story("03-story", "Title: Fine\n\nNo category this time.");
        Files.createDirectories(this.queue.resolve("failed/03-story"));
        assertThat(this.publisher.publishNext()).isTrue();
        // The same for one that is set aside.
        assertThat(this.publisher.publishNext()).isFalse();
        assertThat(this.queue.resolve("failed/03-story-2/story.txt")).content().contains("No category");
        assertThat(this.queue.resolve("waiting")).isEmptyDirectory();
        verify(this.articleService, times(3)).createArticle(any(), any());
    }

    @Test
    void doesNothingWithoutAnAuthorOrAQueue() throws IOException {
        assertThat(this.publisher.publishNext()).isFalse();

        story("01-story", "Title: Fine\nCategory: Food\n\nThis story is long enough.");
        assertThat(publisherFor("").publishNext()).isFalse();
        assertThat(this.queue.resolve("waiting/01-story")).isDirectory();
        verifyNoInteractions(this.articleService);
    }

    @Test
    void keepsTheStoriesWaitingWhileTheAuthorHasNoAccount() throws IOException {
        story("01-story", "Title: Fine\nCategory: Food\n\nThis story is long enough.");

        assertThat(publisherFor("missing@test.bg").publishNext()).isFalse();

        assertThat(this.queue.resolve("waiting/01-story")).isDirectory();
        verifyNoInteractions(this.articleService);
    }

    // ---------- A story due while the site was restarting ----------

    private static ZonedDateTime at(String time) {
        return LocalDateTime.parse("2026-12-" + time).atZone(ZoneId.of("Europe/Sofia"));
    }

    private void twoStories() throws IOException {
        story("01-first", "Title: First\nCategory: Food\n\nThis story is long enough.");
        story("02-second", "Title: Second\nCategory: Food\n\nThis story is long enough.");
    }

    @Test
    void aStoryMissedDuringARestartIsPostedAfterItAndOnlyOnce() throws IOException {
        twoStories();
        story("03-third", "Title: Third\nCategory: Food\n\nThis story is long enough.");
        assertThat(this.publisher.publishOnTime(at("18T22:00"))).isTrue();

        assertThat(this.publisher.catchUp(at("19T10:00:20"))).isTrue();

        assertThat(this.queue.resolve("posted/02-second")).isDirectory();
        // Another restart a minute later posts nothing more.
        assertThat(this.publisher.catchUp(at("19T10:01:20"))).isFalse();
        assertThat(this.queue.resolve("waiting/03-third")).isDirectory();
    }

    @Test
    void aRestartAtAnyOtherTimePostsNothing() throws IOException {
        twoStories();
        this.publisher.publishOnTime(at("19T10:00"));

        assertThat(this.publisher.catchUp(at("19T10:00:01"))).isFalse();
        assertThat(this.publisher.catchUp(at("19T21:59:59"))).isFalse();
        assertThat(this.queue.resolve("waiting/02-second")).isDirectory();
    }

    @Test
    void afterALongStopOneStoryIsPostedOrNoneIfTheTimeIsLongGone() throws IOException {
        twoStories();
        this.publisher.publishOnTime(at("10T10:00"));

        // Due at 22:00 on the 11th, seven hours ago.
        assertThat(this.publisher.catchUp(at("12T05:00"))).isFalse();
        assertThat(this.queue.resolve("waiting/02-second")).isDirectory();

        assertThat(this.publisher.catchUp(at("14T11:00"))).isTrue();
        assertThat(this.publisher.catchUp(at("14T11:01"))).isFalse();
        verify(this.articleService, times(2)).createArticle(any(), any());
    }

    @Test
    void theFirstStartEverAndASwitchedOffQueueMissNothing() throws IOException {
        twoStories();
        assertThat(this.publisher.catchUp(at("19T10:30"))).isFalse();
        assertThat(this.publisher.catchUp(at("19T10:31"))).isFalse();

        assertThat(publisherFor("").catchUp(at("19T23:00"))).isFalse();
        assertThat(this.publisher.catchUp(at("20T10:30"))).isFalse();
        verifyNoInteractions(this.articleService);
    }

    @Test
    void aTimerThatRunsAMomentEarlyMissesNothing() throws IOException {
        twoStories();
        assertThat(this.publisher.publishOnTime(at("19T09:59:59.998"))).isTrue();

        assertThat(this.publisher.catchUp(at("19T10:20"))).isFalse();
    }

    @Test
    void aProblemWithTheDatabaseDoesNotStopTheSiteFromStarting() throws IOException {
        twoStories();
        this.publisher.publishOnTime(at("19T10:00"));
        when(this.userService.findUserByEmail(any())).thenThrow(new QueryTimeoutException("busy"));

        assertThat(this.publisher.catchUp(at("19T22:01"))).isFalse();
    }

    @Test
    void nothingIsPostedIfTheRunCannotBeSaved() throws IOException {
        twoStories();
        this.publisher.publishOnTime(at("18T22:00"));
        // A folder in its place, so the file can't be written.
        Files.createDirectories(this.queue.resolve("last-run.new/in-the-way"));

        assertThat(this.publisher.catchUp(at("19T10:01"))).isFalse();
        assertThat(this.publisher.publishOnTime(at("19T22:00"))).isFalse();
        assertThat(this.queue.resolve("waiting/02-second")).isDirectory();
    }

    // ---------- A passing problem ----------

    @Test
    void aStoryIsTriedAgainAfterAPassingProblemAndPostedOnce() throws IOException {
        twoStories();
        Files.write(this.queue.resolve("waiting/01-first/photo.jpg"), new byte[]{1});
        when(this.articleService.createArticle(any(), any())).thenThrow(new PicturesBusyException())
                .thenThrow(new CannotAcquireLockException("busy")).thenReturn(1L);

        // Even if the timer itself was late.
        assertThat(this.publisher.publishOnTime(at("19T10:02"))).isFalse();
        assertThat(this.queue.resolve("waiting/01-first/photo.jpg")).exists();
        assertThat(this.publisher.tryAgain(at("19T10:05"))).isFalse();
        assertThat(this.publisher.tryAgain(at("19T10:10"))).isTrue();

        assertThat(this.queue.resolve("posted/01-first")).isDirectory();
        assertThat(this.queue.resolve("failed")).doesNotExist();
        // Nothing more until 22:00.
        assertThat(this.publisher.tryAgain(at("19T10:15"))).isFalse();
        assertThat(this.publisher.catchUp(at("19T10:16"))).isFalse();
        assertThat(this.publisher.publishOnTime(at("19T22:00"))).isTrue();
        assertThat(this.queue.resolve("posted/02-second")).isDirectory();
    }

    @Test
    void aStoryStillWaitingToBeTriedAgainSurvivesARestart() throws IOException {
        twoStories();
        when(this.userService.findUserByEmail(any())).thenThrow(new QueryTimeoutException("busy")).thenReturn(Optional.of(new User()));
        assertThat(this.publisher.publishOnTime(at("19T10:00"))).isFalse();

        assertThat(publisherFor(AUTHOR).catchUp(at("19T10:03"))).isTrue();
    }

    @Test
    void itIsGivenUpAfterSixHoursAndWaitsForTheUsualTime() throws IOException {
        twoStories();
        when(this.articleService.createArticle(any(), any())).thenThrow(new PicturesBusyException());
        assertThat(this.publisher.publishOnTime(at("19T10:00"))).isFalse();

        assertThat(this.publisher.tryAgain(at("19T16:01"))).isFalse();
        assertThat(this.publisher.tryAgain(at("19T16:06"))).isFalse();

        verify(this.articleService, times(1)).createArticle(any(), any());
        assertThat(this.queue.resolve("waiting/01-first")).isDirectory();
    }

    @Test
    void withoutAPassingProblemNothingIsTriedAgain() throws IOException {
        twoStories();
        this.publisher.publishOnTime(at("19T10:00"));

        // Runs a moment before the usual 22:00: only that one posts.
        assertThat(this.publisher.tryAgain(at("19T22:00"))).isFalse();
        assertThat(this.publisher.publishOnTime(at("19T22:00"))).isTrue();
    }

    @Test
    void aStartAtTheVeryMomentPostsOnlyOneStory() throws IOException {
        twoStories();
        Files.writeString(this.queue.resolve("last-run"), at("18T22:00").toInstant().toString());

        assertThat(this.publisher.catchUp(at("19T10:00:00.010"))).isTrue();
        assertThat(this.publisher.publishOnTime(at("19T10:00:00.020"))).isFalse();

        assertThat(this.queue.resolve("waiting/02-second")).isDirectory();
    }

    @Test
    void aClockThatWasPutRightStopsNoStory() throws IOException {
        twoStories();
        Files.writeString(this.queue.resolve("last-run"), "2027-01-19T10:00:00Z");
        assertThat(this.publisher.publishOnTime(at("19T10:00"))).isTrue();

        assertThat(this.publisher.publishOnTime(at("19T21:59:58.500"))).isTrue();
        assertThat(this.publisher.catchUp(at("19T22:20"))).isFalse();
    }

    /** What the database says when the saving itself was cut off: the story may be there. */
    @ParameterizedTest
    @ValueSource(classes = {DataAccessResourceFailureException.class, QueryTimeoutException.class, TransientDataAccessResourceException.class})
    void aStoryThatMayHaveBeenSavedIsNotTriedAgain(Class<? extends RuntimeException> problem) throws Exception {
        twoStories();
        final RuntimeException thrown = problem.getConstructor(String.class).newInstance("cut off");
        when(this.articleService.createArticle(any(), any())).thenThrow(thrown);

        assertThat(this.publisher.publishOnTime(at("19T10:00"))).isFalse();

        assertThat(this.queue.resolve("failed/01-first")).isDirectory();
        assertThat(this.publisher.tryAgain(at("19T10:05"))).isFalse();
    }

    @Test
    void aPhotoOfAnUnknownKindSetsTheStoryAside() throws IOException {
        story("01-story", "Title: Fine\nCategory: Food\n\nThis story is long enough.");
        Files.write(this.queue.resolve("waiting/01-story/photo.heic"), new byte[]{1});

        assertThat(this.publisher.publishNext()).isFalse();

        assertThat(this.queue.resolve("failed/01-story/photo.heic")).exists();
        verifyNoInteractions(this.articleService);
    }

    @Test
    void springCallsItOnceTheSiteHasStarted() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.registerBean(StoryQueuePublisher.class, () -> this.publisher);
            context.refresh();
            assertThat(this.queue.resolve("last-run")).doesNotExist();

            context.publishEvent(new ApplicationReadyEvent(new SpringApplication(), new String[0], context, Duration.ZERO));

            assertThat(this.queue.resolve("last-run")).isRegularFile();
        }
    }

    @Test
    void aDamagedLastRunFileIsReplaced() throws IOException {
        twoStories();
        Files.writeString(this.queue.resolve("last-run"), "");

        assertThat(this.publisher.catchUp(at("19T10:01"))).isFalse();
        assertThat(this.publisher.catchUp(at("19T22:01"))).isTrue();
    }

    private StoryQueuePublisher publisherFor(String author) {
        return new StoryQueuePublisher(this.articleService, this.userService, VALIDATOR, this.queue, author,
                "0 0 10,22 * * *");
    }

    private void story(String folder, String text) throws IOException {
        Files.writeString(Files.createDirectories(this.queue.resolve("waiting").resolve(folder)).resolve("story.txt"), text);
    }
}

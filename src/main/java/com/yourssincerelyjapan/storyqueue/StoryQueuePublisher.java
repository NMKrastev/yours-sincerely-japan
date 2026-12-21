package com.yourssincerelyjapan.storyqueue;

import com.yourssincerelyjapan.model.dto.ArticleDTO;
import com.yourssincerelyjapan.service.ArticleService;
import com.yourssincerelyjapan.service.UserService;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Posts prepared stories by itself, one at a time, at 10:00 and 22:00. Each story is a folder in
 * {@code waiting} (see {@link QueuedStory}); they go in name order, so start the names with 01, 02 and so on.
 * A posted story's folder moves to {@code posted}, without its photos, which the story now has itself.
 * One that can't be posted moves to {@code failed}, with everything in it.
 *
 * <p>If the site was restarting at that very time, the story is posted right after the start. The file {@code last-run}
 * says when the queue was last looked at.
 *
 * <p>Off unless an author is set ({@code STORY_QUEUE_AUTHOR}, the email of an existing account).
 * To pause, empty {@code waiting} or unset the author.
 */
@Component
public class StoryQueuePublisher {

    static final String LAST_RUN = "last-run";
    /** A story missed longer ago than this waits for the next time, so two don't come out close together. */
    static final Duration CATCH_UP_WITHIN = Duration.ofHours(6);

    private static final Logger LOGGER = LoggerFactory.getLogger(StoryQueuePublisher.class);

    private final ArticleService articleService;
    private final UserService userService;
    private final Validator validator;
    private final TransactionTemplate transaction;
    private final Path queue;
    private final String author;
    private final CronExpression times;

    public StoryQueuePublisher(ArticleService articleService, UserService userService, Validator validator,
                               TransactionTemplate transaction,
                               @Value("${yours.sincerely.japan.story-queue.dir:media/story-queue}") Path queue,
                               @Value("${yours.sincerely.japan.story-queue.author:}") String author,
                               @Value("${yours.sincerely.japan.story-queue.cron:0 0 10,22 * * *}") String cron) {
        this.articleService = articleService;
        this.userService = userService;
        this.validator = validator;
        this.transaction = transaction;
        this.queue = queue;
        this.author = author.trim();
        this.times = CronExpression.parse(cron);
    }

    @Scheduled(cron = "${yours.sincerely.japan.story-queue.cron:0 0 10,22 * * *}")
    public void publishOnTime() {
        publishOnTime(ZonedDateTime.now());
    }

    /** Returns whether a story was posted. */
    synchronized boolean publishOnTime(ZonedDateTime now) {
        if (this.author.isEmpty()) {
            return false;
        }
        // First, so that a story that can't be posted isn't tried again at every start. A second later, because the clock
        // may say 09:59:59.999 when this runs, and then the story of 10:00 would look missed.
        rememberRun(now.plusSeconds(1));
        return publishNext();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void catchUp() {
        catchUp(ZonedDateTime.now());
    }

    /** Posts the story that was due while the site wasn't running, but only one, however many were missed. */
    synchronized boolean catchUp(ZonedDateTime now) {
        try {
            if (this.author.isEmpty()) {
                // Switched off: when it is switched on again, nothing was missed.
                Files.deleteIfExists(this.queue.resolve(LAST_RUN));
                return false;
            }
            final ZonedDateTime missed = lastMissed(now);
            if (missed == null) {
                return false;
            }
            if (missed.plus(CATCH_UP_WITHIN).isBefore(now)) {
                LOGGER.error("The site wasn't running at {}, so no prepared story was posted then. The next one comes at the usual time",
                        missed.toLocalDateTime());
                rememberRun(now);
                return false;
            }
            LOGGER.warn("The site wasn't running at {}: posting the prepared story of that time now", missed.toLocalDateTime());
            // If this can't be saved, every restart would post another story.
            if (!rememberRun(now)) {
                LOGGER.error("It was not posted, because the time of this run could not be saved");
                return false;
            }
            return publishNext();
        } catch (IOException | RuntimeException e) {
            // Never thrown: that would stop the whole site from starting.
            LOGGER.error("The prepared story that was missed could not be posted: {}", e.toString());
            rememberRun(now);
            return false;
        }
    }

    /** The last time a story was due since the queue was last looked at, or null if none was missed. */
    private ZonedDateTime lastMissed(ZonedDateTime now) throws IOException {

        final Path file = this.queue.resolve(LAST_RUN);
        if (!Files.exists(file)) {
            rememberRun(now);
            return null;
        }
        ZonedDateTime missed = null;
        ZonedDateTime due = this.times.next(Instant.parse(Files.readString(file).strip()).atZone(now.getZone()));
        while (due != null && !due.isAfter(now)) {
            missed = due;
            due = this.times.next(due);
        }
        return missed;
    }

    /** Returns whether it was saved. As a new file each time, because the nightly backup keeps the old one by a second name. */
    private boolean rememberRun(ZonedDateTime now) {
        try {
            Files.createDirectories(this.queue);
            final Path written = Files.writeString(this.queue.resolve(LAST_RUN + ".new"), now.toInstant().toString());
            Files.move(written, this.queue.resolve(LAST_RUN), StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            LOGGER.warn("The time of this run of the story queue could not be saved: {}", e.toString());
            return false;
        }
    }

    /** Returns whether a story was posted. */
    boolean publishNext() {

        if (this.author.isEmpty()) {
            return false;
        }

        try {
            final Optional<Path> next = next();
            if (next.isEmpty()) {
                return false;
            }
            // Every story would fail the same way, so they wait until the account is there.
            if (this.userService.findUserByEmail(this.author).isEmpty()) {
                LOGGER.error("Prepared stories are waiting: no account has the email in STORY_QUEUE_AUTHOR");
                return false;
            }
            return publish(next.get());
        } catch (IOException e) {
            LOGGER.error("The story queue could not be read: {}", e.toString());
            return false;
        }
    }

    private Optional<Path> next() throws IOException {

        final Path waiting = this.queue.resolve("waiting");
        if (!Files.isDirectory(waiting)) {
            return Optional.empty();
        }
        try (Stream<Path> folders = Files.list(waiting)) {
            return folders
                    .filter(folder -> Files.isRegularFile(folder.resolve(QueuedStory.TEXT_FILE)))
                    .sorted()
                    .findFirst();
        }
    }

    /** Moved out of the queue before posting: if the site stops halfway, a story is never posted twice. */
    private boolean publish(Path waiting) throws IOException {

        final Path folder = move(waiting, "posted");
        try {
            final ArticleDTO story = QueuedStory.read(folder);
            final var problems = this.validator.validate(story);
            if (!problems.isEmpty()) {
                throw new ConstraintViolationException(problems);
            }
            this.transaction.executeWithoutResult(status -> this.articleService.createArticle(story, this.author));
            LOGGER.info("Posted the prepared story {}", folder.getFileName());
        } catch (IOException | RuntimeException e) {
            LOGGER.error("The prepared story {} could not be posted: {}", folder.getFileName(), e.toString());
            move(folder, "failed");
            return false;
        }
        deletePhotos(folder);
        return true;
    }

    /** Only once the story is saved. If it doesn't work, the story is posted all the same. */
    private static void deletePhotos(Path folder) {

        try (Stream<Path> files = Files.list(folder)) {
            for (Path file : files.filter(Files::isRegularFile)
                    .filter(file -> !file.getFileName().toString().equals(QueuedStory.TEXT_FILE)).toList()) {
                Files.delete(file);
            }
        } catch (IOException e) {
            LOGGER.warn("The photos of the posted story {} could not be deleted from the queue: {}", folder.getFileName(), e.toString());
        }
    }

    /**
     * If {@code to} already has a folder of that name, from an earlier story, this one gets "-2", "-3" and so on.
     * Otherwise it couldn't move, and would stay first in the queue for good.
     */
    private Path move(Path folder, String to) throws IOException {

        final Path into = Files.createDirectories(this.queue.resolve(to));
        final String name = folder.getFileName().toString();
        for (int copy = 1; ; copy++) {
            try {
                return Files.move(folder, into.resolve(copy == 1 ? name : name + "-" + copy));
            } catch (FileAlreadyExistsException e) {
                if (copy == 1000) {
                    throw e;
                }
            }
        }
    }
}

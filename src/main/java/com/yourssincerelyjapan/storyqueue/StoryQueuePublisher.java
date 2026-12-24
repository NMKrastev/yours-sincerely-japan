package com.yourssincerelyjapan.storyqueue;

import com.yourssincerelyjapan.exception.PicturesBusyException;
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
import org.springframework.dao.DataAccessException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Component;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionException;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * Posts prepared stories by itself, one at a time, at 10:00 and 22:00. Each story is a folder in
 * {@code waiting} (see {@link QueuedStory}); they go in name order, so start the names with 01, 02 and so on.
 * A posted story's folder moves to {@code posted}, without its photos, which the story now has itself.
 * One that can't be posted moves to {@code failed}, with everything in it.
 *
 * <p>If the site was restarting at that very time, the story is posted right after the start. The file {@code last-run}
 * says when the queue was last looked at. After a passing problem, such as a busy database, the story goes back to
 * {@code waiting} and is tried again every five minutes, for up to {@link #CATCH_UP_WITHIN}.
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
    private final Path queue;
    private final String author;
    private final CronExpression times;
    /** After a passing problem, until the story is posted. A restart needs no such note: it looks at {@code last-run}. */
    private boolean tryAgain;

    public StoryQueuePublisher(ArticleService articleService, UserService userService, Validator validator,
                               @Value("${yours.sincerely.japan.story-queue.dir:media/story-queue}") Path queue,
                               @Value("${yours.sincerely.japan.story-queue.author:}") String author,
                               @Value("${yours.sincerely.japan.story-queue.cron:0 0 10,22 * * *}") String cron) {
        this.articleService = articleService;
        this.userService = userService;
        this.validator = validator;
        this.queue = queue;
        this.author = author.trim();
        this.times = CronExpression.parse(cron);
    }

    @Scheduled(cron = "${yours.sincerely.japan.story-queue.cron:0 0 10,22 * * *}")
    public synchronized void publishOnTime() {
        publishOnTime(ZonedDateTime.now());
    }

    /** Returns whether a story was posted. */
    synchronized boolean publishOnTime(ZonedDateTime now) {
        if (this.author.isEmpty()) {
            return false;
        }
        // A minute later, because the clock may say 09:59:59 when this runs, and then the story of 10:00 would look missed.
        final ZonedDateTime run = now.plusMinutes(1);
        final ZonedDateTime due = lastDue(run);
        if (alreadyRan(due, run)) {
            LOGGER.info("The prepared story of {} was already posted as the site started", due.toLocalDateTime());
            return false;
        }
        return publishDue(due, run);
    }

    private ZonedDateTime lastDue(ZonedDateTime now) {

        ZonedDateTime last = now;
        for (ZonedDateTime due = this.times.next(now.minusDays(1)); due != null && !due.isAfter(now); due = this.times.next(due)) {
            last = due;
        }
        return last;
    }

    /** The site started at this very moment, and the catch-up was first. A time in the future is a clock put right since. */
    private boolean alreadyRan(ZonedDateTime due, ZonedDateTime now) {
        try {
            final Instant last = Instant.parse(Files.readString(this.queue.resolve(LAST_RUN)).strip());
            return !last.isBefore(due.toInstant()) && !last.isAfter(now.toInstant());
        } catch (IOException | DateTimeParseException e) {
            return false;
        }
    }

    /**
     * Returns whether a story was posted. The time of the run is saved first: if it can't be, every restart would post
     * another story, so none is posted. After a passing problem a time just before the story was {@code due} is saved
     * instead, so the story is found again.
     */
    private boolean publishDue(ZonedDateTime due, ZonedDateTime now) {

        this.tryAgain = false;
        if (!rememberRun(now)) {
            LOGGER.error("No prepared story was posted, because the time of this run could not be saved");
            return false;
        }
        try {
            return publishNext();
        } catch (PassingProblemException e) {
            LOGGER.warn("The prepared story could not be posted yet, so it is tried again soon: {}", e.getCause().toString());
            if (rememberRun(due.minusSeconds(1))) {
                this.tryAgain = true;
            } else {
                LOGGER.error("The prepared story waits for the next usual time, because this run could not be saved");
            }
            return false;
        }
    }

    @Scheduled(initialDelay = 5, fixedDelay = 5, timeUnit = TimeUnit.MINUTES)
    public synchronized void tryAgain() {
        tryAgain(ZonedDateTime.now());
    }

    /** Only after a passing problem. Otherwise it could run just before the usual time, and two stories would be posted. */
    synchronized boolean tryAgain(ZonedDateTime now) {
        return this.tryAgain && catchUp(now);
    }

    @EventListener(ApplicationReadyEvent.class)
    public synchronized void catchUp() {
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
                this.tryAgain = false;
                return false;
            }
            if (missed.plus(CATCH_UP_WITHIN).isBefore(now)) {
                LOGGER.error("The prepared story of {} could not be posted. The next one comes at the usual time",
                        missed.toLocalDateTime());
                this.tryAgain = false;
                rememberRun(now);
                return false;
            }
            LOGGER.info("Posting the prepared story of {} now", missed.toLocalDateTime());
            return publishDue(missed, now);
        } catch (IOException | RuntimeException e) {
            // Never thrown: that would stop the whole site from starting.
            LOGGER.error("The prepared story that was missed could not be posted: {}", e.toString());
            this.tryAgain = false;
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
            if (!authorHasAnAccount()) {
                LOGGER.error("Prepared stories are waiting: no account has the email in STORY_QUEUE_AUTHOR");
                return false;
            }
            return publish(next.get());
        } catch (IOException e) {
            LOGGER.error("The story queue could not be read: {}", e.toString());
            return false;
        }
    }

    /** Nothing is moved or saved yet, so any problem with the database can be tried again. */
    private boolean authorHasAnAccount() {
        try {
            return this.userService.findUserByEmail(this.author).isPresent();
        } catch (DataAccessException | TransactionException e) {
            throw new PassingProblemException(e);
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
            this.articleService.createArticle(story, this.author);
            LOGGER.info("Posted the prepared story {}", folder.getFileName());
        } catch (PicturesBusyException | CannotCreateTransactionException | PessimisticLockingFailureException e) {
            // With each of these the story is certainly not saved. Any other problem with the database may also come
            // after it was saved, and it must not be posted twice.
            try {
                move(folder, "waiting");
            } catch (IOException notMoved) {
                LOGGER.error("The prepared story {} was not posted, and could not go back to the queue from \"posted\": {}",
                        folder.getFileName(), notMoved.toString());
                return false;
            }
            throw new PassingProblemException(e);
        } catch (IOException | RuntimeException e) {
            LOGGER.error("The prepared story {} could not be posted: {}", folder.getFileName(), e.toString());
            move(folder, "failed");
            return false;
        }
        deletePhotos(folder);
        return true;
    }

    private static class PassingProblemException extends RuntimeException {

        PassingProblemException(RuntimeException cause) {
            super(cause);
        }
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

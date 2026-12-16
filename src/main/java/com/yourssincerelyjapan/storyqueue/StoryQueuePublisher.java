package com.yourssincerelyjapan.storyqueue;

import com.yourssincerelyjapan.model.dto.ArticleDTO;
import com.yourssincerelyjapan.service.ArticleService;
import com.yourssincerelyjapan.service.UserService;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Posts prepared stories by itself, one at a time, at 10:00 and 22:00. Each story is a folder in
 * {@code waiting} (see {@link QueuedStory}); they go in name order, so start the names with 01, 02 and so on.
 * A posted story's folder moves to {@code posted}, without its photos, which the story now has itself.
 * One that can't be posted moves to {@code failed}, with everything in it.
 *
 * <p>Off unless an author is set ({@code STORY_QUEUE_AUTHOR}, the email of an existing account).
 * To pause, empty {@code waiting} or unset the author.
 */
@Component
public class StoryQueuePublisher {

    private static final Logger LOGGER = LoggerFactory.getLogger(StoryQueuePublisher.class);

    private final ArticleService articleService;
    private final UserService userService;
    private final Validator validator;
    private final TransactionTemplate transaction;
    private final Path queue;
    private final String author;

    public StoryQueuePublisher(ArticleService articleService, UserService userService, Validator validator,
                               TransactionTemplate transaction,
                               @Value("${yours.sincerely.japan.story-queue.dir:media/story-queue}") Path queue,
                               @Value("${yours.sincerely.japan.story-queue.author:}") String author) {
        this.articleService = articleService;
        this.userService = userService;
        this.validator = validator;
        this.transaction = transaction;
        this.queue = queue;
        this.author = author.trim();
    }

    /** Returns whether a story was posted. */
    @Scheduled(cron = "${yours.sincerely.japan.story-queue.cron:0 0 10,22 * * *}")
    public boolean publishNext() {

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

    private Path move(Path folder, String to) throws IOException {

        final Path target = this.queue.resolve(to).resolve(folder.getFileName());
        Files.createDirectories(target.getParent());
        return Files.move(folder, target);
    }
}

package com.yourssincerelyjapan.media;

import com.yourssincerelyjapan.exception.PicturesBusyException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Gives every story photo a WebP copy of each version, about 30% smaller than the JPEG. It looks for photos without
 * one every minute, on a thread of its own, so an upload never waits for it and can't fail because of it. Until the
 * copy is there, or if it can't be made, browsers get the JPEG. {@link MissingVersions} starts it.
 */
@Component
public class WebpCopies implements DisposableBean {

    private static final Logger LOGGER = LoggerFactory.getLogger(WebpCopies.class);
    /** After this many failures in a row something is wrong with the program, not the photos: stop until the next start. */
    static final int MOST_FAILURES = 3;

    private final MediaStorage storage;
    private final PictureFiles pictureFiles;
    private final boolean enabled;
    private final ScheduledExecutorService thread = Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform().daemon().name("webp-copies").priority(Thread.MIN_PRIORITY).factory());
    /** Looked at since the start, whether a copy could be made or not. A photo's files never change. */
    private final Set<Long> seen = new HashSet<>();
    private int failures;

    public WebpCopies(MediaStorage storage, PictureFiles pictureFiles,
                      @Value("${yours.sincerely.japan.media.webp:true}") boolean enabled) {
        this.storage = storage;
        this.pictureFiles = pictureFiles;
        this.enabled = enabled;
    }

    /** Once all versions are there: each photo is looked at only once, so one added later would get no copy. */
    void start() {
        // The site may be stopping already.
        if (this.enabled && !this.thread.isShutdown()) {
            this.thread.scheduleWithFixedDelay(this::addAll, 30, 60, TimeUnit.SECONDS);
        }
    }

    @Override
    public void destroy() {
        this.thread.shutdownNow();
    }

    /** Returns how many photos got copies. */
    synchronized int addAll() {

        int added = 0;
        for (Long id : this.storage.ids(PictureKind.ARTICLE)) {
            if (this.failures >= MOST_FAILURES || Thread.currentThread().isInterrupted()) {
                break;
            }
            final boolean stored = this.storage.find(PictureKind.ARTICLE, id, MediaStorage.ORIGINAL).isPresent();
            if (!stored || !this.seen.add(id)) {
                continue;
            }
            try {
                if (this.pictureFiles.addWebp(PictureKind.ARTICLE, id)) {
                    added++;
                }
                this.failures = 0;
            } catch (PicturesBusyException e) {
                // Not a failure: uploads come first. This photo and the rest wait for the next round.
                this.seen.remove(id);
                break;
            } catch (IOException | RuntimeException e) {
                this.failures++;
                LOGGER.warn("No WebP copy of photo {}, its JPEG is served: {}", id, e.getMessage());
                if (this.failures == MOST_FAILURES) {
                    LOGGER.error("WebP copies failed {} times in a row; no more are made until the next start", MOST_FAILURES);
                }
            }
        }
        if (added > 0) {
            LOGGER.info("Made WebP copies of {} photos", added);
        }
        return added;
    }
}

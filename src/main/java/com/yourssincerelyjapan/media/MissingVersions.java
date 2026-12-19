package com.yourssincerelyjapan.media;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * After startup, makes the versions that pictures uploaded earlier don't have yet (a size added later, such as
 * the medium one for phones). It runs in the background, so the site opens at once; until a picture's new
 * version is made, its large one is served instead. Pictures that have them all are skipped in a moment.
 */
@Component
@Order(100)
public class MissingVersions implements ApplicationRunner {

    private static final Logger LOGGER = LoggerFactory.getLogger(MissingVersions.class);

    private final MediaStorage storage;
    private final PictureFiles pictureFiles;
    private final WebpCopies webpCopies;

    public MissingVersions(MediaStorage storage, PictureFiles pictureFiles, WebpCopies webpCopies) {
        this.storage = storage;
        this.pictureFiles = pictureFiles;
        this.webpCopies = webpCopies;
    }

    @Override
    public void run(ApplicationArguments args) {
        Thread.ofVirtual().name("missing-picture-versions").start(this::addAllThenWebp);
    }

    void addAllThenWebp() {
        try {
            addAll();
        } finally {
            this.webpCopies.start();
        }
    }

    /** Returns how many pictures got new versions. */
    int addAll() {
        int added = 0;
        for (PictureKind kind : PictureKind.values()) {
            for (Long id : this.storage.ids(kind)) {
                try {
                    if (this.pictureFiles.addMissingVersions(kind, id)) {
                        added++;
                    }
                } catch (RuntimeException e) {
                    LOGGER.warn("Could not add versions of picture {}/{}: {}", kind.folder(), id, e.getMessage());
                }
            }
        }
        if (added > 0) {
            LOGGER.info("Made the missing versions of {} pictures", added);
        }
        return added;
    }
}

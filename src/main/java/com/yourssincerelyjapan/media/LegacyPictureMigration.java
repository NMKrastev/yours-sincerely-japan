package com.yourssincerelyjapan.media;

import com.yourssincerelyjapan.repository.ArticlePictureRepository;
import com.yourssincerelyjapan.repository.ProfilePictureRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Base64;
import java.util.List;

/**
 * At startup, copies pictures that are still only in the database (saved before pictures were stored on disk)
 * to disk with their smaller versions. Each picture is copied in its own transaction, so one bad picture doesn't
 * stop the others; anything left is tried again at the next start. The database copy is kept for now.
 */
@Component
public class LegacyPictureMigration implements ApplicationRunner {

    private static final Logger LOGGER = LoggerFactory.getLogger(LegacyPictureMigration.class);

    private final ArticlePictureRepository articlePictures;
    private final ProfilePictureRepository profilePictures;
    private final PictureFiles pictureFiles;
    private final TransactionTemplate transaction;

    public LegacyPictureMigration(ArticlePictureRepository articlePictures, ProfilePictureRepository profilePictures,
                                  PictureFiles pictureFiles, TransactionTemplate transaction) {
        this.articlePictures = articlePictures;
        this.profilePictures = profilePictures;
        this.pictureFiles = pictureFiles;
        this.transaction = transaction;
    }

    @Override
    public void run(ApplicationArguments args) {
        final int articles = this.copyArticlePictures();
        final int profiles = this.copyProfilePictures();
        if (articles + profiles > 0) {
            LOGGER.info("Copied {} article and {} profile pictures from the database to disk", articles, profiles);
        }
    }

    int copyArticlePictures() {
        return copyEach(this.articlePictures.findIdsNotOnDisk(), id ->
                this.articlePictures.findById(id).ifPresent(picture -> {
                    this.pictureFiles.store(PictureKind.ARTICLE, id, Base64.getDecoder().decode(picture.getImageData()));
                    picture.setStoredOnDisk(true);
                }));
    }

    int copyProfilePictures() {
        return copyEach(this.profilePictures.findIdsNotOnDisk(), id ->
                this.profilePictures.findById(id).ifPresent(picture -> {
                    this.pictureFiles.store(PictureKind.PROFILE, id, Base64.getDecoder().decode(picture.getImageDataBase64()));
                    picture.setStoredOnDisk(true);
                }));
    }

    private int copyEach(List<Long> ids, java.util.function.LongConsumer copy) {
        int copied = 0;
        for (Long id : ids) {
            try {
                this.transaction.executeWithoutResult(status -> copy.accept(id));
                copied++;
            } catch (RuntimeException e) {
                LOGGER.warn("Could not copy picture {} to disk: {}", id, e.getMessage());
            }
        }
        return copied;
    }
}

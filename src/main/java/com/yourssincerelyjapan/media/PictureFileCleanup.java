package com.yourssincerelyjapan.media;

import com.yourssincerelyjapan.model.entity.ArticlePicture;
import com.yourssincerelyjapan.model.entity.UserProfilePicture;
import jakarta.persistence.PostRemove;
import org.springframework.stereotype.Component;

/**
 * Deletes a picture's files when its database row is deleted, whichever code deleted it (an article, an
 * account, an admin, a replaced profile picture), and only once that deletion is committed.
 */
@Component
public class PictureFileCleanup {

    private final MediaStorage storage;

    public PictureFileCleanup(MediaStorage storage) {
        this.storage = storage;
    }

    @PostRemove
    public void afterDelete(Object entity) {
        if (entity instanceof ArticlePicture picture && picture.getId() != null) {
            this.storage.deleteAfterCommit(PictureKind.ARTICLE, picture.getId());
        } else if (entity instanceof UserProfilePicture picture && picture.getId() != null) {
            this.storage.deleteAfterCommit(PictureKind.PROFILE, picture.getId());
        }
    }
}

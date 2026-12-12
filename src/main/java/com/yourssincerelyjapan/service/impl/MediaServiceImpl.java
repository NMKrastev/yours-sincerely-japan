package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.DreamRepository;
import com.yourssincerelyjapan.media.ImageSize;
import com.yourssincerelyjapan.media.PictureFiles;
import com.yourssincerelyjapan.media.PictureKind;
import com.yourssincerelyjapan.model.dto.ImageContentDTO;
import com.yourssincerelyjapan.repository.ArticlePictureRepository;
import com.yourssincerelyjapan.repository.ProfilePictureRepository;
import com.yourssincerelyjapan.service.MediaService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Base64;
import java.util.Optional;

@Service
public class MediaServiceImpl implements MediaService {

    private final ArticleRepository articleRepository;
    private final DreamRepository dreamRepository;
    private final ArticlePictureRepository articlePictureRepository;
    private final ProfilePictureRepository profilePictureRepository;
    private final PictureFiles pictureFiles;

    public MediaServiceImpl(ArticleRepository articleRepository,
                            DreamRepository dreamRepository,
                            ArticlePictureRepository articlePictureRepository,
                            ProfilePictureRepository profilePictureRepository,
                            PictureFiles pictureFiles) {

        this.articleRepository = articleRepository;
        this.dreamRepository = dreamRepository;
        this.articlePictureRepository = articlePictureRepository;
        this.profilePictureRepository = profilePictureRepository;
        this.pictureFiles = pictureFiles;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ImageContentDTO> getArticlePicture(Long id, ImageSize size) {

        return this.articlePictureRepository
                .findById(id)
                .flatMap(picture -> picture.isStoredOnDisk()
                        ? this.pictureFiles.load(PictureKind.ARTICLE, id, size, picture.getType())
                        : fromDatabase(picture.getType(), picture.getImageData()));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isArticlePictureHidden(Long id) {

        // Photos of dreams are kept together with those of stories.
        return this.articleRepository.isPictureHidden(id) || this.dreamRepository.isPictureHidden(id);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ImageContentDTO> getProfilePicture(Long id, ImageSize size) {

        return this.profilePictureRepository
                .findById(id)
                .flatMap(picture -> picture.isStoredOnDisk()
                        ? this.pictureFiles.load(PictureKind.PROFILE, id, size, picture.getType())
                        : fromDatabase(picture.getType(), picture.getImageDataBase64()));
    }

    /** A picture not yet copied to disk: served from its base64 text, original size, safe image types only. */
    static Optional<ImageContentDTO> fromDatabase(String type, String base64Data) {

        final String contentType = PictureFiles.normalizeType(type);
        if (contentType == null || base64Data == null || !PictureFiles.SERVABLE_IMAGE_TYPES.contains(contentType)) {
            return Optional.empty();
        }

        try {
            return Optional.of(new ImageContentDTO(contentType, Base64.getDecoder().decode(base64Data)));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}

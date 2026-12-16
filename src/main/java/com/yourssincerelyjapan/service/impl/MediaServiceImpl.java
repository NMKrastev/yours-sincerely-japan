package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.DreamRepository;
import com.yourssincerelyjapan.media.ImageSize;
import com.yourssincerelyjapan.media.PictureFiles;
import com.yourssincerelyjapan.media.PictureKind;
import com.yourssincerelyjapan.model.dto.ImageContentDTO;
import com.yourssincerelyjapan.model.dto.PictureDimensionsDTO;
import com.yourssincerelyjapan.model.entity.ArticlePicture;
import com.yourssincerelyjapan.repository.ArticlePictureRepository;
import com.yourssincerelyjapan.repository.ProfilePictureRepository;
import com.yourssincerelyjapan.service.MediaService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Optional;

@Service
public class MediaServiceImpl implements MediaService {

    private final ArticleRepository articleRepository;
    private final DreamRepository dreamRepository;
    private final ArticlePictureRepository articlePictureRepository;
    private final ProfilePictureRepository profilePictureRepository;
    private final PictureFiles pictureFiles;
    /** A picture's bytes never change for a given id, so its size is read once. */
    private final Map<Long, PictureDimensionsDTO> articlePictureDimensions = new ConcurrentHashMap<>();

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
    public Optional<ImageContentDTO> getArticlePictureAsWebp(Long id, ImageSize size) {

        return this.articlePictureRepository
                .findById(id)
                .filter(ArticlePicture::isStoredOnDisk)
                .flatMap(picture -> this.pictureFiles.loadWebp(PictureKind.ARTICLE, id, size));
    }

    @Override
    public Optional<PictureDimensionsDTO> getArticlePictureDimensions(Long id) {

        final PictureDimensionsDTO known = this.articlePictureDimensions.get(id);
        if (known != null) {
            return Optional.of(known);
        }

        final Optional<PictureDimensionsDTO> read = this.getArticlePicture(id, ImageSize.LARGE)
                .flatMap(image -> readDimensions(image.data()));
        read.ifPresent(dimensions -> this.articlePictureDimensions.put(id, dimensions));
        return read;
    }

    /** Reads only the picture's header, not the whole image. */
    private static Optional<PictureDimensionsDTO> readDimensions(byte[] data) {

        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            final Iterator<ImageReader> readers = input == null ? null : ImageIO.getImageReaders(input);
            if (readers == null || !readers.hasNext()) {
                return Optional.empty();
            }
            final ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                return Optional.of(new PictureDimensionsDTO(reader.getWidth(0), reader.getHeight(0)));
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            return Optional.empty();
        }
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

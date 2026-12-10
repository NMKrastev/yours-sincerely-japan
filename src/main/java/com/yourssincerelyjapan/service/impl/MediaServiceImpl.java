package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.model.dto.ImageContentDTO;
import com.yourssincerelyjapan.repository.ArticlePictureRepository;
import com.yourssincerelyjapan.repository.ProfilePictureRepository;
import com.yourssincerelyjapan.service.MediaService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Base64;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

@Service
public class MediaServiceImpl implements MediaService {

    /**
     * The content type of a picture comes from whoever uploaded it. Only these are served, so an upload
     * labelled text/html or image/svg+xml can never run as a page or script on this site.
     */
    static final Set<String> SERVABLE_IMAGE_TYPES = Set.of("image/png", "image/jpeg", "image/gif", "image/webp");

    private final ArticlePictureRepository articlePictureRepository;
    private final ProfilePictureRepository profilePictureRepository;

    public MediaServiceImpl(ArticlePictureRepository articlePictureRepository,
                            ProfilePictureRepository profilePictureRepository) {

        this.articlePictureRepository = articlePictureRepository;
        this.profilePictureRepository = profilePictureRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ImageContentDTO> getArticlePicture(Long id) {

        return this.articlePictureRepository
                .findById(id)
                .flatMap(picture -> toImage(picture.getType(), picture.getImageData()));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ImageContentDTO> getProfilePicture(Long id) {

        return this.profilePictureRepository
                .findById(id)
                .flatMap(picture -> toImage(picture.getType(), picture.getImageDataBase64()));
    }

    static Optional<ImageContentDTO> toImage(String type, String base64Data) {

        if (type == null || base64Data == null) {
            return Optional.empty();
        }

        String contentType = type.trim().toLowerCase(Locale.ROOT);
        if (contentType.equals("image/jpg")) {
            contentType = "image/jpeg";
        }

        if (!SERVABLE_IMAGE_TYPES.contains(contentType)) {
            return Optional.empty();
        }

        try {
            return Optional.of(new ImageContentDTO(contentType, Base64.getDecoder().decode(base64Data)));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}

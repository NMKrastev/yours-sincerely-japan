package com.yourssincerelyjapan.service;

import com.yourssincerelyjapan.media.ImageSize;
import com.yourssincerelyjapan.model.dto.ImageContentDTO;

import java.util.Optional;

public interface MediaService {

    Optional<ImageContentDTO> getArticlePicture(Long id, ImageSize size);

    Optional<ImageContentDTO> getProfilePicture(Long id, ImageSize size);

    /** True for a photo of a story that only admins may see. */
    boolean isArticlePictureHidden(Long id);
}

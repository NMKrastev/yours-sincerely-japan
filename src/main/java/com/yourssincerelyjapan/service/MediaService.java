package com.yourssincerelyjapan.service;

import com.yourssincerelyjapan.media.ImageSize;
import com.yourssincerelyjapan.model.dto.ImageContentDTO;
import com.yourssincerelyjapan.model.dto.PictureDimensionsDTO;

import java.util.Optional;

public interface MediaService {

    Optional<ImageContentDTO> getArticlePicture(Long id, ImageSize size);

    /** The width and height of an article picture's large version, the one share previews use. */
    Optional<PictureDimensionsDTO> getArticlePictureDimensions(Long id);

    Optional<ImageContentDTO> getProfilePicture(Long id, ImageSize size);

    /** True for a photo of a story that only admins may see. */
    boolean isArticlePictureHidden(Long id);
}

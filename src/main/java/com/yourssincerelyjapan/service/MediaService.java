package com.yourssincerelyjapan.service;

import com.yourssincerelyjapan.media.ImageSize;
import com.yourssincerelyjapan.model.dto.ImageContentDTO;
import com.yourssincerelyjapan.model.dto.PictureDimensionsDTO;

import java.util.Optional;

public interface MediaService {

    Optional<ImageContentDTO> getArticlePicture(Long id, ImageSize size);

    /** The same picture as WebP, which is smaller, if a copy has been made. Only for browsers that can show it. */
    Optional<ImageContentDTO> getArticlePictureAsWebp(Long id, ImageSize size);

    /** The width and height of an article picture's large version, the one share previews use. */
    Optional<PictureDimensionsDTO> getArticlePictureDimensions(Long id);

    Optional<ImageContentDTO> getProfilePicture(Long id, ImageSize size);

    /** Whether only admins may see this profile picture. */
    boolean isProfilePictureHidden(Long id);

    /** True for a photo of a story that only admins may see. */
    boolean isArticlePictureHidden(Long id);
}

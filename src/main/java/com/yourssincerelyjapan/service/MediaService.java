package com.yourssincerelyjapan.service;

import com.yourssincerelyjapan.model.dto.ImageContentDTO;

import java.util.Optional;

public interface MediaService {

    Optional<ImageContentDTO> getArticlePicture(Long id);

    Optional<ImageContentDTO> getProfilePicture(Long id);
}

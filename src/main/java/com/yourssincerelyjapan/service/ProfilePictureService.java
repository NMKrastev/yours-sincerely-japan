package com.yourssincerelyjapan.service;

import com.yourssincerelyjapan.media.PreparedPicture;
import com.yourssincerelyjapan.model.entity.UserProfilePicture;
import org.springframework.web.multipart.MultipartFile;

import java.util.function.Function;

public interface ProfilePictureService {

    /**
     * Opens the upload and makes its versions, then calls {@code save}, which starts the transaction. Without an upload
     * it gets null.
     */
    <T> T prepareAndSave(MultipartFile image, Function<PreparedPicture, T> save);

    UserProfilePicture saveProfilePicture(PreparedPicture picture);

    void deleteProfilePicture(UserProfilePicture profilePicture);
}

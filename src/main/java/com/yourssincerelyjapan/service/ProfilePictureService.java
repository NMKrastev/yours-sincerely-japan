package com.yourssincerelyjapan.service;

import com.yourssincerelyjapan.media.PreparedPicture;
import com.yourssincerelyjapan.model.entity.UserProfilePicture;
import org.springframework.web.multipart.MultipartFile;

public interface ProfilePictureService {

    /** Opens the upload and makes its versions. Before the transaction that saves it, see {@link PreparedPicture}. */
    PreparedPicture prepare(MultipartFile image);

    UserProfilePicture saveProfilePicture(PreparedPicture picture);

    void deleteProfilePicture(UserProfilePicture profilePicture);
}

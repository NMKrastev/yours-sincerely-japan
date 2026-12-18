package com.yourssincerelyjapan.service.impl;

import org.springframework.transaction.annotation.Transactional;
import com.yourssincerelyjapan.exception.UnreadablePictureException;
import com.yourssincerelyjapan.model.entity.UserProfilePicture;
import com.yourssincerelyjapan.repository.ProfilePictureRepository;
import com.yourssincerelyjapan.service.ProfilePictureService;
import com.yourssincerelyjapan.media.PictureFiles;
import com.yourssincerelyjapan.media.PictureKind;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;

@Service
public class ProfilePictureServiceImpl implements ProfilePictureService {

    private final ProfilePictureRepository pictureRepository;
    private final PictureFiles pictureFiles;

    public ProfilePictureServiceImpl(ProfilePictureRepository pictureRepository, PictureFiles pictureFiles) {

        this.pictureRepository = pictureRepository;
        this.pictureFiles = pictureFiles;
    }

    @Override
    @Transactional
    public UserProfilePicture saveProfilePicture(MultipartFile image) {

        final byte[] bytes;
        try {
            bytes = image.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }

        // Saved first for its id, which names its folder on disk.
        final UserProfilePicture picture = this.pictureRepository.save(UserProfilePicture
                .builder()
                .name(image.getOriginalFilename())
                .type(image.getContentType())
                .storedOnDisk(true)
                .build());
        final int versions;
        try {
            versions = this.pictureFiles.store(PictureKind.PROFILE, picture.getId(), bytes);
        } catch (RuntimeException e) {
            this.pictureFiles.delete(PictureKind.PROFILE, picture.getId());
            throw e;
        }
        if (versions == 0) {
            this.pictureFiles.delete(PictureKind.PROFILE, picture.getId());
            throw new UnreadablePictureException(image.getOriginalFilename());
        }
        return picture;
    }

    @Override
    public void deleteProfilePicture(UserProfilePicture profilePicture) {

        // Its files are deleted by PictureFileCleanup once this is committed.
        this.pictureRepository.delete(profilePicture);
    }
}

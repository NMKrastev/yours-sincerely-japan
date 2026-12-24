package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.media.PictureFiles;
import com.yourssincerelyjapan.media.PictureKind;
import com.yourssincerelyjapan.media.PreparedPicture;
import com.yourssincerelyjapan.model.entity.UserProfilePicture;
import com.yourssincerelyjapan.repository.ProfilePictureRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.mock.web.MockMultipartFile;

import java.util.List;


import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProfilePictureServiceImplTest {

    @Mock
    private ProfilePictureRepository pictureRepository;

    @Mock
    private PictureFiles pictureFiles;

    private ProfilePictureServiceImpl pictureService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);

        pictureService = new ProfilePictureServiceImpl(pictureRepository, pictureFiles);
    }

    @Test
    void saveProfilePicture() {

        final PreparedPicture prepared = new PreparedPicture(getImage(), List.of());

        when(pictureRepository.save(any())).thenAnswer(invocation -> {
            UserProfilePicture picture = invocation.getArgument(0);
            org.springframework.test.util.ReflectionTestUtils.setField(picture, "id", 7L);
            return picture;
        });

        UserProfilePicture savedProfilePicture = pictureService.saveProfilePicture(prepared);

        assertNotNull(savedProfilePicture);
        assertEquals("test.jpg", savedProfilePicture.getName());
        assertEquals("image/jpeg", savedProfilePicture.getType());
        assertEquals(true, savedProfilePicture.isStoredOnDisk());
        verify(pictureFiles).store(PictureKind.PROFILE, 7L, prepared);
    }

    @Test
    void deleteProfilePicture() {

        UserProfilePicture mockProfilePicture = getProfilePicture();

        pictureService.deleteProfilePicture(mockProfilePicture);

        verify(pictureRepository).delete(mockProfilePicture);
    }

    private static MockMultipartFile getImage() {
        return new MockMultipartFile(
                "image",
                "test.jpg",
                "image/jpeg",
                "Mock image content".getBytes()
        );
    }

    private static UserProfilePicture getProfilePicture() {
        return UserProfilePicture.builder()
                .name("test.jpg")
                .type("image/jpeg")
                .build();
    }
}
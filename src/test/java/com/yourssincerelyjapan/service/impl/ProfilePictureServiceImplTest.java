package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.media.PictureFiles;
import com.yourssincerelyjapan.media.PictureKind;
import com.yourssincerelyjapan.model.entity.UserProfilePicture;
import com.yourssincerelyjapan.repository.ProfilePictureRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.mock.web.MockMultipartFile;

import java.util.Base64;

import static org.mockito.ArgumentMatchers.anyLong;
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
        when(pictureFiles.store(any(), anyLong(), any())).thenReturn(3);

        pictureService = new ProfilePictureServiceImpl(pictureRepository, pictureFiles);
    }

    @Test
    void saveProfilePicture() {

        MockMultipartFile multipartFile = getImage();

        when(pictureRepository.save(any())).thenAnswer(invocation -> {
            UserProfilePicture picture = invocation.getArgument(0);
            org.springframework.test.util.ReflectionTestUtils.setField(picture, "id", 7L);
            return picture;
        });

        UserProfilePicture savedProfilePicture = pictureService.saveProfilePicture(multipartFile);

        assertNotNull(savedProfilePicture);
        assertEquals("test.jpg", savedProfilePicture.getName());
        assertEquals("image/jpeg", savedProfilePicture.getType());
        assertEquals(true, savedProfilePicture.isStoredOnDisk());
        assertEquals(null, savedProfilePicture.getImageDataBase64());
        verify(pictureFiles).store(PictureKind.PROFILE, 7L, "Mock image content".getBytes());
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
                .imageDataBase64(Base64.getEncoder().encodeToString("Mock image content".getBytes()))
                .build();
    }
}
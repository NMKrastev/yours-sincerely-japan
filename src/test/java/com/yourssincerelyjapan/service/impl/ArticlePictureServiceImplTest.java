package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.media.PictureFiles;
import com.yourssincerelyjapan.media.PictureKind;
import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.ArticlePicture;
import com.yourssincerelyjapan.repository.ArticlePictureRepository;
import com.yourssincerelyjapan.service.ArticlePictureService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;


class ArticlePictureServiceImplTest {

    @Mock
    private ArticlePictureRepository articlePictureRepository;

    @Mock
    private PictureFiles pictureFiles;

    private ArticlePictureService articlePictureService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        when(pictureFiles.store(any(), anyLong(), any())).thenReturn(3);
        articlePictureService = new ArticlePictureServiceImpl(articlePictureRepository, pictureFiles);
    }

    @Test
    void saveArticlePictures() throws IOException {

        MultipartFile mockImage = mock(MultipartFile.class);
        when(mockImage.getBytes()).thenReturn(new byte[]{1, 2, 3});
        when(mockImage.getOriginalFilename()).thenReturn("test.jpg");
        when(mockImage.getContentType()).thenReturn("image/jpeg");
        MultipartFile emptyField = mock(MultipartFile.class);
        when(emptyField.isEmpty()).thenReturn(true);

        when(articlePictureRepository.save(any(ArticlePicture.class))).thenAnswer(invocation -> {
            ArticlePicture picture = invocation.getArgument(0);
            org.springframework.test.util.ReflectionTestUtils.setField(picture, "id", 42L);
            return picture;
        });

        List<ArticlePicture> result = articlePictureService.saveArticlePictures(List.of(mockImage, emptyField));

        assertEquals(1, result.size());
        assertEquals("test.jpg", result.get(0).getName());
        assertEquals(true, result.get(0).isStoredOnDisk());
        assertEquals(null, result.get(0).getImageData());
        verify(pictureFiles).store(PictureKind.ARTICLE, 42L, new byte[]{1, 2, 3});
    }

    @Test
    void whenALaterPhotoCantBeHandledTheEarlierOnesLeaveNoFilesBehind() throws IOException {

        final java.util.concurrent.atomic.AtomicLong ids = new java.util.concurrent.atomic.AtomicLong(100);
        when(articlePictureRepository.save(any(ArticlePicture.class))).thenAnswer(invocation -> {
            ArticlePicture picture = invocation.getArgument(0);
            org.springframework.test.util.ReflectionTestUtils.setField(picture, "id", ids.incrementAndGet());
            return picture;
        });
        // Photos 101 and 102 are stored; photo 103 waits too long for its turn.
        when(pictureFiles.store(eq(PictureKind.ARTICLE), eq(103L), any()))
                .thenThrow(new com.yourssincerelyjapan.exception.PicturesBusyException());

        final List<MultipartFile> photos = List.of(photo("a.jpg"), photo("b.jpg"), photo("c.jpg"));
        assertThrows(com.yourssincerelyjapan.exception.PicturesBusyException.class,
                () -> articlePictureService.saveArticlePictures(photos));

        verify(pictureFiles).delete(PictureKind.ARTICLE, 101L);
        verify(pictureFiles).delete(PictureKind.ARTICLE, 102L);
        verify(pictureFiles).delete(PictureKind.ARTICLE, 103L);
    }

    private static MultipartFile photo(String name) throws IOException {
        MultipartFile photo = mock(MultipartFile.class);
        when(photo.getBytes()).thenReturn(new byte[]{1, 2, 3});
        when(photo.getOriginalFilename()).thenReturn(name);
        when(photo.getContentType()).thenReturn("image/jpeg");
        return photo;
    }

    @Test
    void deleteArticlePictures() {

        Article article = getArticle();

        articlePictureService.deleteArticlePictures(article);

        verify(articlePictureRepository, times(1)).deleteAll(article.getPictures());

    }

    private List<ArticlePicture> getArticlePictures() {

        return List.of(ArticlePicture
                .builder()
                .name("test")
                .type("image/jpeg")
                .imageData("dawdawdawd")
                .build());
    }

    private Article getArticle() {

        return Article
                .builder()
                .title("test")
                .content("test 123 123")
                .pictures(getArticlePictures())
                .build();
    }
}
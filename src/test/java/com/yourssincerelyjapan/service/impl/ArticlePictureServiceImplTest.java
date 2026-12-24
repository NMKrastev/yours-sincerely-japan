package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.media.PictureFiles;
import com.yourssincerelyjapan.media.PictureKind;
import com.yourssincerelyjapan.media.PreparedPicture;
import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.ArticlePicture;
import com.yourssincerelyjapan.repository.ArticlePictureRepository;
import com.yourssincerelyjapan.service.ArticlePictureService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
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
        when(pictureFiles.prepare(any(), any())).thenAnswer(call -> new PreparedPicture(call.getArgument(1), Map.of()));
        articlePictureService = new ArticlePictureServiceImpl(articlePictureRepository, pictureFiles);
    }

    @Test
    void saveArticlePictures() {

        MultipartFile mockImage = mock(MultipartFile.class);
        when(mockImage.getOriginalFilename()).thenReturn("test.jpg");
        when(mockImage.getContentType()).thenReturn("image/jpeg");
        MultipartFile emptyField = mock(MultipartFile.class);
        when(emptyField.isEmpty()).thenReturn(true);

        when(articlePictureRepository.save(any(ArticlePicture.class))).thenAnswer(invocation -> {
            ArticlePicture picture = invocation.getArgument(0);
            org.springframework.test.util.ReflectionTestUtils.setField(picture, "id", 42L);
            return picture;
        });

        final List<PreparedPicture> prepared = articlePictureService.prepare(List.of(mockImage, emptyField));
        List<ArticlePicture> result = articlePictureService.saveArticlePictures(prepared);

        assertEquals(1, result.size());
        assertEquals("test.jpg", result.get(0).getName());
        assertEquals(true, result.get(0).isStoredOnDisk());
        verify(pictureFiles).store(PictureKind.ARTICLE, 42L, prepared.get(0));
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
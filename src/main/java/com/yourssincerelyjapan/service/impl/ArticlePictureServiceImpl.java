package com.yourssincerelyjapan.service.impl;

import org.springframework.transaction.annotation.Transactional;
import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.ArticlePicture;
import com.yourssincerelyjapan.repository.ArticlePictureRepository;
import com.yourssincerelyjapan.service.ArticlePictureService;
import com.yourssincerelyjapan.media.PictureFiles;
import com.yourssincerelyjapan.media.PictureKind;
import com.yourssincerelyjapan.media.PreparedPicture;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;

@Service
public class ArticlePictureServiceImpl implements ArticlePictureService {

    private final ArticlePictureRepository articlePictureRepository;
    private final PictureFiles pictureFiles;

    public ArticlePictureServiceImpl(ArticlePictureRepository articlePictureRepository, PictureFiles pictureFiles) {

        this.articlePictureRepository = articlePictureRepository;
        this.pictureFiles = pictureFiles;
    }

    @Override
    public List<PreparedPicture> prepare(List<MultipartFile> uploadImages) {

        return uploadImages == null ? List.of() : uploadImages.stream()
                .filter(image -> image != null && !image.isEmpty())
                .map(image -> this.pictureFiles.prepare(PictureKind.ARTICLE, image))
                .toList();
    }

    @Override
    @Transactional
    public List<ArticlePicture> saveArticlePictures(List<PreparedPicture> pictures) {

        final List<ArticlePicture> saved = new ArrayList<>();
        for (PreparedPicture prepared : pictures) {
            // Saved first for its id, which names its folder on disk.
            final ArticlePicture picture = this.articlePictureRepository.save(ArticlePicture
                    .builder()
                    .name(prepared.file().getOriginalFilename())
                    .type(prepared.file().getContentType())
                    .storedOnDisk(true)
                    .build());
            saved.add(picture);
            // With any exception the database forgets all of them, and PictureFiles deletes their files.
            this.pictureFiles.store(PictureKind.ARTICLE, picture.getId(), prepared);
        }

        return saved;
    }

    @Override
    public void deleteArticlePictures(Article article) {

        this.deletePictures(article.getPictures());
    }

    @Override
    public void deletePictures(List<ArticlePicture> pictures) {

        // Their files are deleted by PictureFileCleanup once this is committed.
        this.articlePictureRepository.deleteAll(pictures);
    }
}

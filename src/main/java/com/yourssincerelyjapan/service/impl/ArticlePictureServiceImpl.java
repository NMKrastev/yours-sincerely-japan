package com.yourssincerelyjapan.service.impl;

import org.springframework.transaction.annotation.Transactional;
import com.yourssincerelyjapan.exception.UnreadablePictureException;
import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.ArticlePicture;
import com.yourssincerelyjapan.repository.ArticlePictureRepository;
import com.yourssincerelyjapan.service.ArticlePictureService;
import com.yourssincerelyjapan.media.PictureFiles;
import com.yourssincerelyjapan.media.PictureKind;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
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
    @Transactional
    public List<ArticlePicture> saveArticlePictures(List<MultipartFile> uploadImages) {

        final List<ArticlePicture> saved = new ArrayList<>();
        if (uploadImages == null) {
            return saved;
        }

        for (MultipartFile image : uploadImages) {
            if (image == null || image.isEmpty()) {
                continue;
            }

            final byte[] bytes;
            try {
                bytes = image.getBytes();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }

            // Saved first for its id, which names its folder on disk.
            final ArticlePicture picture = this.articlePictureRepository.save(ArticlePicture
                    .builder()
                    .name(image.getOriginalFilename())
                    .type(image.getContentType())
                    .storedOnDisk(true)
                    .build());
            saved.add(picture);
            final int versions;
            try {
                versions = this.pictureFiles.store(PictureKind.ARTICLE, picture.getId(), bytes);
            } catch (RuntimeException e) {
                // E.g. the site was too busy for this photo: the database forgets all of them, so must the disk.
                saved.forEach(stored -> this.pictureFiles.delete(PictureKind.ARTICLE, stored.getId()));
                throw e;
            }
            if (versions == 0) {
                // The database forgets all of them with the exception; their files have to go too.
                saved.forEach(stored -> this.pictureFiles.delete(PictureKind.ARTICLE, stored.getId()));
                throw new UnreadablePictureException(image.getOriginalFilename());
            }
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

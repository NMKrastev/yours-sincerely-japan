package com.yourssincerelyjapan.service;


import com.yourssincerelyjapan.media.PreparedPicture;
import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.ArticlePicture;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

public interface ArticlePictureService {

    /** Opens the uploads and makes their versions, then calls {@code save}, which starts the transaction. */
    <T> T prepareAndSave(List<MultipartFile> uploadImages, Function<List<PreparedPicture>, T> save);

    default List<ArticlePicture> saveArticlePictures(List<PreparedPicture> pictures) {
        return this.saveArticlePictures(pictures, null);
    }

    /** @param descriptions what they show, by their place in the list from 0; may be null */
    List<ArticlePicture> saveArticlePictures(List<PreparedPicture> pictures, Map<Integer, String> descriptions);

    /** @param descriptions by the photos' ids; may be null. Only this story's own photos, and only those that are in it. */
    void describePictures(Article article, Map<Long, String> descriptions);

    void deleteArticlePictures(Article article);

    void deletePictures(List<ArticlePicture> pictures);
}

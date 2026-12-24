package com.yourssincerelyjapan.service;


import com.yourssincerelyjapan.media.PreparedPicture;
import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.ArticlePicture;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.function.Function;

public interface ArticlePictureService {

    /** Opens the uploads and makes their versions, then calls {@code save}, which starts the transaction. */
    <T> T prepareAndSave(List<MultipartFile> uploadImages, Function<List<PreparedPicture>, T> save);

    List<ArticlePicture> saveArticlePictures(List<PreparedPicture> pictures);

    void deleteArticlePictures(Article article);

    void deletePictures(List<ArticlePicture> pictures);
}

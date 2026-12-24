package com.yourssincerelyjapan.service;


import com.yourssincerelyjapan.media.PreparedPicture;
import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.ArticlePicture;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface ArticlePictureService {

    /** Opens the uploads and makes their versions. Before the transaction that saves them, see {@link PreparedPicture}. */
    List<PreparedPicture> prepare(List<MultipartFile> uploadImages);

    List<ArticlePicture> saveArticlePictures(List<PreparedPicture> pictures);

    void deleteArticlePictures(Article article);

    void deletePictures(List<ArticlePicture> pictures);
}

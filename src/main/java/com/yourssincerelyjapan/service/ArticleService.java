package com.yourssincerelyjapan.service;

import com.yourssincerelyjapan.model.dto.ArticleDTO;
import com.yourssincerelyjapan.model.dto.index.GetArticleDTO;
import com.yourssincerelyjapan.model.entity.Category;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.List;

public interface ArticleService {

    /** Saves a new story and returns its id. */
    Long createArticle(ArticleDTO newArticleDTO, String username);

    /** The story as readers see it: one whose writer's posts are hidden is "not found". */
    GetArticleDTO getSingleArticle(Long id);

    /** The story for its edit form. Only its author or an admin gets it. */
    GetArticleDTO getArticleToEdit(Long id, UserDetails principal);

    /** The newest stories across all categories, for the home page. */
    List<GetArticleDTO> findLatestStories();

    /** Up to three other stories to read next: from the story's first category, then the newest ones. */
    List<GetArticleDTO> findMoreStories(Long id);

    Page<GetArticleDTO> findUserArticles(Pageable pageable, UserDetails principal);

    Page<GetArticleDTO> findAllArticlesFromCategory(Pageable pageable, Category category);

    boolean saveEditedArticle(Long id, ArticleDTO articleDTO, UserDetails principal);

    boolean deleteArticle(Long id, UserDetails principal);

}

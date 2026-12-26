package com.yourssincerelyjapan.service.impl;

import java.util.LinkedHashSet;
import com.yourssincerelyjapan.utils.Tags;
import com.yourssincerelyjapan.exception.ResourceNotFoundException;
import com.yourssincerelyjapan.exception.StoryChangedMeanwhileException;
import com.yourssincerelyjapan.event.OnArticleDeletionEvent;
import com.yourssincerelyjapan.media.PreparedPicture;
import com.yourssincerelyjapan.model.dto.ArticleDTO;
import com.yourssincerelyjapan.model.dto.index.GetArticleDTO;
import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.ArticlePicture;
import com.yourssincerelyjapan.model.entity.Category;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.CategoryEnum;
import com.yourssincerelyjapan.model.mapper.ArticleMapper;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.StorySearch;
import com.yourssincerelyjapan.service.ArticlePictureService;
import com.yourssincerelyjapan.service.ArticleService;
import com.yourssincerelyjapan.service.CategoryService;
import com.yourssincerelyjapan.service.UserService;
import com.yourssincerelyjapan.utils.SecurityUtils;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.yourssincerelyjapan.constant.AppConstants.*;

@Service
public class ArticleServiceImpl implements ArticleService {

    /** In the row under a story. */
    private static final int MORE_STORIES = 3;

    private final ArticleRepository articleRepository;
    private final UserService userService;
    private final CategoryService categoryService;
    private final ArticlePictureService articlePictureService;
    private final ArticleMapper articleMapper;
    private final ApplicationEventPublisher eventPublisher;
    private final TransactionTemplate transaction;

    public ArticleServiceImpl(ArticleRepository articleRepository, UserService userService,
                              CategoryService categoryService, ArticlePictureService articlePictureService,
                              ArticleMapper articleMapper, ApplicationEventPublisher eventPublisher,
                              TransactionTemplate transaction) {

        this.articleRepository = articleRepository;
        this.userService = userService;
        this.categoryService = categoryService;
        this.articlePictureService = articlePictureService;
        this.articleMapper = articleMapper;
        this.eventPublisher = eventPublisher;
        this.transaction = transaction;
    }

    @Override
    public Long createArticle(ArticleDTO newArticleDTO, String username) {

        return this.articlePictureService.prepareAndSave(newArticleDTO.getUploadImages(), pictures ->
                this.transaction.execute(status -> this.createArticle(newArticleDTO, pictures, username)));
    }

    private Long createArticle(ArticleDTO newArticleDTO, List<PreparedPicture> pictures, String username) {

        final Article newArticle = this.articleMapper.newArticleDtoToArticle(newArticleDTO);

        final List<Category> selectedCategories =
                this.categoryService.getSelectedCategories(newArticleDTO.getSelected());

        newArticle.setCategories(selectedCategories);
        newArticle.setTags(new LinkedHashSet<>(Tags.parse(newArticleDTO.getTags())));

        final List<ArticlePicture> savedArticlePictures =
                this.articlePictureService.saveArticlePictures(pictures, newArticleDTO.getNewDescriptions());
        newArticle.setPictures(savedArticlePictures);

        final User articleOwner = this.userService
                .findUserByEmail(username)
                .orElseThrow(() -> new IllegalArgumentException(String.format(USER_WITH_USERNAME_NOT_FOUND, username)));
        newArticle.setUser(articleOwner);
        newArticle.setCreatedOn(LocalDateTime.now());

        final Article savedArticle = this.articleRepository.save(newArticle);

        return savedArticle.getId();
    }

    @Override
    @Transactional(readOnly = true)
    public GetArticleDTO getSingleArticle(Long id) {

        return this.articleMapper
                .articleToGetArticleDto(this.articleRepository
                        .findById(id)
                        .filter(article -> article.getUser() == null || !article.getUser().isPostsHidden())
                        .orElseThrow(() -> new ResourceNotFoundException(String.format(ARTICLE_WITH_ID_NOT_FOUND, id))));
    }

    @Override
    @Transactional(readOnly = true)
    public GetArticleDTO getArticleToEdit(Long id, UserDetails principal) {

        final Article article = this.articleRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(String.format(ARTICLE_WITH_ID_NOT_FOUND, id)));

        if (!SecurityUtils.isOwnerOrAdmin(article.getUser(), principal)) {
            throw new AccessDeniedException(ARTICLE_EDIT_NOT_ALLOWED);
        }

        return this.articleMapper.articleToGetArticleDto(article);
    }

    @Override
    @Transactional(readOnly = true)
    public List<GetArticleDTO> findLatestStories() {

        return this.articleRepository
                .findTop6ByOrderByCreatedOnDesc()
                .stream()
                .map(this.articleMapper::articleToGetArticleDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<GetArticleDTO> findFeedStories() {

        return this.articleRepository
                .findTop20ByOrderByCreatedOnDesc()
                .stream()
                .map(this.articleMapper::articleToGetArticleDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<GetArticleDTO> findMoreStories(Long id) {

        final Article article = this.articleRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(String.format(ARTICLE_WITH_ID_NOT_FOUND, id)));

        final List<Article> stories = new ArrayList<>();

        if (!article.getCategories().isEmpty()) {
            stories.addAll(this.articleRepository.findNewestInCategory(
                    article.getCategories().get(0), Set.of(id), Limit.of(MORE_STORIES)));
        }

        // Not enough in its own category: the newest of all fill the row.
        if (stories.size() < MORE_STORIES) {
            final Set<Long> leftOut = new HashSet<>(Set.of(id));
            stories.forEach(story -> leftOut.add(story.getId()));
            stories.addAll(this.articleRepository.findNewest(leftOut, Limit.of(MORE_STORIES - stories.size())));
        }

        return stories
                .stream()
                .map(this.articleMapper::articleToGetArticleDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<GetArticleDTO> findNewestStories(Collection<CategoryEnum> categories) {

        return this.articleRepository
                .findNewestInCategories(categories)
                .stream()
                .map(this.articleMapper::articleToGetArticleDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<GetArticleDTO> findUserArticles(Pageable pageable, UserDetails principal) {

        final User user = this.userService
                .findUserByEmail(principal.getUsername())
                .orElseThrow(() -> new IllegalArgumentException(String.format(USER_WITH_USERNAME_NOT_FOUND, principal.getUsername())));

        final Page<Article> articlePage = this.articleRepository
                .findArticleByUserOrderByCreatedOnDesc(pageable, user);

        final List<GetArticleDTO> userArticles = articlePage
                .getContent()
                .stream()
                .map(this.articleMapper::articleToGetArticleDto)
                .toList();

        return new PageImpl<>(userArticles, pageable, articlePage.getTotalElements());
    }

    @Override
    @Transactional(readOnly = true)
    public Page<GetArticleDTO> search(String text, Pageable pageable) {

        final List<String> words = StorySearch.words(text);

        return words.isEmpty() ? Page.empty(pageable) : this.articleRepository
                .findAll(StorySearch.matching(words), pageable)
                .map(this.articleMapper::articleToGetArticleDto);
    }

    @Override
    public boolean saveEditedArticle(Long id, ArticleDTO articleDTO, UserDetails principal) {

        return this.articlePictureService.prepareAndSave(articleDTO.getUploadImages(), newPictures ->
                this.transaction.execute(status -> this.saveEditedArticle(id, articleDTO, newPictures, principal)));
    }

    private boolean saveEditedArticle(Long id, ArticleDTO articleDTO, List<PreparedPicture> newPictures, UserDetails principal) {

        final Article article = this.articleRepository
                .findToEdit(id)
                .orElseThrow(() -> new ResourceNotFoundException(String.format(ARTICLE_WITH_ID_NOT_FOUND, id)));

        if (!SecurityUtils.isOwnerOrAdmin(article.getUser(), principal)) {
            return false;
        }

        // A form opened before the site knew of this has no such field, and is saved as before.
        if (articleDTO.getLastChanged() != null
                && !articleDTO.getLastChanged().equals(ArticleDTO.changedOn(article.getModifiedOn()))) {
            throw new StoryChangedMeanwhileException(id);
        }

        final Article editedArticle = mapToEditedArticle(article, articleDTO, newPictures);

        return this.articleRepository
                .findById(editedArticle.getId())
                .isPresent();
    }

    @Override
    @Transactional
    public boolean deleteArticle(Long id, UserDetails principal) {

        final Article article = this.articleRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(String.format(ARTICLE_WITH_ID_NOT_FOUND, id)));

        if (!SecurityUtils.isOwnerOrAdmin(article.getUser(), principal)) {
            throw new AccessDeniedException(ARTICLE_DELETE_NOT_ALLOWED);
        }

        this.eventPublisher.publishEvent(new OnArticleDeletionEvent(article.getComments()));

        this.articlePictureService.deleteArticlePictures(article);

        this.articleRepository.delete(article);

        return this.articleRepository.findById(article.getId()).isEmpty();
    }

    /** Only this story's own photos: an id of somebody else's photo is ignored. */
    private void removePictures(Article article, List<Long> ids) {

        if (ids == null || ids.isEmpty()) {
            return;
        }

        final List<ArticlePicture> removed = article.getPictures()
                .stream()
                .filter(picture -> ids.contains(picture.getId()))
                .toList();

        article.getPictures().removeAll(removed);
        this.articlePictureService.deletePictures(removed);
    }

    /** Only this story's own photos, and only those the form had a field for. */
    private static void describePictures(Article article, Map<Long, String> descriptions) {

        if (descriptions != null) {
            article.getPictures().stream()
                    .filter(picture -> descriptions.containsKey(picture.getId()))
                    .forEach(picture -> picture.describe(descriptions.get(picture.getId())));
        }
    }

    private Article mapToEditedArticle(Article article, ArticleDTO articleDTO, List<PreparedPicture> newPictures) {

        if (!article.getTitle().equals(articleDTO.getTitle())) {
            article.setTitle(articleDTO.getTitle());
        }

        if (!article.getContent().equals(articleDTO.getContent())) {
            article.setContent(articleDTO.getContent());
        }

        this.removePictures(article, articleDTO.getRemovePictures());
        describePictures(article, articleDTO.getPictureDescriptions());

        final List<ArticlePicture> savedArticlePictures =
                this.articlePictureService.saveArticlePictures(newPictures, articleDTO.getNewDescriptions());
        article.getPictures().addAll(savedArticlePictures);

        final List<Category> selectedCategories =
                this.categoryService.getSelectedCategories(articleDTO.getSelected());

        article.setCategories(selectedCategories);

        article.setPlace(articleDTO.getPlace());
        article.setTags(new LinkedHashSet<>(Tags.parse(articleDTO.getTags())));

        article.setModifiedOn(LocalDateTime.now());

        final Article saved = this.articleRepository.save(article);

        return saved;
    }
}

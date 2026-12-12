package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.exception.ResourceNotFoundException;
import com.yourssincerelyjapan.model.dto.index.GetArticleDTO;
import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.StoryMark;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.StoryMarkKind;
import com.yourssincerelyjapan.model.mapper.ArticleMapper;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.StoryMarkRepository;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.service.StoryMarkService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Set;
import java.util.stream.Collectors;

import static com.yourssincerelyjapan.constant.AppConstants.ARTICLE_WITH_ID_NOT_FOUND;

@Service
public class StoryMarkServiceImpl implements StoryMarkService {

    private final StoryMarkRepository storyMarkRepository;
    private final ArticleRepository articleRepository;
    private final UserRepository userRepository;
    private final ArticleMapper articleMapper;

    public StoryMarkServiceImpl(StoryMarkRepository storyMarkRepository, ArticleRepository articleRepository,
                                UserRepository userRepository, ArticleMapper articleMapper) {

        this.storyMarkRepository = storyMarkRepository;
        this.articleRepository = articleRepository;
        this.userRepository = userRepository;
        this.articleMapper = articleMapper;
    }

    @Override
    @Transactional
    public void mark(Long articleId, StoryMarkKind kind, boolean on, UserDetails principal) {

        final User user = this.userRepository.findByEmail(principal.getUsername()).orElseThrow();

        if (!on) {
            this.storyMarkRepository.deleteByUser_IdAndArticle_IdAndKind(user.getId(), articleId, kind);
            return;
        }

        // What readers can't see, they can't keep either.
        final Article article = this.articleRepository.findById(articleId)
                .filter(story -> story.getUser() == null || !story.getUser().isPostsHidden())
                .orElseThrow(() -> new ResourceNotFoundException(String.format(ARTICLE_WITH_ID_NOT_FOUND, articleId)));

        if (!this.storyMarkRepository.existsByUser_IdAndArticle_IdAndKind(user.getId(), articleId, kind)) {
            this.storyMarkRepository.save(StoryMark.builder()
                    .user(user)
                    .article(article)
                    .kind(kind)
                    .createdOn(LocalDateTime.now())
                    .build());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Set<StoryMarkKind> findMarks(Long articleId, UserDetails principal) {

        return principal == null ? Set.of()
                : this.storyMarkRepository.findByUser_EmailAndArticle_Id(principal.getUsername(), articleId)
                .stream()
                .map(StoryMark::getKind)
                .collect(Collectors.toSet());
    }

    @Override
    @Transactional(readOnly = true)
    public long countWantToGo(Long articleId) {

        return this.storyMarkRepository.countByArticle_IdAndKind(articleId, StoryMarkKind.WANT_TO_GO);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<GetArticleDTO> findStories(StoryMarkKind kind, Pageable pageable, UserDetails principal) {

        return this.storyMarkRepository
                .findStories(principal.getUsername(), kind, pageable)
                .map(this.articleMapper::articleToGetArticleDto);
    }
}

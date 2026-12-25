package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.dto.index.GetCommentDTO;
import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.Category;
import com.yourssincerelyjapan.model.entity.Comment;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.CategoryEnum;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.CategoryRepository;
import com.yourssincerelyjapan.repository.CommentRepository;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.repository.UserRoleRepository;
import com.yourssincerelyjapan.service.CategoryService;
import com.yourssincerelyjapan.service.CommentService;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Lists that ask the database once for all they show, not once for each part. */
@SpringBootTest
class QueryCountTest {

    @Autowired private EntityManagerFactory entityManagerFactory;
    @Autowired private ArticleRepository articleRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private CommentRepository commentRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private CategoryService categoryService;
    @Autowired private CommentService commentService;

    private User writer;

    @BeforeEach
    void setUp() {
        this.writer = this.userRepository.save(User.builder().email("counted-" + UUID.randomUUID() + "@test.bg")
                .fullName("Counted Writer").password("x").enabled(true).createdOn(LocalDateTime.now())
                .roles(new ArrayList<>(this.userRoleRepository.findByName(UserRoleEnum.USER))).build());
    }

    private Statistics during(Runnable work) {
        final Statistics statistics = this.entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        try {
            statistics.clear();
            work.run();
            return statistics;
        } finally {
            statistics.setStatisticsEnabled(false);
        }
    }

    private Article story(CategoryEnum name) {
        Category category = this.categoryRepository.findByName(name);
        if (category == null) {
            category = new Category();
            category.setName(name);
            category = this.categoryRepository.save(category);
        }
        return this.articleRepository.save(Article.builder().title("Counted").content("Rain on the roofs of Kanazawa.")
                .pictures(new ArrayList<>()).categories(new ArrayList<>(List.of(category))).createdOn(LocalDateTime.now())
                .user(this.writer).build());
    }

    @Test
    void theCommentsOfAStoryDontLoadTheStory() {
        final Article story = story(CategoryEnum.TRAVEL);
        final Comment start = this.commentRepository.save(Comment.builder().article(story).user(this.writer).commentContent("How lovely")
                .createdOn(LocalDateTime.now()).build());
        this.commentRepository.save(Comment.builder().article(story).user(this.writer).commentContent("Yes").replyTo(start)
                .createdOn(LocalDateTime.now()).build());
        final List<GetCommentDTO> shown = new ArrayList<>();

        final Statistics statistics = during(() ->
                shown.addAll(this.commentService.getArticleComments(PageRequest.of(0, 10), story.getId()).getContent()));

        assertThat(shown).singleElement().satisfies(comment -> assertThat(comment.getReplies()).hasSize(1));
        assertThat(statistics.getEntityStatistics(Article.class.getName()).getLoadCount()).isZero();
    }

    @Test
    void aStoryWithoutCommentsIsAskedForThemOnce() {
        final Article story = story(CategoryEnum.TRAVEL);

        assertThat(during(() -> this.commentService.getArticleComments(PageRequest.of(0, 10), story.getId()))
                .getPrepareStatementCount()).isEqualTo(1);
    }

    @Test
    void thePhotosOfAllCategoriesComeTogether() {
        List.of(CategoryEnum.TRAVEL, CategoryEnum.FOOD, CategoryEnum.LIFE, CategoryEnum.WORK).forEach(this::story);

        final Statistics statistics = during(() -> this.categoryService.getAllCategories(PageRequest.of(0, 10)));

        // 50 stories at a time (default_batch_fetch_size), and at most 10 in each of the 7 categories.
        assertThat(statistics.getCollectionStatistics(Article.class.getName() + ".pictures").getFetchCount()).isBetween(1L, 2L);
    }
}

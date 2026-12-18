package com.yourssincerelyjapan.web;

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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * A member can't choose the date of their story or comment: the server sets it when it saves, whatever the
 * form sends. Otherwise a story dated years ahead would stay at the top of the site.
 */
@SpringBootTest
@AutoConfigureMockMvc
class PostDatesFlowTest {

    private static final String FAR_FUTURE = "2099-01-01T10:00:00";
    private static final String LONG_AGO = "2001-01-01T10:00:00";

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private ArticleRepository articleRepository;
    @Autowired private CommentRepository commentRepository;
    @Autowired private CategoryRepository categoryRepository;

    private User member;

    @BeforeEach
    void setUp() {
        final String suffix = UUID.randomUUID().toString().substring(0, 8);
        this.member = this.userRepository.save(User.builder().email("dates-" + suffix + "@test.bg")
                .fullName("Dates " + suffix).password("x").enabled(true).createdOn(LocalDateTime.now())
                .roles(new ArrayList<>(this.userRoleRepository.findByName(UserRoleEnum.USER))).build());
        if (this.categoryRepository.findByName(CategoryEnum.FOOD) == null) {
            final Category food = new Category();
            food.setName(CategoryEnum.FOOD);
            this.categoryRepository.save(food);
        }
    }

    private RequestPostProcessor asMember() {
        return user(this.member.getEmail()).roles("USER");
    }

    @Test
    void aStoryGetsTodaysDateWhateverTheFormSays() throws Exception {
        for (String date : new String[] {FAR_FUTURE, LONG_AGO}) {
            final String title = "Dated " + UUID.randomUUID().toString().substring(0, 8);
            this.mockMvc.perform(multipart("/articles/new")
                            .param("title", title).param("content", "A story that is long enough to post.")
                            .param("selected", "food").param("createdOn", date)
                            .with(asMember()).with(csrf()))
                    .andExpect(status().is3xxRedirection());

            final Article saved = this.articleRepository.findAll().stream()
                    .filter(story -> title.equals(story.getTitle())).findFirst().orElseThrow();
            assertThat(saved.getCreatedOn()).as(date).isCloseTo(LocalDateTime.now(), within(1, ChronoUnit.MINUTES));
        }
    }

    @Test
    void aCommentGetsTodaysDateWhateverTheFormSays() throws Exception {
        final Article story = this.articleRepository.save(Article.builder().title("Story " + UUID.randomUUID())
                .content("A quiet week on the islands of Goto.").pictures(new ArrayList<>())
                .createdOn(LocalDateTime.now()).user(this.member).build());

        this.mockMvc.perform(post("/articles/single-article/comment/" + story.getId())
                        .param("commentContent", "Lovely.").param("createdOn", FAR_FUTURE)
                        .with(asMember()).with(csrf()))
                .andExpect(status().is3xxRedirection());
        final Comment comment = newestOf(this.member);
        assertThat(comment.getCreatedOn()).isCloseTo(LocalDateTime.now(), within(1, ChronoUnit.MINUTES));

        this.mockMvc.perform(post("/articles/single-article/comment/reply/" + comment.getId())
                        .param("commentContent", "Thank you.").param("createdOn", FAR_FUTURE)
                        .with(asMember()).with(csrf()))
                .andExpect(status().is3xxRedirection());
        final Comment reply = newestOf(this.member);
        assertThat(reply.getId()).isNotEqualTo(comment.getId());
        assertThat(reply.getCreatedOn()).isCloseTo(LocalDateTime.now(), within(1, ChronoUnit.MINUTES));
    }

    private Comment newestOf(User user) {
        return this.commentRepository.findAll().stream()
                .filter(comment -> comment.getUser() != null && comment.getUser().getId().equals(user.getId()))
                .reduce((older, newer) -> newer.getId() > older.getId() ? newer : older).orElseThrow();
    }
}

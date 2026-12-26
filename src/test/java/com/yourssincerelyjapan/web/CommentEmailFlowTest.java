package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.Comment;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.CommentRepository;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.repository.UserRoleRepository;
import com.yourssincerelyjapan.service.EmailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

/** The emails about comments and replies: who gets one, how often, and the switch in the account settings. */
@SpringBootTest
@AutoConfigureMockMvc
class CommentEmailFlowTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private ArticleRepository articleRepository;
    @Autowired private CommentRepository commentRepository;
    @MockitoBean private EmailService emailService;

    private User writer;
    private User reader;
    private Article story;

    @BeforeEach
    void setUp() {
        this.writer = newUser("Writer");
        this.reader = newUser("Reader");
        this.story = this.articleRepository.save(Article.builder().title("Goto " + UUID.randomUUID().toString().substring(0, 8))
                .content("A quiet week on the islands of Goto.").pictures(new ArrayList<>())
                .createdOn(LocalDateTime.now()).user(this.writer).build());
    }

    private User newUser(String name) {
        final String suffix = UUID.randomUUID().toString().substring(0, 8);
        return this.userRepository.save(User.builder().email(name.toLowerCase() + "-" + suffix + "@test.bg")
                .fullName(name + " " + suffix).password("x").enabled(true).createdOn(LocalDateTime.now())
                .roles(new ArrayList<>(this.userRoleRepository.findByName(UserRoleEnum.USER))).build());
    }

    private static RequestPostProcessor as(User member) {
        return user(member.getEmail()).roles("USER");
    }

    private void comment(User member) throws Exception {
        this.mockMvc.perform(post("/articles/single-article/comment/" + this.story.getId())
                .param("commentContent", "Which island first?").with(as(member)).with(csrf()));
    }

    private Comment firstComment() {
        return this.commentRepository.findAll().stream()
                .filter(comment -> comment.getArticle().getId().equals(this.story.getId())).findFirst().orElseThrow();
    }

    private void verifyEmails(User member, int count) {
        verify(this.emailService, times(count)).sendCommentNotice(eq(member.getFullName()), eq(member.getEmail()), any(), any(), anyBoolean());
    }

    @Test
    void theWriterHearsOfACommentAndTheCommenterOfTheReply() throws Exception {
        comment(this.reader);
        final Long id = firstComment().getId();
        verify(this.emailService).sendCommentNotice(this.writer.getFullName(), this.writer.getEmail(), this.story.getTitle(), id, true);
        verifyEmails(this.reader, 0);

        this.mockMvc.perform(post("/articles/single-article/comment/reply/" + id)
                .param("commentContent", "Fukue, for the beaches.").with(as(this.writer)).with(csrf()));
        verify(this.emailService).sendCommentNotice(eq(this.reader.getFullName()), eq(this.reader.getEmail()),
                eq(this.story.getTitle()), any(), eq(false));
        verifyEmails(this.writer, 1);
    }

    @Test
    void manyCommentsAreOneEmailUntilTheNotificationsAreSeen() throws Exception {
        comment(this.reader);
        comment(this.reader);
        verifyEmails(this.writer, 1);

        this.mockMvc.perform(get("/users/notifications").with(as(this.writer)));
        comment(this.reader);
        verifyEmails(this.writer, 2);
    }

    /** Deleting a comment takes its notification away: that must not count as seen. */
    @Test
    void deletingTheCommentDoesNotMakeRoomForAnotherEmail() throws Exception {
        for (int i = 0; i < 3; i++) {
            comment(this.reader);
            this.mockMvc.perform(delete("/articles/single-article/comment/delete/" + firstComment().getId())
                    .with(as(this.reader)).with(csrf()));
        }
        assertThat(this.commentRepository.countVisible(this.story.getId())).isZero();
        verifyEmails(this.writer, 1);
    }

    @Test
    void aMemberWhoIsSwitchedOffGetsNone() throws Exception {
        this.writer.setEnabled(false);
        this.userRepository.save(this.writer);
        comment(this.reader);
        verifyEmails(this.writer, 0);
    }

    @Test
    void theSwitchInTheAccountSettingsStopsThem() throws Exception {
        final String on = "(?s).*<input[^>]*id=\"commentEmails\"[^>]*checked.*";
        this.mockMvc.perform(get("/users/profile").with(as(this.writer))).andExpect(content().string(matchesPattern(on)));

        this.mockMvc.perform(patch("/users/profile/comment-emails").with(as(this.writer)).with(csrf()))
                .andExpect(redirectedUrl("/users/profile#emails"));
        assertThat(this.mockMvc.perform(get("/users/profile").with(as(this.writer))).andReturn().getResponse().getContentAsString())
                .contains("id=\"commentEmails\"").doesNotMatch(on);
        comment(this.reader);
        verifyEmails(this.writer, 0);

        this.mockMvc.perform(patch("/users/profile/comment-emails").param("on", "true").with(as(this.writer)).with(csrf()));
        comment(this.reader);
        verifyEmails(this.writer, 1);
    }

    @Test
    void nobodyHearsOfPostsTheyCannotRead() throws Exception {
        this.reader.setPostsHidden(true);
        this.userRepository.save(this.reader);
        comment(this.reader);
        assertThat(firstComment()).isNotNull();
        verify(this.emailService, never()).sendCommentNotice(any(), any(), any(), any(), anyBoolean());
    }

    @Test
    void aBlockedMemberGetsNone() throws Exception {
        this.writer.setBlockedOn(LocalDateTime.now());
        this.userRepository.save(this.writer);
        comment(this.reader);
        verifyEmails(this.writer, 0);
    }
}

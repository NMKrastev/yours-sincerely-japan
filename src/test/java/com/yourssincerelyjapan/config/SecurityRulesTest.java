package com.yourssincerelyjapan.config;

import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.Comment;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.CommentRepository;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.repository.UserRoleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Who may see and do what: public pages, sign-in, roles, CSRF and ownership of articles and comments.
 */
@SpringBootTest
@AutoConfigureMockMvc
class SecurityRulesTest {

    private static final String PASSWORD = "Rules123!";

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private ArticleRepository articleRepository;
    @Autowired private CommentRepository commentRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private User owner;
    private User stranger;
    private Article article;
    private Comment comment;

    @BeforeEach
    void setUp() {
        this.owner = saveUser(true);
        this.stranger = saveUser(true);

        this.article = this.articleRepository.save(Article.builder()
                .title("Owner's article")
                .content("Some article content that is long enough.")
                .createdOn(LocalDateTime.now())
                .categories(new ArrayList<>())
                .pictures(new ArrayList<>())
                .comments(new ArrayList<>())
                .user(this.owner)
                .build());

        this.comment = this.commentRepository.save(Comment.builder()
                .commentContent("Owner's comment")
                .createdOn(LocalDateTime.now())
                .user(this.owner)
                .article(this.article)
                .build());
    }

    // --- Public and protected pages ---

    @ParameterizedTest
    @ValueSource(strings = {"/", "/about", "/contacts", "/house-rules", "/privacy-policy", "/categories/all",
            "/users/login", "/users/registration"})
    void publicPagesOpenWithoutSigningIn(String url) throws Exception {
        this.mockMvc.perform(get(url))
                .andExpect(status().isOk());
    }

    /** Link checkers and preview tools ask with HEAD first. */
    @Test
    void pagesAnyoneCanReadAnswerHeadAsTheyAnswerGet() throws Exception {
        final String member = "/members/" + this.owner.getId();
        for (final String url : new String[]{"/", "/about", "/dreams", "/search", "/places", "/places/kyoto", "/tags", member,
                "/favicon/android-chrome-512x512.png", "/actuator/health",
                member + "/stamps", "/articles/single-article/" + this.article.getId()}) {
            this.mockMvc.perform(head(url)).andExpect(status().isOk());
        }
        for (final String url : new String[]{"/dreams/999999999", "/tags/no-such-tag", "/comments/999999999"}) {
            this.mockMvc.perform(head(url)).andExpect(status().isNotFound());
        }
        this.mockMvc.perform(head("/search?q=nothing-like-this&page=99")).andExpect(redirectedUrl("/search?q=nothing-like-this"));
        for (final String url : new String[]{"/dreams/new", "/users/profile", "/admin/users/all"}) {
            this.mockMvc.perform(head(url)).andExpect(redirectedUrl("/users/login"));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"/users/profile", "/users/articles", "/articles/new", "/admin/users/all", "/admin/reports", "/admin/visits"})
    void protectedPagesSendAnonymousVisitorsToSignIn(String url) throws Exception {
        this.mockMvc.perform(get(url))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/users/login"));
    }

    /** A typo or an old link must not look like a page that needs signing in. */
    @ParameterizedTest
    @ValueSource(strings = {"/no-such-page", "/articles/no-such-thing/7", "/users/no-such-page", "/feed.xml.old"})
    void addressesThatDontExistShowPageNotFound(String url) throws Exception {
        this.mockMvc.perform(get(url))
                .andExpect(status().isNotFound());
    }

    @Test
    void thePageNotFoundPageIsShownToVisitors() throws Exception {
        // MockMvc doesn't render error pages itself; ask for the error page the way the server does.
        this.mockMvc.perform(get("/error").accept(org.springframework.http.MediaType.TEXT_HTML).requestAttr("jakarta.servlet.error.status_code", 404)
                        .requestAttr("jakarta.servlet.error.request_uri", "/no-such-page"))
                .andExpect(status().isNotFound())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Return to sender")));
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"400, wrong or incomplete", "403, Forbidden", "404, does not exist",
            "405, wrong or incomplete", "500, Internal server error"})
    void errorPagesFitPhonesAndHaveAWorkingMenu(int status, String text) throws Exception {
        this.mockMvc.perform(get("/error").accept(org.springframework.http.MediaType.TEXT_HTML)
                        .requestAttr("jakarta.servlet.error.status_code", status)
                        .requestAttr("jakarta.servlet.error.request_uri", "/some-page"))
                .andExpect(status().is(status))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(text)))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"viewport\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("bootstrap.bundle.min")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("noindex")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Whitelabel"))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/admin/users/all", "/admin/reports", "/admin/visits", "/admin/visits/1"})
    void adminPagesAreForbiddenToOrdinaryUsers(String url) throws Exception {
        this.mockMvc.perform(get(url).with(user(this.owner.getEmail()).roles("USER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminPagesOpenForAdmins() throws Exception {
        this.mockMvc.perform(get("/admin/users/all").with(user("admin@test.bg").roles("ADMIN", "USER")))
                .andExpect(status().isOk());
    }

    // --- Signing in and out ---

    @Test
    void signInWithTheRightPasswordWorks() throws Exception {
        this.mockMvc.perform(formLogin("/users/login").userParameter("email")
                        .user(this.owner.getEmail()).password(PASSWORD))
                .andExpect(redirectedUrl("/"));
    }

    @Test
    void aSpaceAfterTheEmailAddressDoesNotStopSigningIn() throws Exception {
        // Also the wide space of a Japanese keyboard, which sign-up drops too.
        for (String space : new String[]{" ", "\u3000"}) {
            this.mockMvc.perform(formLogin("/users/login").userParameter("email")
                            .user(this.owner.getEmail() + space).password(PASSWORD))
                    .andExpect(redirectedUrl("/"));
        }
    }

    @Test
    void signInWithAWrongPasswordFails() throws Exception {
        this.mockMvc.perform(formLogin("/users/login").userParameter("email")
                        .user(this.owner.getEmail()).password("wrong-password"))
                .andExpect(forwardedUrl("/users/login-error"));
    }

    @Test
    void unconfirmedAccountsCannotSignIn() throws Exception {
        final User unconfirmed = saveUser(false);

        this.mockMvc.perform(formLogin("/users/login").userParameter("email")
                        .user(unconfirmed.getEmail()).password(PASSWORD))
                .andExpect(forwardedUrl("/users/login-error"));
    }

    @Test
    void signingOutEndsTheSession() throws Exception {
        final MockHttpSession session = (MockHttpSession) this.mockMvc.perform(formLogin("/users/login")
                        .userParameter("email").user(this.owner.getEmail()).password(PASSWORD))
                .andReturn().getRequest().getSession(false);

        this.mockMvc.perform(post("/users/logout").session(session).with(csrf()))
                .andExpect(redirectedUrl("/"));

        this.mockMvc.perform(get("/users/profile").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/users/login"));
    }

    // --- CSRF ---

    @Test
    void formsWithoutACsrfTokenAreRejected() throws Exception {
        this.mockMvc.perform(post("/articles/single-article/comment/" + this.article.getId())
                        .with(user(this.owner.getEmail()).roles("USER"))
                        .param("commentContent", "No token"))
                .andExpect(status().isForbidden());
    }

    // --- Ownership ---

    @Test
    void usersCannotDeleteSomeoneElsesArticle() throws Exception {
        this.mockMvc.perform(delete("/articles/delete/" + this.article.getId())
                        .with(user(this.stranger.getEmail()).roles("USER"))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        assertThat(this.articleRepository.findById(this.article.getId())).isPresent();
    }

    @Test
    void usersCannotEditOrDeleteSomeoneElsesComment() throws Exception {
        this.mockMvc.perform(patch("/articles/single-article/comment/edit/" + this.comment.getId())
                        .with(user(this.stranger.getEmail()).roles("USER"))
                        .with(csrf())
                        .param("commentContent", "Changed by a stranger"))
                .andExpect(status().isForbidden());

        this.mockMvc.perform(delete("/articles/single-article/comment/delete/" + this.comment.getId())
                        .with(user(this.stranger.getEmail()).roles("USER"))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        assertThat(this.commentRepository.findById(this.comment.getId()))
                .hasValueSatisfying(c -> assertThat(c.getCommentContent()).isEqualTo("Owner's comment"));
    }

    private User saveUser(boolean enabled) {
        return this.userRepository.save(User.builder()
                .email("rules-" + UUID.randomUUID() + "@test.bg")
                .fullName("Rules User")
                .password(this.passwordEncoder.encode(PASSWORD))
                .enabled(enabled)
                .createdOn(LocalDateTime.now())
                .roles(new ArrayList<>(this.userRoleRepository.findByName(UserRoleEnum.USER)))
                .build());
    }
}

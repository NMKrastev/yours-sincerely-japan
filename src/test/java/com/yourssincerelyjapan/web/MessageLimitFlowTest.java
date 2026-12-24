package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.Comment;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.CommentRepository;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.repository.UserRoleRepository;
import com.yourssincerelyjapan.security.AttemptLimits;
import com.yourssincerelyjapan.service.EmailService;
import com.yourssincerelyjapan.service.ReCaptchaService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.times;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Contact messages and comments can't flood the site, and nobody loses what they wrote. */
@SpringBootTest
@AutoConfigureMockMvc
class MessageLimitFlowTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private ArticleRepository articleRepository;
    @Autowired private CommentRepository commentRepository;
    @Autowired private com.yourssincerelyjapan.repository.EmailRepository emailRepository;
    @MockitoBean private EmailService emailService;
    @MockitoBean private ReCaptchaService reCaptchaService;

    private User member;
    private Article story;

    @BeforeEach
    void setUp() {
        when(this.reCaptchaService.isHuman("person", ReCaptchaService.CONTACT_ACTION)).thenReturn(true);
        this.member = this.userRepository.save(User.builder().email("limits-" + UUID.randomUUID() + "@test.bg").fullName("Limits")
                .password("x").enabled(true).createdOn(LocalDateTime.now())
                .roles(new ArrayList<>(this.userRoleRepository.findByName(UserRoleEnum.USER))).build());
        this.story = this.articleRepository.save(Article.builder().title("A talked-about story")
                .content("Some article content that is long enough.").createdOn(LocalDateTime.now())
                .categories(new ArrayList<>()).pictures(new ArrayList<>()).comments(new ArrayList<>())
                .user(this.member).build());
    }

    /** Nothing sends them here, and other tests look for messages that wait. */
    @AfterEach
    void deleteTheMessages() {
        this.emailRepository.deleteAll(this.emailRepository.findAllFor("visitor@test.bg"));
    }

    @Test
    void theSixthContactMessageInAnHourIsNotSentAndKeepsItsWords() throws Exception {
        for (int i = 0; i < 5; i++) {
            contact("203.0.113.7").andExpect(redirectedUrl("/contacts?emailSent=true"));
        }
        contact("203.0.113.7").andExpect(status().isTooManyRequests())
                .andExpect(content().string(containsString("this one was not sent")))
                .andExpect(content().string(containsString("Hello from Nara")));
        contact("203.0.113.8").andExpect(redirectedUrl("/contacts?emailSent=true"));

        verify(this.emailService, times(6)).sendContactMessage(any(), any(), anyBoolean());
    }

    @Test
    void manyAddressesTogetherCannotUseUpTheDaysEmails() {
        final AttemptLimits limits = new AttemptLimits(5, 20, 3, 10, 10, 5, 50, 30, 10, 20, 5, 5, 10, 20);

        int sent = 0;
        for (int i = 0; i < 200; i++) {
            sent += limits.tryContact("198.51.100." + i) ? 1 : 0;
        }

        assertThat(sent).isEqualTo(50);
        assertThat(limits.tryResetRequest("someone@test.bg", "198.51.100.1")).isTrue();
    }

    @Test
    void aMemberWritesThirtyCommentsAndRepliesAnHour() throws Exception {
        final long before = this.commentRepository.count();
        for (int i = 0; i < 29; i++) {
            comment("Comment " + i);
        }
        final Comment first = this.commentRepository.findAll().get((int) before);
        reply(first, "Reply 30");
        assertThat(this.commentRepository.count()).isEqualTo(before + 30);

        assertThat(pageAfter(comment("One too many"))).contains(CommentController.TOO_MANY, ">One too many</textarea>");
        assertThat(pageAfter(reply(first, "A reply too many"))).contains(CommentController.TOO_MANY, ">A reply too many</textarea>");
        assertThat(this.commentRepository.count()).isEqualTo(before + 30);
    }

    @Test
    void aCommentHasAtMostFiveThousandCharacters() throws Exception {
        final long before = this.commentRepository.count();

        // Line breaks arrive as two characters, but the browser counts one.
        comment("line\r\n".repeat(1000));
        assertThat(this.commentRepository.count()).isEqualTo(before + 1);
        final Comment saved = this.commentRepository.findAll().get((int) before);

        final String tooLong = "x".repeat(5001);
        // The answer says why, but the text itself doesn't wait in the server's memory.
        final MvcResult refusedComment = comment(tooLong);
        final MvcResult refusedReply = reply(saved, tooLong);
        assertThat(refusedComment.getFlashMap().toString()).doesNotContain(tooLong);
        assertThat(refusedReply.getFlashMap().toString()).doesNotContain(tooLong);
        assertThat(pageAfter(refusedComment)).contains(CommentController.TOO_LONG);
        assertThat(pageAfter(refusedReply)).contains(CommentController.TOO_LONG);
        this.mockMvc.perform(patch("/articles/single-article/comment/edit/" + saved.getId())
                .param("commentContent", tooLong).with(signedIn()).with(csrf())).andExpect(status().is(413));

        assertThat(this.commentRepository.count()).isEqualTo(before + 1);
        assertThat(this.commentRepository.findById(saved.getId()).orElseThrow().getCommentContent()).startsWith("line");
    }

    @Test
    void aRefusedContactMessageComesStraightBackAndLeavesNothingInTheSession() throws Exception {
        final String tooLong = "y".repeat(5001);

        final MvcResult answer = this.mockMvc.perform(post("/contacts").param("fullName", "Visitor")
                        .param("email", "not an email").param("contactContent", tooLong).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("is-invalid")))
                .andExpect(content().string(containsString(tooLong))).andReturn();

        assertThat(answer.getFlashMap().isEmpty()).isTrue();
        final jakarta.servlet.http.HttpSession session = answer.getRequest().getSession(false);
        if (session != null) {
            assertThat(java.util.Collections.list(session.getAttributeNames())).noneMatch(name -> name.contains("Flash")
                    || name.contains("contact"));
        }
        verify(this.emailService, times(0)).sendContactMessage(any(), any(), anyBoolean());
    }

    /** Many huge answers at once, left unread, could fill the memory. */
    @Test
    void aHugeRefusedTextIsNotSentBackWhole() throws Exception {
        final String huge = "\"".repeat(900_000);

        for (String path : new String[]{"/contacts", "/report/story/" + this.story.getId()}) {
            final String page = this.mockMvc.perform(post(path).param("fullName", huge).param("email", huge)
                            .param("contactContent", huge).param("reason", "SPAM").param("note", huge).with(csrf()))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertThat(page).contains("&quot;&quot;").hasSizeLessThan(100_000);
        }
    }

    @Test
    void aSpaceAfterTheEmailAddressIsDropped() throws Exception {
        this.mockMvc.perform(post("/contacts").param("fullName", "Visitor").param("email", " visitor@test.bg ")
                        .param("contactContent", "Hello from Nara").param("g-recaptcha-response", "person").with(csrf())
                        .with(request -> {
                            request.setRemoteAddr("203.0.113.78");
                            return request;
                        }))
                .andExpect(redirectedUrl("/contacts?emailSent=true"));
    }

    @Test
    void lineBreaksInAContactMessageCountOnce() throws Exception {
        this.mockMvc.perform(post("/contacts").param("fullName", "Visitor").param("email", "visitor@test.bg")
                        .param("contactContent", "line\r\n".repeat(1000)).param("g-recaptcha-response", "person").with(csrf()).with(request -> {
                            request.setRemoteAddr("203.0.113.77");
                            return request;
                        }))
                .andExpect(redirectedUrl("/contacts?emailSent=true"));
    }

    /** The script that stops a second press needs both: itself on the page, and the mark on the form. */
    @Test
    void theFormsAreSentOnlyOnce() throws Exception {
        for (String path : new String[]{"/contacts", "/report/story/" + this.story.getId(),
                "/articles/single-article/" + this.story.getId()}) {
            this.mockMvc.perform(get(path).with(signedIn())).andExpect(status().isOk())
                    .andExpect(content().string(containsString("data-send-once")))
                    .andExpect(content().string(containsString("/js/sendOnce")));
        }
    }

    @Test
    void aNameOrMessageOfOnlySpacesIsRefused() throws Exception {
        for (String[] form : new String[][]{{"   ", "Hello from Nara"}, {"Visitor", "   \r\n  "}, {"Visitor", "\u3000\u3000\u00a0"}}) {
            this.mockMvc.perform(post("/contacts").param("fullName", form[0]).param("email", "visitor@test.bg")
                            .param("contactContent", form[1]).param("g-recaptcha-response", "person").with(csrf())
                            .with(request -> {
                                request.setRemoteAddr("203.0.113.79");
                                return request;
                            }))
                    .andExpect(status().isOk());
        }
        verify(this.emailService, times(0)).sendContactMessage(any(), any(), anyBoolean());
    }

    /** Refused ones come back with their words, and don't use up the messages of a real person. */
    @Test
    void aContactMessageFromAProgramIsNotSent() throws Exception {
        for (String answer : new String[]{"program", "program", "program", "program", "program", ""}) {
            contact("203.0.113.9", answer).andExpect(status().isOk())
                    .andExpect(content().string(containsString("your message was not sent")))
                    .andExpect(content().string(containsString("Hello from Nara")));
        }
        verify(this.emailService, never()).sendContactMessage(any(), any(), anyBoolean());
        verify(this.reCaptchaService, times(6)).isHuman(anyString(), anyString());

        contact("203.0.113.9").andExpect(redirectedUrl("/contacts?emailSent=true"));
        verify(this.emailService).sendContactMessage(any(), any(), anyBoolean());
    }

    /** The button must ask Google for the action the server expects, and the script with the callback must be there. */
    @Test
    void everyFormThatSendsAnEmailAsksWhetherAPersonWritesIt() throws Exception {
        final Map<String, String> forms = Map.of("/contacts", ReCaptchaService.CONTACT_ACTION,
                "/users/password/forgot", ReCaptchaService.FORGOT_PASSWORD_ACTION,
                "/report/story/" + this.story.getId(), ReCaptchaService.REPORT_ACTION,
                "/users/profile", ReCaptchaService.EMAIL_CHANGE_ACTION);

        for (Map.Entry<String, String> form : forms.entrySet()) {
            this.mockMvc.perform(get(form.getKey()).with(signedIn())).andExpect(status().isOk())
                    .andExpect(content().string(containsString("data-action=\"" + form.getValue() + "\"")))
                    .andExpect(content().string(containsString("/js/checkedForm")))
                    .andExpect(content().string(containsString("/js/sendOnce")))
                    .andExpect(content().string(containsString("data-sitekey=\"secret\"")))
                    .andExpect(content().string(containsString("protected by reCAPTCHA")))
                    .andExpect(content().string(containsString("https://www.google.com/recaptcha/api.js")));
        }
        this.mockMvc.perform(get("/users/profile").with(signedIn()))
                .andExpect(content().string(containsString("data-action=\"" + ReCaptchaService.PASSWORD_CHANGE_ACTION + "\"")))
                .andExpect(content().string(containsString("data-action=\"" + ReCaptchaService.ACCOUNT_DELETION_ACTION + "\"")));
        this.mockMvc.perform(get("/users/registration")).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-action=\"" + ReCaptchaService.REGISTER_ACTION + "\"")))
                .andExpect(content().string(containsString("protected by reCAPTCHA")));
    }

    private ResultActions contact(String ip) throws Exception {
        return contact(ip, "person");
    }

    private ResultActions contact(String ip, String reCaptchaAnswer) throws Exception {
        return this.mockMvc.perform(post("/contacts").param("fullName", "Visitor").param("email", "visitor@test.bg")
                .param("contactContent", "Hello from Nara")
                .param("g-recaptcha-response", reCaptchaAnswer).with(csrf()).with(request -> {
                    request.setRemoteAddr(ip);
                    return request;
                }));
    }

    private MvcResult comment(String words) throws Exception {
        return this.mockMvc.perform(post("/articles/single-article/comment/" + this.story.getId())
                        .param("commentContent", words).with(signedIn()).with(csrf()))
                .andExpect(redirectedUrl("/articles/single-article/" + this.story.getId() + "#comments")).andReturn();
    }

    private MvcResult reply(Comment to, String words) throws Exception {
        return this.mockMvc.perform(post("/articles/single-article/comment/reply/" + to.getId())
                .param("commentContent", words).with(signedIn()).with(csrf())).andExpect(status().is3xxRedirection()).andReturn();
    }

    /** The page the browser opens next. */
    private String pageAfter(MvcResult redirect) throws Exception {
        return this.mockMvc.perform(get("/articles/single-article/" + this.story.getId()).param("page", page(redirect))
                        .with(signedIn()).flashAttrs(redirect.getFlashMap()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private static String page(MvcResult redirect) {
        final String url = redirect.getResponse().getRedirectedUrl();
        return url.contains("page=") ? url.replaceAll(".*page=(\\d+).*", "$1") : "0";
    }

    private RequestPostProcessor signedIn() {
        return user(this.member.getEmail()).roles("USER");
    }
}

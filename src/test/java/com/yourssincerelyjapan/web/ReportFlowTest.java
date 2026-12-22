package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.Comment;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.ReportReason;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.repository.*;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** A reader reports a story or comment; an admin keeps or removes it. */
@SpringBootTest
@AutoConfigureMockMvc
class ReportFlowTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private ArticleRepository articleRepository;
    @Autowired private CommentRepository commentRepository;
    @Autowired private ReportRepository reportRepository;
    @MockitoBean private EmailService emailService;
    @MockitoBean private ReCaptchaService reCaptchaService;

    private User writer;
    private User reader;
    private Article story;
    private Comment comment;

    @BeforeEach
    void setUp() {
        when(this.reCaptchaService.isHuman("person", ReCaptchaService.REPORT_ACTION)).thenReturn(true);
        this.writer = saveUser("Writer");
        this.reader = saveUser("Reader");
        this.story = this.articleRepository.save(Article.builder().title("A reported story")
                .content("Some article content that is long enough.").createdOn(LocalDateTime.now())
                .categories(new ArrayList<>()).pictures(new ArrayList<>()).comments(new ArrayList<>())
                .user(this.writer).build());
        this.comment = this.commentRepository.save(Comment.builder().commentContent("A reported comment")
                .createdOn(LocalDateTime.now()).user(this.writer).article(this.story).build());
    }

    @AfterEach
    void tearDown() {
        this.reportRepository.deleteAll();
    }

    @Test
    void aVisitorReportsAStoryAndTheSiteGetsOneEmail() throws Exception {
        this.mockMvc.perform(get(storyForm())).andExpect(status().isOk())
                .andExpect(content().string(containsString("A reported story")));

        for (int i = 0; i < 2; i++) {
            this.mockMvc.perform(report(storyForm()).param("note", " Look at the photo ").with(csrf()))
                    .andExpect(redirectedUrl("/articles/single-article/" + this.story.getId()))
                    .andExpect(flash().attribute("reportSent", true));
        }

        assertEquals(2, this.reportRepository.count());
        assertEquals("Look at the photo", this.reportRepository.findAll().get(0).getNote());
        assertNull(this.reportRepository.findAll().get(0).getReporter());
        verify(this.emailService, times(1)).sendReportNotice(contains("A reported story"), eq("Spam or advertising"));
    }

    @Test
    void aMembersSecondReportOfTheSameThingIsIgnored() throws Exception {
        for (int i = 0; i < 2; i++) {
            this.mockMvc.perform(report(commentForm()).with(member(this.reader)).with(csrf()))
                    .andExpect(redirectedUrl("/articles/single-article/" + this.story.getId()));
        }
        this.mockMvc.perform(report(storyForm()).with(member(this.reader)).with(csrf()));

        assertEquals(2, this.reportRepository.count());
        assertEquals(2, this.reportRepository.countReportedItems());
    }

    @Test
    void aReportNeedsAReasonAndSomethingToReport() throws Exception {
        this.mockMvc.perform(post(storyForm()).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Please choose a reason.")));
        this.mockMvc.perform(report(storyForm()).param("note", "x".repeat(501)).with(csrf()))
                .andExpect(content().string(containsString("under 500 characters")));
        this.mockMvc.perform(get("/report/story/999999999")).andExpect(status().isNotFound());
        this.mockMvc.perform(get("/report/comment/999999999")).andExpect(status().isNotFound());
        assertEquals(0, this.reportRepository.count());
    }

    /** They come back with their words, and don't use up the reports of a real person. */
    @Test
    void aReportFromAProgramIsNotSent() throws Exception {
        for (int i = 0; i < 11; i++) {
            this.mockMvc.perform(post(storyForm()).param("reason", "SPAM").param("note", "Buy my things")
                            .param("g-recaptcha-response", i % 2 == 0 ? "program" : "").with(csrf()).with(request -> {
                                request.setRemoteAddr("203.0.113.78");
                                return request;
                            }))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("the report was not sent")))
                    .andExpect(content().string(containsString("Buy my things")));
        }
        assertEquals(0, this.reportRepository.count());
        verify(this.emailService, times(0)).sendReportNotice(any(), any());

        this.mockMvc.perform(report(storyForm()).with(csrf()).with(request -> {
            request.setRemoteAddr("203.0.113.78");
            return request;
        })).andExpect(status().is3xxRedirection());
    }

    @Test
    void tooManyReportsFromOneAddressAreRefused() throws Exception {
        final RequestPostProcessor sameAddress = request -> {
            request.setRemoteAddr("203.0.113.77");
            return request;
        };
        for (int i = 0; i < 10; i++) {
            this.mockMvc.perform(report(storyForm()).with(sameAddress).with(csrf())).andExpect(status().is3xxRedirection());
        }
        this.mockMvc.perform(report(storyForm()).with(sameAddress).with(csrf()))
                .andExpect(status().isTooManyRequests())
                .andExpect(content().string(containsString("many reports in a short time")));
        assertEquals(10, this.reportRepository.count());
    }

    @Test
    void theStoryPageOffersReportingToOthersAndStillNeedsNoSession() throws Exception {
        final String page = "/articles/single-article/" + this.story.getId();

        final var visitor = this.mockMvc.perform(get(page))
                .andExpect(content().string(containsString(storyForm())))
                .andExpect(content().string(containsString(commentForm())))
                .andReturn();
        assertNull(visitor.getRequest().getSession(false));

        this.mockMvc.perform(get(page).with(member(this.writer)))
                .andExpect(content().string(not(containsString(storyForm()))))
                .andExpect(content().string(not(containsString(commentForm()))));
    }

    @Test
    void onlyAdminsSeeAndDecideReports() throws Exception {
        this.mockMvc.perform(get("/admin/reports").with(member(this.reader))).andExpect(status().isForbidden());
        this.mockMvc.perform(post("/admin/reports/story/" + this.story.getId() + "/remove").param("reason", "SPAM")
                .with(member(this.reader)).with(csrf())).andExpect(status().isForbidden());
        assertTrue(this.articleRepository.existsById(this.story.getId()));
    }

    @Test
    void anAdminKeepsAStory() throws Exception {
        this.mockMvc.perform(report(storyForm()).param("note", "I do not like it").with(member(this.reader)).with(csrf()));
        this.mockMvc.perform(report(commentForm()).with(csrf()));

        this.mockMvc.perform(get("/admin/reports").with(admin()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("I do not like it")))
                .andExpect(content().string(containsString(this.reader.getFullName())))
                .andExpect(content().string(containsString("A visitor")))
                .andExpect(content().string(containsString("Reports (2)")));

        this.mockMvc.perform(post("/admin/reports/story/" + this.story.getId() + "/keep").with(admin()).with(csrf()))
                .andExpect(redirectedUrl("/admin/reports"));

        assertTrue(this.articleRepository.existsById(this.story.getId()));
        assertEquals(1, this.reportRepository.countReportedItems());
        verify(this.emailService, never()).sendRemovedNotice(any(), any(), any(), any());
    }

    @Test
    void anAdminRemovesACommentAndTheWriterIsTold() throws Exception {
        this.mockMvc.perform(report(commentForm()).with(csrf()));

        this.mockMvc.perform(post("/admin/reports/comment/" + this.comment.getId() + "/remove")
                        .param("reason", "UNKIND").param("tellWriter", "true").with(admin()).with(csrf()))
                .andExpect(redirectedUrl("/admin/reports"));

        assertFalse(this.commentRepository.existsById(this.comment.getId()));
        assertEquals(0, this.reportRepository.count());
        verify(this.emailService).sendRemovedNotice(eq(this.writer.getFullName()), eq(this.writer.getEmail()),
                contains("comment on \"A reported story\""), eq(ReportReason.UNKIND.getLabel()));
    }

    @Test
    void removingAStoryTakesItsCommentsAndAllTheirReports() throws Exception {
        this.mockMvc.perform(report(storyForm()).with(csrf()));
        this.mockMvc.perform(report(commentForm()).with(csrf()));

        this.mockMvc.perform(post("/admin/reports/story/" + this.story.getId() + "/remove")
                        .param("reason", "COPIED").with(admin()).with(csrf()))
                .andExpect(redirectedUrl("/admin/reports"));

        assertFalse(this.articleRepository.existsById(this.story.getId()));
        assertFalse(this.commentRepository.existsById(this.comment.getId()));
        assertEquals(0, this.reportRepository.count());
        verify(this.emailService, never()).sendRemovedNotice(any(), any(), any(), any());
    }

    @Test
    void aReportOutlivesItsReportersAccount() throws Exception {
        this.mockMvc.perform(report(storyForm()).with(member(this.reader)).with(csrf()));
        this.userRepository.delete(this.reader);

        assertEquals(1, this.reportRepository.count());
        this.mockMvc.perform(get("/admin/reports").with(admin()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("A visitor")));
    }

    private String storyForm() {
        return "/report/story/" + this.story.getId();
    }

    private String commentForm() {
        return "/report/comment/" + this.comment.getId();
    }

    /** Every report comes from its own address, so the tests don't use up each other's limit. */
    private static MockHttpServletRequestBuilder report(String url) {
        final String address = "10." + UUID.randomUUID();
        return post(url).param("reason", "SPAM").param("g-recaptcha-response", "person").with(request -> {
            request.setRemoteAddr(address);
            return request;
        });
    }

    private static RequestPostProcessor member(User member) {
        return user(member.getEmail()).roles("USER");
    }

    private static RequestPostProcessor admin() {
        return user("secret@test.bg").roles("ADMIN", "USER");
    }

    private User saveUser(String name) {
        final String suffix = UUID.randomUUID().toString().substring(0, 8);
        return this.userRepository.save(User.builder()
                .fullName(name + " " + suffix).email(name.toLowerCase() + "-" + suffix + "@test.bg").password("x")
                .createdOn(LocalDateTime.now()).enabled(true)
                .roles(new ArrayList<>(this.userRoleRepository.findByName(UserRoleEnum.USER)))
                .articles(new ArrayList<>()).comments(new ArrayList<>()).build());
    }
}

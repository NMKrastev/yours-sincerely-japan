package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.media.TestImages;
import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.Dream;
import com.yourssincerelyjapan.model.entity.User;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Dreams from writing one to "It came true", with the real web layer and database. */
@SpringBootTest
@AutoConfigureMockMvc
class DreamFlowTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private ArticleRepository articleRepository;
    @Autowired private ArticlePictureRepository articlePictureRepository;
    @Autowired private DreamRepository dreamRepository;
    @Autowired private DreamMeTooRepository meTooRepository;
    @Autowired private ReportRepository reportRepository;
    @MockitoBean private EmailService emailService;
    @MockitoBean private ReCaptchaService reCaptchaService;

    private User writer;
    private User reader;
    private Dream dream;

    @BeforeEach
    void setUp() {
        when(this.reCaptchaService.isHuman("person", ReCaptchaService.REPORT_ACTION)).thenReturn(true);
        this.writer = newUser("Writer");
        this.reader = newUser("Reader");
        this.dream = this.dreamRepository.save(Dream.builder().user(this.writer)
                .words("A night in a temple " + UUID.randomUUID()).createdOn(LocalDateTime.now()).build());
    }

    @AfterEach
    void tearDown() {
        this.reportRepository.deleteAll();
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

    private static RequestPostProcessor admin() {
        return user("secret@test.bg").roles("ADMIN", "USER");
    }

    private String page() {
        return "/dreams/" + this.dream.getId();
    }

    private Dream reload() {
        return this.dreamRepository.findById(this.dream.getId()).orElseThrow();
    }

    @Test
    void aMemberPostsADreamWithAPhotoAndDeletesBoth() throws Exception {
        final MockMultipartFile photo = new MockMultipartFile("photo", "snow.jpg", "image/jpeg", TestImages.jpeg(800, 600));

        this.mockMvc.perform(multipart("/dreams/new").file(photo).param("words", " Snow\r\nmonkeys ")
                .with(as(this.reader)).with(csrf())).andExpect(status().is3xxRedirection());

        final Dream posted = this.dreamRepository.findByUser_IdOrderByCreatedOnDesc(this.reader.getId()).get(0);
        assertThat(posted.getWords()).isEqualTo("Snow\nmonkeys");
        final Long pictureId = posted.getPicture().getId();
        this.mockMvc.perform(get("/media/articles/" + pictureId + "/thumb")).andExpect(status().isOk());
        this.mockMvc.perform(get("/dreams")).andExpect(content().string(containsString("/media/articles/" + pictureId + "/thumb")));

        this.mockMvc.perform(delete("/dreams/" + posted.getId()).with(as(this.writer)).with(csrf()))
                .andExpect(status().isForbidden());
        this.mockMvc.perform(delete("/dreams/" + posted.getId()).with(as(this.reader)).with(csrf()))
                .andExpect(redirectedUrl("/dreams"));
        assertThat(this.dreamRepository.existsById(posted.getId())).isFalse();
        assertThat(this.articlePictureRepository.existsById(pictureId)).isFalse();
    }

    @Test
    void aDreamNeedsWordsAndOnlyPhotosAreAccepted() throws Exception {
        this.mockMvc.perform(multipart("/dreams/new").param("words", "  ").with(as(this.reader)).with(csrf()))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Please write what you dream of.")));
        this.mockMvc.perform(multipart("/dreams/new").param("words", "x".repeat(281)).with(as(this.reader)).with(csrf()))
                .andExpect(content().string(containsString("under 280 characters")));
        this.mockMvc.perform(multipart("/dreams/new").file(new MockMultipartFile("photo", "page.html", "text/html", "x".getBytes()))
                        .param("words", "Keep these words").with(as(this.reader)).with(csrf()))
                .andExpect(content().string(containsString("Please use a JPEG, PNG or WebP photo.")))
                .andExpect(content().string(containsString("Keep these words")));

        assertThat(this.dreamRepository.findByUser_IdOrderByCreatedOnDesc(this.reader.getId())).isEmpty();
    }

    @Test
    void visitorsReadDreamsWithoutASessionAndCannotChangeThem() throws Exception {
        for (String url : new String[]{"/dreams", page()}) {
            this.mockMvc.perform(get(url))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString(this.dream.getWords())))
                    .andExpect(content().string(not(containsString("/me-too\""))))
                    .andExpect(result -> assertThat(result.getRequest().getSession(false)).isNull());
        }
        this.mockMvc.perform(get("/dreams/new")).andExpect(redirectedUrl("/users/login"));
        this.mockMvc.perform(post(page() + "/me-too").param("on", "true").with(csrf())).andExpect(redirectedUrl("/users/login"));
        this.mockMvc.perform(delete(page()).with(csrf())).andExpect(redirectedUrl("/users/login"));
        this.mockMvc.perform(get("/dreams/999999999")).andExpect(status().isNotFound());
    }

    @Test
    void meTooShowsTheNameOnceAndNotForYourOwnDream() throws Exception {
        for (User member : new User[]{this.reader, this.reader, this.writer}) {
            this.mockMvc.perform(post(page() + "/me-too").param("on", "true").with(as(member)).with(csrf()))
                    .andExpect(redirectedUrl(page()));
        }
        this.mockMvc.perform(get(page())).andExpect(content().string(containsString(this.reader.getFullName() + "</a> dreams of this too")));

        this.mockMvc.perform(post(page() + "/me-too").param("on", "false").with(as(this.reader)).with(csrf()));
        this.mockMvc.perform(get(page())).andExpect(content().string(not(containsString("dreams of this too"))));
    }

    @Test
    void onlyTheWriterSaysItCameTrueAndOnlyWithTheirOwnStory() throws Exception {
        final Article own = story(this.writer);
        final Article others = story(this.reader);

        this.mockMvc.perform(post(page() + "/came-true").param("on", "true").with(as(this.reader)).with(csrf()))
                .andExpect(status().isForbidden());
        this.mockMvc.perform(post(page() + "/came-true").param("on", "true").param("storyId", String.valueOf(others.getId()))
                .with(as(this.writer)).with(csrf())).andExpect(status().isNotFound());
        assertThat(reload().getCameTrueOn()).isNull();

        this.mockMvc.perform(get(page()).with(as(this.writer))).andExpect(content().string(containsString(own.getTitle())));
        this.mockMvc.perform(post(page() + "/came-true").param("on", "true").param("storyId", String.valueOf(own.getId()))
                .with(as(this.writer)).with(csrf())).andExpect(redirectedUrl(page()));
        this.mockMvc.perform(get("/dreams")).andExpect(content().string(containsString("/articles/single-article/" + own.getId())));

        // The story goes, the dream stays true.
        this.mockMvc.perform(delete("/articles/delete/" + own.getId()).with(as(this.writer)).with(csrf()));
        assertThat(reload().getStory()).isNull();
        assertThat(reload().getCameTrueOn()).isNotNull();

        this.mockMvc.perform(post(page() + "/came-true").param("on", "false").param("storyId", "").with(as(this.writer)).with(csrf()));
        assertThat(reload().getCameTrueOn()).isNull();
    }

    private Article story(User user) {
        return this.articleRepository.save(Article.builder().title("Story " + UUID.randomUUID())
                .content("A quiet week on the islands of Goto.").pictures(new ArrayList<>())
                .createdOn(LocalDateTime.now()).user(user).build());
    }

    @Test
    void aReportedDreamIsKeptOrRemovedByAnAdmin() throws Exception {
        final String form = "/report/dream/" + this.dream.getId();
        this.mockMvc.perform(get(form)).andExpect(status().isOk()).andExpect(content().string(containsString("Report a dream")));
        this.mockMvc.perform(post(form).param("reason", "SPAM").param("g-recaptcha-response", "person").with(csrf()).with(request -> {
            request.setRemoteAddr("10." + UUID.randomUUID());
            return request;
        })).andExpect(redirectedUrl(page()));
        verify(this.emailService).sendReportNotice(contains("dream \"A night in a temple"), any());

        this.mockMvc.perform(get("/admin/reports").with(admin()))
                .andExpect(content().string(containsString(this.dream.getWords())))
                .andExpect(content().string(containsString("Reports (1)")));
        this.mockMvc.perform(post("/admin/reports/dream/" + this.dream.getId() + "/remove")
                        .param("reason", "SPAM").param("tellWriter", "true").with(admin()).with(csrf()))
                .andExpect(redirectedUrl("/admin/reports"));

        assertThat(this.dreamRepository.existsById(this.dream.getId())).isFalse();
        assertThat(this.reportRepository.count()).isZero();
        verify(this.emailService).sendRemovedNotice(eq(this.writer.getFullName()), eq(this.writer.getEmail()), contains("dream"), any());
    }

    @Test
    void whatABlockedMemberWroteIsHidden() throws Exception {
        this.mockMvc.perform(post(page() + "/me-too").param("on", "true").with(as(this.reader)).with(csrf()));

        this.reader.setPostsHidden(true);
        this.userRepository.save(this.reader);
        this.mockMvc.perform(get(page())).andExpect(content().string(not(containsString(this.reader.getFullName()))));

        this.writer.setPostsHidden(true);
        this.userRepository.save(this.writer);
        this.mockMvc.perform(get("/dreams")).andExpect(content().string(not(containsString(this.dream.getWords()))));
        this.mockMvc.perform(get(page())).andExpect(status().isNotFound());
        this.mockMvc.perform(get("/report/dream/" + this.dream.getId())).andExpect(status().isNotFound());
        this.mockMvc.perform(get(page()).with(admin())).andExpect(content().string(containsString("Only admins can see this dream")));
    }
}

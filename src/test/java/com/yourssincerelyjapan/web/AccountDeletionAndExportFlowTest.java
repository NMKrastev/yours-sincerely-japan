package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.ArticlePicture;
import com.yourssincerelyjapan.model.entity.Comment;
import com.yourssincerelyjapan.model.entity.Email;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.entity.UserProfilePicture;
import com.yourssincerelyjapan.model.enums.CategoryEnum;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.repository.ArticlePictureRepository;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.CategoryRepository;
import com.yourssincerelyjapan.repository.CommentRepository;
import com.yourssincerelyjapan.repository.EmailRepository;
import com.yourssincerelyjapan.repository.ProfilePictureRepository;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.repository.UserRoleRepository;
import com.yourssincerelyjapan.scheduler.EmailCopyCleanup;
import com.yourssincerelyjapan.service.EmailService;
import com.yourssincerelyjapan.service.ReCaptchaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Downloading your data and deleting your account from My profile, with the real web layer and database. */
@SpringBootTest
@AutoConfigureMockMvc
class AccountDeletionAndExportFlowTest {

    private static final String PASSWORD = "Current1!";

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private ArticleRepository articleRepository;
    @Autowired private ArticlePictureRepository articlePictureRepository;
    @Autowired private CommentRepository commentRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private com.yourssincerelyjapan.repository.StoryMarkRepository storyMarkRepository;
    @Autowired private com.yourssincerelyjapan.repository.DreamRepository dreamRepository;
    @Autowired private com.yourssincerelyjapan.repository.FollowRepository followRepository;
    @Autowired private com.yourssincerelyjapan.repository.DreamMeTooRepository meTooRepository;
    @Autowired private ProfilePictureRepository profilePictureRepository;
    @Autowired private EmailRepository emailRepository;
    @Autowired private EmailCopyCleanup emailCopyCleanup;
    @Autowired private com.yourssincerelyjapan.repository.RememberMeTokenRepository rememberMeTokenRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private com.yourssincerelyjapan.repository.ReportRepository reportRepository;
    @Autowired private com.yourssincerelyjapan.media.PictureFiles pictureFiles;
    @Autowired private com.yourssincerelyjapan.service.AccountExportService exportService;

    @MockitoBean private EmailService emailService;
    @MockitoBean private ReCaptchaService reCaptchaService;

    private User owner;
    private User other;
    private Article ownersArticle;
    private Article othersArticle;
    private ArticlePicture photo;
    private UserProfilePicture profilePicture;
    private Comment ownersCommentOnOtherArticle;
    private Comment othersCommentOnOwnersArticle;

    @BeforeEach
    void setUp() {
        when(this.reCaptchaService.isHuman("person", ReCaptchaService.ACCOUNT_DELETION_ACTION)).thenReturn(true);
        this.owner = newUser("owner", UserRoleEnum.USER);
        this.other = newUser("other", UserRoleEnum.USER);

        this.photo = this.articlePictureRepository.save(ArticlePicture.builder()
                .name("fuji.jpg").type("image/jpeg").build());
        this.ownersArticle = this.articleRepository.save(Article.builder()
                .title("Owner's story about Kyoto").content("Temples, gardens and green tea in the old capital.")
                .categories(new ArrayList<>(List.of(travel())))
                .pictures(new ArrayList<>(List.of(this.photo)))
                .createdOn(LocalDateTime.now()).user(this.owner).build());
        this.othersArticle = this.articleRepository.save(Article.builder()
                .title("Someone else's story").content("Street food in Osaka, from takoyaki to okonomiyaki.")
                .categories(new ArrayList<>(List.of(travel())))
                .pictures(new ArrayList<>())
                .createdOn(LocalDateTime.now()).user(this.other).build());

        this.ownersCommentOnOtherArticle = this.commentRepository.save(Comment.builder()
                .commentContent("Lovely, I went there too.").createdOn(LocalDateTime.now())
                .user(this.owner).article(this.othersArticle).build());
        this.othersCommentOnOwnersArticle = this.commentRepository.save(Comment.builder()
                .commentContent("Great pictures!").createdOn(LocalDateTime.now())
                .user(this.other).article(this.ownersArticle).build());

        this.profilePicture = this.profilePictureRepository.save(UserProfilePicture.builder()
                .name("me.png").type("image/png").user(this.owner).build());
        this.owner.setProfilePicture(this.profilePicture);
        this.owner = this.userRepository.save(this.owner);

        this.emailRepository.save(Email.builder().emailFrom("noreply@test.bg").emailTo(this.owner.getEmail())
                .emailSubject("Confirm").emailContent("Hi").createdOn(LocalDateTime.now()).sent(true).build());
        this.emailRepository.save(Email.builder().emailFrom(this.owner.getEmail().toUpperCase()).emailTo("inbox@test.bg")
                .emailSubject("Question").emailContent("Hello").receivedOn(LocalDateTime.now()).received(true).build());
    }

    private com.yourssincerelyjapan.model.entity.Category travel() {
        final var existing = this.categoryRepository.findByName(CategoryEnum.TRAVEL);
        if (existing != null) {
            return existing;
        }
        final var category = new com.yourssincerelyjapan.model.entity.Category();
        category.setName(CategoryEnum.TRAVEL);
        return this.categoryRepository.save(category);
    }

    private com.yourssincerelyjapan.model.entity.Dream dream(User user, ArticlePicture picture, Article story) {
        return this.dreamRepository.save(com.yourssincerelyjapan.model.entity.Dream.builder()
                .user(user).words("Snow monkeys in winter").picture(picture).story(story).createdOn(LocalDateTime.now()).build());
    }

    private Long meToo(User user, com.yourssincerelyjapan.model.entity.Dream dream) {
        return this.meTooRepository.save(com.yourssincerelyjapan.model.entity.DreamMeToo.builder()
                .user(user).dream(dream).createdOn(LocalDateTime.now()).build()).getId();
    }

    private com.yourssincerelyjapan.model.entity.Comment comment(User user, Article story, com.yourssincerelyjapan.model.entity.Comment replyTo) {
        return this.commentRepository.save(com.yourssincerelyjapan.model.entity.Comment.builder()
                .commentContent("Hello").user(user).article(story).replyTo(replyTo).createdOn(LocalDateTime.now()).build());
    }

    private Long follow(User follower, User member) {
        return this.followRepository.save(com.yourssincerelyjapan.model.entity.Follow.builder()
                .follower(follower).member(member).createdOn(LocalDateTime.now()).build()).getId();
    }

    private Long mark(User user, Article article) {
        return this.storyMarkRepository.save(com.yourssincerelyjapan.model.entity.StoryMark.builder()
                .user(user).article(article).kind(com.yourssincerelyjapan.model.enums.StoryMarkKind.WANT_TO_GO)
                .createdOn(LocalDateTime.now()).build()).getId();
    }

    private User newUser(String prefix, UserRoleEnum... roles) {
        final List<com.yourssincerelyjapan.model.entity.UserRole> userRoles = new ArrayList<>();
        for (UserRoleEnum role : roles) {
            userRoles.addAll(this.userRoleRepository.findByName(role));
        }
        return this.userRepository.save(User.builder()
                .email(prefix + "-" + UUID.randomUUID() + "@test.bg")
                .fullName(prefix + " user")
                .password(this.passwordEncoder.encode(PASSWORD))
                .enabled(true)
                .createdOn(LocalDateTime.now())
                .roles(userRoles)
                .build());
    }

    private void deleteAs(User user, String password, boolean confirmed, String expectedRedirect) throws Exception {
        var request = delete("/users/profile/account").param("g-recaptcha-response", "person")
                .param("currentPassword", password)
                .with(user(user.getEmail()).roles("USER"))
                .with(csrf());
        if (confirmed) {
            request = request.param("confirmDeletion", "true");
        }
        this.mockMvc.perform(request).andExpect(redirectedUrl(expectedRedirect));
    }

    @Test
    void aProgramCannotDeleteTheAccount() throws Exception {
        for (String answer : new String[]{"program", ""}) {
            this.mockMvc.perform(delete("/users/profile/account").param("g-recaptcha-response", answer)
                            .param("currentPassword", PASSWORD).param("confirmDeletion", "true")
                            .with(user(this.owner.getEmail()).roles("USER")).with(csrf()))
                    .andExpect(redirectedUrl("/users/profile"))
                    .andExpect(flash().attribute("accountDeletionStatus", "NOT_CHECKED"));
        }
        org.junit.jupiter.api.Assertions.assertTrue(this.userRepository.findById(this.owner.getId()).isPresent());
        org.mockito.Mockito.verifyNoInteractions(this.emailService);
        this.mockMvc.perform(get("/users/profile").flashAttr("accountDeletionStatus", "NOT_CHECKED")
                        .with(user(this.owner.getEmail()).roles("USER")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("so your account was not deleted. Please try")));
    }

    @Test
    void deletingYourAccountRemovesEverythingYouCreatedAndKeepsOthersWork() throws Exception {

        this.rememberMeTokenRepository.save(new com.yourssincerelyjapan.model.entity.RememberMeToken(
                UUID.randomUUID().toString(), this.owner.getEmail(), "t", LocalDateTime.now()));

        // One on somebody else's story, and somebody else's on theirs.
        final Long ownersMark = mark(this.owner, this.othersArticle);
        final Long othersMark = mark(this.other, this.ownersArticle);

        // A dream with a photo and a link to their story, and their "Me too" on somebody else's.
        final ArticlePicture dreamPhoto = this.articlePictureRepository.save(ArticlePicture.builder()
                .name("snow.jpg").type("image/jpeg").build());
        final Long ownersDream = dream(this.owner, dreamPhoto, this.ownersArticle).getId();
        final com.yourssincerelyjapan.model.entity.Dream othersDream = dream(this.other, null, null);
        final Long ownersMeToo = meToo(this.owner, othersDream);

        // Conversations the owner started or joined: their own reply under their own comment, and somebody else's.
        final com.yourssincerelyjapan.model.entity.Comment started = comment(this.owner, this.othersArticle, null);
        comment(this.owner, this.othersArticle, started);
        comment(this.other, this.othersArticle, started);
        final com.yourssincerelyjapan.model.entity.Comment onOwnStory = comment(this.other, this.ownersArticle, null);
        comment(this.owner, this.ownersArticle, onOwnStory);
        final Long follows = follow(this.owner, this.other);
        final Long followed = follow(this.other, this.owner);

        deleteAs(this.owner, PASSWORD, true, "/?accountDeleted=true");

        assertThat(this.followRepository.findAllById(java.util.List.of(follows, followed))).isEmpty();
        assertThat(this.dreamRepository.findById(ownersDream)).isEmpty();
        assertThat(this.articlePictureRepository.findById(dreamPhoto.getId())).isEmpty();
        assertThat(this.meTooRepository.findById(ownersMeToo)).isEmpty();
        assertThat(this.dreamRepository.findById(othersDream.getId())).isPresent();
        assertThat(this.storyMarkRepository.findAllById(List.of(ownersMark, othersMark))).isEmpty();

        // "Keep me signed in" browsers are signed out too.
        assertThat(this.rememberMeTokenRepository.countByUsernameIgnoreCase(this.owner.getEmail())).isZero();

        assertThat(this.userRepository.findById(this.owner.getId())).isEmpty();
        assertThat(this.articleRepository.findById(this.ownersArticle.getId())).isEmpty();
        assertThat(this.articlePictureRepository.findById(this.photo.getId())).isEmpty();
        assertThat(this.profilePictureRepository.findById(this.profilePicture.getId())).isEmpty();
        // Your comments, and other people's comments on your stories, go too.
        assertThat(this.commentRepository.findById(this.ownersCommentOnOtherArticle.getId())).isEmpty();
        assertThat(this.commentRepository.findById(this.othersCommentOnOwnersArticle.getId())).isEmpty();
        // Saved email copies to or from the address (case ignored) go too.
        assertThat(this.emailRepository.findAll()).noneMatch(e ->
                this.owner.getEmail().equalsIgnoreCase(e.getEmailTo()) || this.owner.getEmail().equalsIgnoreCase(e.getEmailFrom()));

        // Other people's accounts and stories stay.
        assertThat(this.userRepository.findById(this.other.getId())).isPresent();
        assertThat(this.articleRepository.findById(this.othersArticle.getId())).isPresent();

        verify(this.emailService).sendAccountDeletedNotice("owner user", this.owner.getEmail());
    }

    @Test
    void wrongPasswordOrMissingConfirmationDeletesNothing() throws Exception {

        this.mockMvc.perform(delete("/users/profile/account").param("g-recaptcha-response", "person")
                        .param("currentPassword", "Wrong123!").param("confirmDeletion", "true")
                        .with(user(this.owner.getEmail()).roles("USER")).with(csrf()))
                .andExpect(redirectedUrl("/users/profile"))
                .andExpect(flash().attribute("accountDeletionStatus", "WRONG_PASSWORD"));

        this.mockMvc.perform(delete("/users/profile/account").param("g-recaptcha-response", "person")
                        .param("currentPassword", PASSWORD)
                        .with(user(this.owner.getEmail()).roles("USER")).with(csrf()))
                .andExpect(redirectedUrl("/users/profile"))
                .andExpect(flash().attribute("accountDeletionStatus", "NOT_CONFIRMED"));

        assertThat(this.userRepository.findById(this.owner.getId())).isPresent();
        assertThat(this.articleRepository.findById(this.ownersArticle.getId())).isPresent();
        verify(this.emailService, never()).sendAccountDeletedNotice(anyString(), anyString());
    }

    @Test
    void anAdminCannotDeleteTheirOwnAccount() throws Exception {

        final User admin = newUser("admin", UserRoleEnum.ADMIN, UserRoleEnum.USER);

        this.mockMvc.perform(delete("/users/profile/account").param("g-recaptcha-response", "person")
                        .param("currentPassword", PASSWORD).param("confirmDeletion", "true")
                        .with(user(admin.getEmail()).roles("ADMIN", "USER")).with(csrf()))
                .andExpect(redirectedUrl("/users/profile"))
                .andExpect(flash().attribute("accountDeletionStatus", "ADMIN_CANNOT_DELETE_SELF"));

        assertThat(this.userRepository.findById(admin.getId())).isPresent();
    }

    @Test
    void deletingNeedsSignInAndTheFormToken() throws Exception {

        this.mockMvc.perform(delete("/users/profile/account").param("g-recaptcha-response", "person").param("currentPassword", PASSWORD)
                        .param("confirmDeletion", "true").with(csrf()))
                .andExpect(redirectedUrl("/users/login"));

        this.mockMvc.perform(delete("/users/profile/account").param("g-recaptcha-response", "person").param("currentPassword", PASSWORD)
                        .param("confirmDeletion", "true").with(user(this.owner.getEmail()).roles("USER")))
                .andExpect(status().isForbidden());

        assertThat(this.userRepository.findById(this.owner.getId())).isPresent();
    }

    @Test
    void downloadingYourDataGivesAZipWithYourAccountStoriesAndComments() throws Exception {

        mark(this.owner, this.othersArticle);
        dream(this.owner, null, this.ownersArticle);
        meToo(this.owner, dream(this.other, null, null));
        follow(this.owner, this.other);

        final MockHttpServletResponse response = this.mockMvc.perform(get("/users/profile/export")
                        .with(user(this.owner.getEmail()).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/zip"))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.startsWith("attachment; filename=\"yours-sincerely-japan-my-data-")))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn().getResponse();

        final String body = new String(unzip(response).get("my-data.json"), StandardCharsets.UTF_8);
        final JsonNode json = JsonMapper.builder().build().readTree(body);

        assertThat(json.get("account").get("email").asString()).isEqualTo(this.owner.getEmail());
        assertThat(json.get("account").get("fullName").asString()).isEqualTo("owner user");
        assertThat(json.get("account").get("profilePicture").get("url").asString())
                .endsWith("/media/profiles/" + this.profilePicture.getId());
        assertThat(json.get("articles")).hasSize(1);
        assertThat(json.get("articles").get(0).get("title").asString()).isEqualTo("Owner's story about Kyoto");
        assertThat(json.get("articles").get(0).get("categories").get(0).asString()).isEqualTo("TRAVEL");
        assertThat(json.get("articles").get(0).get("photos").get(0).get("url").asString())
                .endsWith("/media/articles/" + this.photo.getId());
        assertThat(json.get("savedStories")).isEmpty();
        assertThat(json.get("dreams").get(0).get("dream").asString()).isEqualTo("Snow monkeys in winter");
        assertThat(json.get("dreams").get(0).get("story").get("title").asString()).isEqualTo("Owner's story about Kyoto");
        assertThat(json.get("dreamsYouShare")).hasSize(1);
        assertThat(json.get("following").get(0).get("member").asString()).isEqualTo(this.other.getFullName());
        assertThat(json.get("wantToGo").get(0).get("story").get("title").asString()).isEqualTo("Someone else's story");
        assertThat(json.get("comments")).hasSize(1);
        assertThat(json.get("comments").get(0).get("comment").asString()).isEqualTo("Lovely, I went there too.");
        assertThat(json.get("comments").get(0).get("onArticle").get("title").asString()).isEqualTo("Someone else's story");

        // Never the password hash, and nothing of other users.
        assertThat(body).doesNotContain(this.owner.getPassword()).doesNotContain("Great pictures!")
                .doesNotContain(this.other.getEmail());
    }

    private static java.util.Map<String, byte[]> unzip(MockHttpServletResponse response) throws Exception {
        final java.util.Map<String, byte[]> files = new java.util.LinkedHashMap<>();
        try (var zip = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(response.getContentAsByteArray()))) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                files.put(entry.getName(), zip.readAllBytes());
            }
        }
        return files;
    }

    private java.util.Map<String, byte[]> download() throws Exception {
        return unzip(this.mockMvc.perform(get("/users/profile/export").with(user(this.owner.getEmail()).roles("USER")))
                .andExpect(status().isOk()).andReturn().getResponse());
    }

    @Test
    void theDownloadHasThePhotosAsTheyWereUploaded() throws Exception {
        final byte[] kyoto = com.yourssincerelyjapan.media.TestImages.jpeg(30, 20);
        final byte[] me = com.yourssincerelyjapan.media.TestImages.png(20, 20, false);
        final byte[] snow = com.yourssincerelyjapan.media.TestImages.jpeg(40, 20);
        // Names come from whoever uploads: this one must not lead out of the folder when the zip is opened.
        final ArticlePicture dreamPhoto = this.articlePictureRepository.save(ArticlePicture.builder()
                .name("../../雪 猿\\" + "\uD842\uDFB7".repeat(60) + ".jpg").type("image/jpeg").storedOnDisk(true).build());
        this.pictureFiles.store(com.yourssincerelyjapan.media.PictureKind.ARTICLE, this.photo.getId(), kyoto);
        this.pictureFiles.store(com.yourssincerelyjapan.media.PictureKind.ARTICLE, dreamPhoto.getId(), snow);
        this.pictureFiles.store(com.yourssincerelyjapan.media.PictureKind.PROFILE, this.profilePicture.getId(), me);
        dream(this.owner, dreamPhoto, null);

        final var files = download();

        final JsonNode json = JsonMapper.builder().build().readTree(files.get("my-data.json"));
        final String kyotoFile = json.get("articles").get(0).get("photos").get(0).get("file").asString();
        final String snowFile = json.get("dreams").get(0).get("photo").get("file").asString();
        final String myFile = json.get("account").get("profilePicture").get("file").asString();
        assertThat(kyotoFile).isEqualTo("photos/" + this.photo.getId() + "-fuji.jpg");
        assertThat(myFile).isEqualTo("photos/profile-" + this.profilePicture.getId() + "-me.png");
        assertThat(snowFile).startsWith("photos/" + dreamPhoto.getId() + "-").endsWith(".jpg")
                .doesNotContain("\\").matches("photos/[^/]+");
        assertThat(files).containsOnlyKeys("my-data.json", myFile, kyotoFile, snowFile);
        assertThat(files.get(kyotoFile)).isEqualTo(kyoto);
        assertThat(files.get(snowFile)).isEqualTo(snow);
        assertThat(files.get(myFile)).isEqualTo(me);
    }

    @Test
    void aPhotoThatCannotBeReadLeavesTheZipUnfinishedButADeletedOneIsOnlyLeftOut(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) throws Exception {
        final var output = new java.io.ByteArrayOutputStream();
        final byte[] json = "{}".getBytes();

        // A folder can't be read as a file.
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> this.exportService.writeZip(
                new com.yourssincerelyjapan.service.AccountExportService.Export(json, java.util.Map.of("photos/1-a.jpg", folder)), output))
                .isInstanceOf(java.io.IOException.class);
        // Without its list of files at the end, no computer opens it as a whole zip.
        assertThat(new String(output.toByteArray(), StandardCharsets.ISO_8859_1)).doesNotContain("PK\5\6");

        output.reset();
        this.exportService.writeZip(new com.yourssincerelyjapan.service.AccountExportService.Export(json,
                java.util.Map.of("photos/1-a.jpg", folder.resolve("gone"))), output);
        assertThat(new String(output.toByteArray(), StandardCharsets.ISO_8859_1)).contains("PK\5\6");
    }

    @Test
    void theDownloadHasReportsEmailsAndWhatIsWaiting() throws Exception {
        this.reportRepository.save(com.yourssincerelyjapan.model.entity.Report.builder().article(this.othersArticle)
                .reporter(this.owner).reason(com.yourssincerelyjapan.model.enums.ReportReason.SPAM).note("An advert")
                .createdOn(LocalDateTime.now()).build());
        this.reportRepository.save(com.yourssincerelyjapan.model.entity.Report.builder().article(this.ownersArticle)
                .reporter(this.other).reason(com.yourssincerelyjapan.model.enums.ReportReason.COPIED).note("About the owner")
                .createdOn(LocalDateTime.now()).build());
        this.emailRepository.save(Email.builder().emailFrom("noreply@test.bg").emailTo(this.other.getEmail())
                .emailSubject("For the other").emailContent("Hi").createdOn(LocalDateTime.now()).sent(true).build());
        this.rememberMeTokenRepository.save(new com.yourssincerelyjapan.model.entity.RememberMeToken(
                UUID.randomUUID().toString(), this.owner.getEmail(), "secret-token", LocalDateTime.now()));
        this.owner.setPendingEmail("new-" + this.owner.getEmail());
        this.owner.setPendingEmailToken(UUID.randomUUID().toString());
        this.owner = this.userRepository.save(this.owner);

        final String body = new String(download().get("my-data.json"), StandardCharsets.UTF_8);

        final JsonNode json = JsonMapper.builder().build().readTree(body);
        assertThat(json.get("reportsYouMade")).hasSize(1);
        assertThat(json.get("reportsYouMade").get(0).get("note").asString()).isEqualTo("An advert");
        assertThat(json.get("reportsYouMade").get(0).get("about").asString())
                .endsWith("/articles/single-article/" + this.othersArticle.getId());
        assertThat(json.get("emails")).extracting(email -> email.get("subject").asString())
                .containsExactlyInAnyOrder("Confirm", "Question");
        assertThat(json.get("account").get("newEmailWaitingForConfirmation").asString())
                .isEqualTo("new-" + this.owner.getEmail());
        assertThat(json.get("account").get("keepMeSignedInLastUsedOn")).hasSize(1);
        // Secrets, and that somebody reported their story, stay out.
        assertThat(body).doesNotContain("secret-token", this.owner.getPendingEmailToken(), "About the owner", "For the other");
    }

    @Test
    void downloadingNeedsSignIn() throws Exception {
        this.mockMvc.perform(get("/users/profile/export")).andExpect(redirectedUrl("/users/login"));
    }

    @Test
    void theProfilePageOffersDownloadAndDeletion() throws Exception {
        this.mockMvc.perform(get("/users/profile").with(user(this.owner.getEmail()).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("Download my data"),
                        org.hamcrest.Matchers.containsString("href=\"/users/profile/export\""),
                        org.hamcrest.Matchers.containsString("id=\"deleteAccountModal\""),
                        org.hamcrest.Matchers.containsString("name=\"confirmDeletion\""))));
    }

    @Test
    void theHomePageConfirmsTheDeletion() throws Exception {
        this.mockMvc.perform(get("/").param("accountDeleted", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Your account and everything you posted have been deleted")));
    }

    @Test
    void savedEmailCopiesOlderThan90DaysAreDeleted() {

        final Email old = this.emailRepository.save(Email.builder().emailFrom("a@test.bg").emailTo("b@test.bg")
                .emailSubject("Old").emailContent("x").createdOn(LocalDateTime.now().minusDays(91)).sent(true).build());
        final Email oldReceived = this.emailRepository.save(Email.builder().emailFrom("c@test.bg").emailTo("d@test.bg")
                .emailSubject("Old contact").emailContent("x").receivedOn(LocalDateTime.now().minusDays(120)).received(true).build());
        final Email recent = this.emailRepository.save(Email.builder().emailFrom("a@test.bg").emailTo("b@test.bg")
                .emailSubject("Recent").emailContent("x").createdOn(LocalDateTime.now().minusDays(89)).sent(true).build());

        assertThat(this.emailCopyCleanup.deleteOldCopies()).isGreaterThanOrEqualTo(2);

        assertThat(this.emailRepository.findById(old.getId())).isEmpty();
        assertThat(this.emailRepository.findById(oldReceived.getId())).isEmpty();
        assertThat(this.emailRepository.findById(recent.getId())).isPresent();
    }
}

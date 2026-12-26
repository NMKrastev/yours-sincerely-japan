package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.media.MediaStorage;
import com.yourssincerelyjapan.media.PictureKind;
import com.yourssincerelyjapan.media.TestImages;
import com.yourssincerelyjapan.model.entity.*;
import com.yourssincerelyjapan.model.enums.CategoryEnum;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.repository.*;
import com.yourssincerelyjapan.service.EmailService;
import com.yourssincerelyjapan.service.ReCaptchaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Attacks on a site with members: changing other people's things, harmful text, hidden photo details, flooding, guessing. */
@SpringBootTest
@AutoConfigureMockMvc
class SecurityGapsTest {

    private static final String PASSWORD = "Rules123!";
    /** If a page ever ran the template code in here, it would show EVALUATED, which no page shows otherwise (a number
     *  like 1337 could turn up by chance in a random email or code). */
    private static final String EVALUATED = "ysjRAN";
    private static final String HARMFUL = "<script>alert(1)</script>\"'><img src=x onerror=alert(1)>[[${'ysj'+'RAN'}]]";
    private static final String HIDDEN_PLACE = "SECRET-42.6977N-23.3219E";

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private ArticleRepository articleRepository;
    @Autowired private ArticlePictureRepository articlePictureRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private CommentRepository commentRepository;
    @Autowired private ConfirmationRepository confirmationRepository;
    @Autowired private DreamRepository dreamRepository;
    @Autowired private MediaStorage storage;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired @Qualifier("requestMappingHandlerMapping") private RequestMappingHandlerMapping pages;
    @MockitoBean private EmailService emailService;
    @MockitoBean private ReCaptchaService reCaptchaService;

    private User owner;
    private User stranger;

    @BeforeEach
    void setUp() {
        this.owner = newMember("Owner");
        this.stranger = newMember("Stranger");
        when(this.reCaptchaService.isHuman(any(), any())).thenReturn(true);
        if (this.categoryRepository.findByName(CategoryEnum.FOOD) == null) {
            final Category food = new Category();
            food.setName(CategoryEnum.FOOD);
            this.categoryRepository.save(food);
        }
    }

    private User newMember(String name) {
        return this.userRepository.save(User.builder().email(UUID.randomUUID().toString().substring(0, 18) + "@test.bg")
                .fullName(name).password(this.passwordEncoder.encode(PASSWORD)).enabled(true).createdOn(LocalDateTime.now())
                .roles(new ArrayList<>(this.userRoleRepository.findByName(UserRoleEnum.USER))).build());
    }

    private static RequestPostProcessor as(User member) {
        return user(member.getEmail()).roles("USER");
    }

    private static RequestPostProcessor admin() {
        return user("secret@test.bg").roles("ADMIN", "USER");
    }

    private ResultActions write(RequestPostProcessor who, String content, MockMultipartFile... photos) throws Exception {
        final MockMultipartHttpServletRequestBuilder form = multipart("/articles/new");
        for (MockMultipartFile photo : photos) {
            form.file(photo);
        }
        return this.mockMvc.perform(form.param("title", "A story").param("content", content).param("selected", "food")
                .with(who).with(csrf()));
    }

    private Article newStory(User writer, MockMultipartFile... photos) throws Exception {
        final String address = write(as(writer), "Some story content that is long enough.", photos)
                .andReturn().getResponse().getRedirectedUrl();
        return this.articleRepository.findById(Long.valueOf(address.replaceAll(".*/", ""))).orElseThrow();
    }

    private static MockMultipartFile photo(String field, String name, byte[] bytes) {
        return new MockMultipartFile(field, name, "image/jpeg", bytes);
    }

    /** A photo with a note hidden in it, where phones write the place. */
    private static byte[] withHiddenPlace(byte[] jpeg) {
        final byte[] note = ("Exif\0\0" + HIDDEN_PLACE).getBytes(StandardCharsets.ISO_8859_1);
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(jpeg, 0, 2);
        out.write(0xFF);
        out.write(0xE1);
        out.write(note.length + 2 >> 8);
        out.write(note.length + 2 & 0xFF);
        out.write(note, 0, note.length);
        out.write(jpeg, 2, jpeg.length - 2);
        return out.toByteArray();
    }

    // --- Other people's things ---

    /** Also pages added later: whatever stands under /admin, and every change without the form's own token. */
    @Test
    void noAdminPageOpensForMembersAndNoChangeWorksWithoutTheFormsToken() throws Exception {
        int checked = 0;
        for (var mapping : this.pages.getHandlerMethods().keySet()) {
            for (String pattern : mapping.getPatternValues()) {
                final String address = pattern.replaceAll("\\{type[^}]*}", "story").replaceAll("\\{[^}]*}", "999999");
                for (var method : mapping.getMethodsCondition().getMethods()) {
                    if (pattern.startsWith("/admin")) {
                        this.mockMvc.perform(request(HttpMethod.valueOf(method.name()), address).with(csrf()).with(as(this.stranger)))
                                .andExpect(status().isForbidden());
                        this.mockMvc.perform(request(HttpMethod.valueOf(method.name()), address).with(csrf()))
                                .andExpect(redirectedUrl("/users/login"));
                        checked++;
                    }
                    if (!List.of("GET", "HEAD").contains(method.name())) {
                        this.mockMvc.perform(request(HttpMethod.valueOf(method.name()), address).with(as(this.stranger)))
                                .andExpect(status().isForbidden());
                        checked++;
                    }
                }
            }
        }
        assertThat(checked).isGreaterThan(30);
    }

    @Test
    void nobodyChangesSomeoneElsesStoryOrItsPhotos() throws Exception {
        final Article story = newStory(this.owner, photo("uploadImages", "a.jpg", TestImages.jpeg(900, 600)));
        final Long pictureId = this.articlePictureRepository.findAll().stream().mapToLong(ArticlePicture::getId).max().orElseThrow();
        final Article ownStory = newStory(this.stranger);

        this.mockMvc.perform(get("/articles/edit/" + story.getId()).with(as(this.stranger))).andExpect(status().isForbidden());
        this.mockMvc.perform(patch("/articles/edit/" + story.getId()).param("title", "Changed")
                        .param("content", "Changed content that is long enough.").param("selected", "food").with(as(this.stranger)).with(csrf()))
                .andExpect(status().isForbidden());
        // Their photo's number sent with one's own story
        this.mockMvc.perform(patch("/articles/edit/" + ownStory.getId()).param("title", "Mine")
                        .param("content", "Mine, and content that is long enough.").param("selected", "food")
                        .param("removePictures", pictureId.toString()).with(as(this.stranger)).with(csrf()))
                .andExpect(redirectedUrl("/articles/single-article/" + ownStory.getId()));

        assertThat(this.articleRepository.findById(story.getId()).orElseThrow().getTitle()).isEqualTo("A story");
        assertThat(this.articlePictureRepository.existsById(pictureId)).isTrue();
    }

    @Test
    void theNumberOfSomeoneElsesCommentSentWithANewOneChangesNothing() throws Exception {
        final Article story = newStory(this.owner);
        final Comment comment = this.commentRepository.save(Comment.builder().commentContent("Owner's words")
                .createdOn(LocalDateTime.now()).user(this.owner).article(story).build());

        this.mockMvc.perform(post("/articles/single-article/comment/" + story.getId()).param("id", comment.getId().toString())
                .param("commentContent", "Changed").with(as(this.stranger)).with(csrf())).andExpect(status().is3xxRedirection());

        assertThat(this.commentRepository.findById(comment.getId()).orElseThrow().getCommentContent()).isEqualTo("Owner's words");
    }

    @Test
    void hiddenStoriesCannotBeCommented() throws Exception {
        final Article story = newStory(this.owner);
        this.owner.setPostsHidden(true);
        this.userRepository.save(this.owner);
        final long before = this.commentRepository.count();

        this.mockMvc.perform(post("/articles/single-article/comment/" + story.getId()).param("commentContent", "Hello")
                .with(as(this.stranger)).with(csrf())).andExpect(status().isNotFound());

        assertThat(this.commentRepository.count()).isEqualTo(before);
    }

    // --- Harmful text ---

    @Test
    void harmfulTextStaysText() throws Exception {
        this.owner.setFullName("<img src=x>${'ysj'+'RAN'}");
        this.owner.setAbout(HARMFUL);
        this.userRepository.save(this.owner);
        final Article story = this.articleRepository.save(Article.builder().title("</script><img src=x>").content(HARMFUL)
                .createdOn(LocalDateTime.now()).categories(new ArrayList<>(List.of(this.categoryRepository.findByName(CategoryEnum.FOOD))))
                .pictures(new ArrayList<>()).user(this.owner).build());
        final Comment comment = this.commentRepository.save(Comment.builder().commentContent(HARMFUL)
                .createdOn(LocalDateTime.now()).user(this.owner).article(story).build());
        final Dream dream = this.dreamRepository.save(Dream.builder().user(this.owner).words(HARMFUL).createdOn(LocalDateTime.now()).build());

        for (String page : new String[]{"/", "/articles/single-article/" + story.getId(), "/dreams", "/dreams/" + dream.getId(),
                "/members/" + this.owner.getId(), "/categories/food", "/feed.xml", "/report/comment/" + comment.getId(),
                "/search?q=script", "/admin/users/all", "/admin/users/edit/" + this.owner.getId(), "/articles/edit/" + story.getId()}) {
            this.mockMvc.perform(get(page).with(admin()))
                    .andExpect(status().isOk())
                    .andExpect(content().string(not(containsString("<script>alert"))))
                    .andExpect(content().string(not(containsString("<img src=x"))))
                    .andExpect(content().string(not(containsString(EVALUATED))));
        }
    }

    // --- Photos ---

    @Test
    void thePlaceHiddenInAPhotoIsNeverServed() throws Exception {
        newStory(this.owner, photo("uploadImages", "a.jpg", withHiddenPlace(TestImages.jpeg(900, 600))));
        final Long pictureId = this.articlePictureRepository.findAll().stream().mapToLong(ArticlePicture::getId).max().orElseThrow();

        final byte[] served = this.mockMvc.perform(get("/media/articles/" + pictureId)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(served, StandardCharsets.ISO_8859_1)).doesNotContain(HIDDEN_PLACE);
    }

    @Test
    void photosThatCannotBeCleanedAreRefusedAndTheWordsStay() throws Exception {
        final long pictures = this.articlePictureRepository.count();
        final List<Long> folders = this.storage.ids(PictureKind.ARTICLE);

        write(as(this.owner), "Words that must not be lost.",
                photo("uploadImages", "fine.jpg", TestImages.jpeg(900, 600)),
                photo("uploadImages", "huge.jpg", withHiddenPlace(TestImages.jpeg(8500, 6000))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("read huge.jpg. Please use")))
                .andExpect(content().string(containsString("Words that must not be lost.")));
        this.mockMvc.perform(multipart("/dreams/new").file(photo("photo", "broken.jpg", "half".getBytes()))
                        .param("words", "A dream to keep").with(as(this.owner)).with(csrf()))
                .andExpect(content().string(containsString("read broken.jpg. Please use")))
                .andExpect(content().string(containsString("A dream to keep")));
        this.mockMvc.perform(multipart(HttpMethod.PATCH, "/users/profile/profilePicture")
                        .file(photo("profilePicture", "broken.jpg", "half".getBytes())).with(as(this.owner)).with(csrf()))
                .andExpect(redirectedUrl("/users/profile"))
                .andExpect(flash().attribute("profilePictureProblem", containsString("broken.jpg")));

        assertThat(this.articlePictureRepository.count()).isEqualTo(pictures);
        assertThat(this.storage.ids(PictureKind.ARTICLE)).isEqualTo(folders);
        assertThat(this.articleRepository.findArticleByUserOrderByCreatedOnDesc(
                org.springframework.data.domain.PageRequest.of(0, 5), this.owner)).isEmpty();
    }

    @Test
    void anEditWithAnUnreadablePhotoChangesNothing() throws Exception {
        final Article story = newStory(this.owner);

        this.mockMvc.perform(multipart(HttpMethod.PATCH, "/articles/edit/" + story.getId())
                        .file(photo("uploadImages", "broken.jpg", "half".getBytes()))
                        .param("title", "New title").param("content", "New content that is long enough.").param("selected", "food")
                        .with(as(this.owner)).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("read broken.jpg. Please use")))
                .andExpect(content().string(containsString("New content that is long enough.")));

        assertThat(this.articleRepository.findById(story.getId()).orElseThrow().getTitle()).isEqualTo("A story");
    }

    // --- Flooding ---

    @Test
    void aMemberPostsTenStoriesADayButAdminsAsManyAsTheyLike() throws Exception {
        for (int i = 0; i < 10; i++) {
            write(as(this.owner), "Some story content that is long enough.").andExpect(status().is3xxRedirection());
        }
        write(as(this.owner), "The eleventh story of the day.").andExpect(status().isTooManyRequests())
                .andExpect(content().string(containsString("You have posted ten stories today")))
                .andExpect(content().string(containsString("The eleventh story of the day.")));
        write(as(this.stranger), "Some story content that is long enough.").andExpect(status().is3xxRedirection());

        for (int i = 0; i < 12; i++) {
            write(user(this.userRepository.save(this.owner).getEmail()).roles("ADMIN", "USER"), "An admin's story, long enough.")
                    .andExpect(status().is3xxRedirection());
        }
    }

    @Test
    void aMemberPostsTwentyDreamsADay() throws Exception {
        for (int i = 0; i < 20; i++) {
            this.mockMvc.perform(multipart("/dreams/new").param("words", "Dream " + i).with(as(this.owner)).with(csrf()))
                    .andExpect(status().is3xxRedirection());
        }
        this.mockMvc.perform(multipart("/dreams/new").param("words", "One more dream").with(as(this.owner)).with(csrf()))
                .andExpect(status().isTooManyRequests())
                .andExpect(content().string(containsString("You have posted twenty dreams today")))
                .andExpect(content().string(containsString("One more dream")));
    }

    @Test
    void storiesHaveAMostLengthAndNumberOfPhotos() throws Exception {
        write(as(this.owner), "x".repeat(50_001)).andExpect(status().isOk())
                .andExpect(content().string(containsString("under 50,000 characters")));
        // A new line counts as one character, as in the editor.
        write(as(this.owner), "x\r\n".repeat(25_000)).andExpect(status().is3xxRedirection());

        final MockMultipartFile[] many = new MockMultipartFile[21];
        java.util.Arrays.fill(many, photo("uploadImages", "a.jpg", TestImages.jpeg(30, 20)));
        write(as(this.owner), "A story with too many photos.", many).andExpect(status().isOk())
                .andExpect(content().string(containsString("up to 20 photos")));

        final Article story = newStory(this.owner, java.util.Arrays.copyOf(many, 20));
        this.mockMvc.perform(multipart(HttpMethod.PATCH, "/articles/edit/" + story.getId()).file(many[0])
                        .param("title", "T").param("content", "Content that is long enough.").param("selected", "food")
                        .with(as(this.owner)).with(csrf()))
                .andExpect(content().string(containsString("up to 20 photos")));
    }

    @Test
    void tenAccountsAnHourFromOneConnection() throws Exception {
        for (int i = 0; i < 10; i++) {
            signUp("203.0.113.50").andExpect(redirectedUrl("/users/login?isRegistered=true"));
        }
        signUp("203.0.113.50").andExpect(status().isOk())
                .andExpect(content().string(containsString("so this one was not made")));
        signUp("203.0.113.51").andExpect(redirectedUrl("/users/login?isRegistered=true"));

        verify(this.emailService, times(11)).sendHtmlVerificationEmail(any(), any(), any());
    }

    private ResultActions signUp(String ip) throws Exception {
        return this.mockMvc.perform(multipart("/users/registration").file(new MockMultipartFile("profilePicture", new byte[0]))
                .param("fullName", "New member").param("email", UUID.randomUUID().toString().substring(0, 18) + "@test.bg")
                .param("password", PASSWORD).param("confirmPassword", PASSWORD).param("g-recaptcha-response", "x")
                .param("roles[0].name", "ADMIN").with(csrf()).with(request -> {
                    request.setRemoteAddr(ip);
                    return request;
                }));
    }

    @Test
    void fiveLinksToNewAddressesADay() throws Exception {
        for (int i = 0; i < 5; i++) {
            changeEmail(PASSWORD).andExpect(flash().attribute("emailChangeStatus", "SENT"));
        }
        changeEmail(PASSWORD).andExpect(flash().attribute("emailChangeStatus", "TOO_MANY_LINKS"));

        verify(this.emailService, times(5)).sendEmailChangeConfirmation(any(), anyString(), any());
    }

    private ResultActions changeEmail(String password) throws Exception {
        return this.mockMvc.perform(patch("/users/profile/email").param("g-recaptcha-response", "x").param("email", UUID.randomUUID().toString().substring(0, 18) + "@test.bg")
                .param("currentPassword", password).with(as(this.owner)).with(csrf()));
    }

    // --- Guessing and old links ---

    @Test
    void afterFiveWrongPasswordsMyProfileWaits() throws Exception {
        for (int i = 0; i < 5; i++) {
            changeEmail("wrong").andExpect(flash().attribute("emailChangeStatus", "WRONG_PASSWORD"));
        }
        changeEmail(PASSWORD).andExpect(flash().attribute("emailChangeStatus", "TOO_MANY_PASSWORDS"));
        // One count for all three, so the next form isn't five more guesses.
        this.mockMvc.perform(patch("/users/profile/password").param("g-recaptcha-response", "x").param("currentPassword", PASSWORD).param("password", "Another1!")
                        .param("confirmPassword", "Another1!").with(as(this.owner)).with(csrf()))
                .andExpect(flash().attribute("passwordChangeStatus", "TOO_MANY_PASSWORDS"));
        this.mockMvc.perform(delete("/users/profile/account").param("g-recaptcha-response", "x").param("currentPassword", PASSWORD).param("confirmDeletion", "true")
                        .with(as(this.owner)).with(csrf()))
                .andExpect(flash().attribute("accountDeletionStatus", "TOO_MANY_PASSWORDS"));

        assertThat(this.userRepository.existsById(this.owner.getId())).isTrue();
    }

    @Test
    void aRightPasswordForgetsTheWrongOnes() throws Exception {
        for (int round = 0; round < 2; round++) {
            for (int i = 0; i < 4; i++) {
                changeEmail("wrong").andExpect(flash().attribute("emailChangeStatus", "WRONG_PASSWORD"));
            }
            changeEmail(PASSWORD).andExpect(flash().attribute("emailChangeStatus", "SENT"));
        }
    }

    @Test
    void signUpLinksWorkForSevenDays() throws Exception {
        this.owner.setEnabled(false);
        this.stranger.setEnabled(false);
        openSignUpLink(this.owner, LocalDateTime.now().minusDays(6))
                .andExpect(redirectedUrl("/users/login?emailConfirmed=true"));
        openSignUpLink(this.stranger, LocalDateTime.now().minusDays(8)).andExpect(redirectedUrl("/users/login?isInvalidToken=true"));

        assertThat(this.userRepository.findById(this.owner.getId()).orElseThrow().isEnabled()).isTrue();
        assertThat(this.userRepository.findById(this.stranger.getId()).orElseThrow().isEnabled()).isFalse();
    }

    @Test
    void aSignUpLinkThatNoLongerWorksSaysSoAtOnce() throws Exception {
        this.owner.setEnabled(false);
        final UserAccountConfirmation old = new UserAccountConfirmation(this.userRepository.save(this.owner));
        old.setCreatedOn(LocalDateTime.now().minusDays(8));
        this.confirmationRepository.save(old);

        for (final String token : java.util.List.of(old.getSecret(), "no-such-token")) {
            this.mockMvc.perform(get("/users/account-verification").param("token", token))
                    .andExpect(redirectedUrl("/users/login?isInvalidToken=true"));
        }
    }

    /** Programs that check emails open the links in them. */
    @Test
    void openingTheSignUpLinkOnlyShowsAButton() throws Exception {
        this.owner.setEnabled(false);
        final UserAccountConfirmation confirmation =
                this.confirmationRepository.save(new UserAccountConfirmation(this.userRepository.save(this.owner)));

        this.mockMvc.perform(get("/users/account-verification").param("token", confirmation.getSecret()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("action=\"/users/account-verification\"")))
                .andExpect(content().string(containsString("Confirm email</button>")));

        assertThat(this.userRepository.findById(this.owner.getId()).orElseThrow().isEnabled()).isFalse();
    }

    private ResultActions openSignUpLink(User member, LocalDateTime sentOn) throws Exception {
        final UserAccountConfirmation confirmation = new UserAccountConfirmation(this.userRepository.save(member));
        confirmation.setCreatedOn(sentOn);
        this.confirmationRepository.save(confirmation);
        return this.mockMvc.perform(post("/users/account-verification").param("token", confirmation.getSecret()).with(csrf()));
    }

    // --- Odd requests that used to be error pages ---

    @ParameterizedTest
    @ValueSource(strings = {"/dreams", "/search?q=ab", "/categories/food", "/categories/all", "/places/kyoto"})
    void pageNumbersBeyondCountingAreNotFound(String address) throws Exception {
        final String page = address + (address.contains("?") ? "&" : "?") + "page=";
        this.mockMvc.perform(get(page + "2147483647")).andExpect(status().isNotFound());
        // Past the end of the list, so on to its last page.
        this.mockMvc.perform(get(page + "1000000")).andExpect(status().is3xxRedirection());
    }

    @Test
    void deletingAProfilePictureThatIsntThereIsFine() throws Exception {
        this.mockMvc.perform(delete("/users/profile/deleteProfilePicture").with(as(this.owner)).with(csrf()))
                .andExpect(redirectedUrl("/users/profile"));
        this.mockMvc.perform(patch("/users/profile/profilePicture").with(as(this.owner)).with(csrf()))
                .andExpect(status().isUnsupportedMediaType());
    }
}

package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.entity.*;
import com.yourssincerelyjapan.model.enums.CategoryEnum;
import com.yourssincerelyjapan.model.enums.ReportReason;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.repository.*;
import com.yourssincerelyjapan.service.EmailService;
import com.yourssincerelyjapan.service.ReCaptchaService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** An admin blocks a member: they are out and stay out, their posts can be hidden, and it can be undone. */
@SpringBootTest
@AutoConfigureMockMvc
class MemberBlockFlowTest {

    private static final String PASSWORD = "Blocked1!";
    private static final String BLOCKED = "This account is blocked";

    @Autowired private MockMvc mockMvc;
    @Autowired private com.yourssincerelyjapan.media.PictureFiles pictureFiles;
    @Autowired private com.yourssincerelyjapan.service.ProfilePictureService profilePictureService;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private ArticleRepository articleRepository;
    @Autowired private ArticlePictureRepository articlePictureRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private CommentRepository commentRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @MockitoBean private EmailService emailService;
    @MockitoBean private ReCaptchaService reCaptchaService;

    private User member;
    private User other;
    private Article story;
    private Article otherStory;
    private Long pictureId;
    private String commentText;

    @BeforeEach
    void setUp() {
        when(this.reCaptchaService.isHuman("person", ReCaptchaService.PASSWORD_RESET_ACTION)).thenReturn(true);
        when(this.reCaptchaService.isHuman("person", ReCaptchaService.FORGOT_PASSWORD_ACTION)).thenReturn(true);
        when(this.reCaptchaService.isHuman("person", ReCaptchaService.REPORT_ACTION)).thenReturn(true);
        this.member = saveUser("Member", UserRoleEnum.USER);
        this.other = saveUser("Other", UserRoleEnum.USER);
        this.story = saveStory(this.member);
        this.otherStory = saveStory(this.other);
        this.pictureId = this.story.getPictures().get(0).getId();
        this.commentText = "Comment " + UUID.randomUUID();
        this.commentRepository.save(Comment.builder().commentContent(this.commentText).createdOn(LocalDateTime.now())
                .user(this.member).article(this.otherStory).build());
    }

    @Test
    void aBlockedMemberIsSignedOutAndCannotSignIn() throws Exception {
        final MvcResult signedIn = signIn(PASSWORD).andExpect(redirectedUrl("/")).andReturn();
        final MockHttpSession session = (MockHttpSession) signedIn.getRequest().getSession(false);
        final Cookie rememberMe = signedIn.getResponse().getCookie("remember-me");
        this.mockMvc.perform(get("/users/profile").session(session)).andExpect(status().isOk());

        block(false, true).andExpect(redirectedUrl("/admin/users/all"));

        // Neither the open session nor "Keep me signed in" lets them in again.
        this.mockMvc.perform(get("/users/profile").session(session)).andExpect(redirectedUrl("/users/login"));
        this.mockMvc.perform(get("/users/profile").cookie(rememberMe)).andExpect(redirectedUrl("/users/login"));

        signIn(PASSWORD).andExpect(forwardedUrl("/users/login-error"));
        verify(this.emailService).sendBlockedNotice(this.member.getFullName(), this.member.getEmail(),
                ReportReason.SPAM.getLabel(), false);
    }

    @Test
    void onlySomebodyWithThePasswordLearnsThatTheAccountIsBlocked() throws Exception {
        block(false, false);

        this.mockMvc.perform(forwardedAfter(signIn(PASSWORD))).andExpect(content().string(containsString(BLOCKED)));
        this.mockMvc.perform(forwardedAfter(signIn("wrong-password")))
                .andExpect(content().string(not(containsString(BLOCKED))))
                .andExpect(content().string(containsString("Incorrect email or password")));
        verify(this.emailService, never()).sendBlockedNotice(any(), any(), any(), anyBoolean());
    }

    @Test
    void aPasswordResetDoesNotUnblock() throws Exception {
        block(false, false);

        this.mockMvc.perform(post("/users/password/forgot").param("email", this.member.getEmail())
                .param("g-recaptcha-response", "person").with(csrf())
                .with(request -> {
                    request.setRemoteAddr("10." + UUID.randomUUID());
                    return request;
                }));
        final ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
        verify(this.emailService).sendPasswordResetLink(any(), eq(this.member.getEmail()), token.capture());
        this.mockMvc.perform(post("/users/password/reset").param("g-recaptcha-response", "person").param("token", token.getValue())
                        .param("password", "Another1!").param("confirmPassword", "Another1!").with(csrf()))
                .andExpect(redirectedUrl("/users/login?passwordReset=true"));

        signIn("Another1!").andExpect(forwardedUrl("/users/login-error"));
        assertTrue(reload().isBlocked());
    }

    @Test
    void postsStayVisibleUnlessTheAdminHidesThem() throws Exception {
        block(false, false);

        this.mockMvc.perform(get(url(this.story))).andExpect(status().isOk());
        this.mockMvc.perform(get("/")).andExpect(content().string(containsString(this.story.getTitle())));
        this.mockMvc.perform(get(url(this.otherStory))).andExpect(content().string(containsString(this.commentText)));
    }

    @Test
    void hiddenPostsAreGoneForReadersButNotForAdmins() throws Exception {
        this.mockMvc.perform(get("/media/articles/" + this.pictureId)).andExpect(status().isOk());

        block(true, false);

        for (String list : List.of("/", "/categories/all", "/categories/travel", url(this.otherStory))) {
            this.mockMvc.perform(get(list)).andExpect(status().isOk())
                    .andExpect(content().string(not(containsString(this.story.getTitle()))));
        }
        this.mockMvc.perform(get(url(this.otherStory))).andExpect(content().string(not(containsString(this.commentText))));
        this.mockMvc.perform(get(url(this.story))).andExpect(status().isNotFound());
        this.mockMvc.perform(get(url(this.story)).with(user(this.other.getEmail()).roles("USER")))
                .andExpect(status().isNotFound());
        this.mockMvc.perform(get("/report/story/" + this.story.getId())).andExpect(status().isNotFound());
        this.mockMvc.perform(get("/media/articles/" + this.pictureId)).andExpect(status().isNotFound());
        this.mockMvc.perform(get("/media/articles/" + this.pictureId + "/thumb")).andExpect(status().isNotFound());
        this.mockMvc.perform(get("/media/articles/" + this.pictureId + "/wide")).andExpect(status().isNotFound());

        this.mockMvc.perform(get(url(this.story)).with(admin())).andExpect(status().isOk())
                .andExpect(content().string(containsString("Only admins can see this story")))
                .andExpect(content().string(not(containsString("/report/story/"))));
        this.mockMvc.perform(get("/media/articles/" + this.pictureId).with(admin())).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"));
    }

    @Test
    void unblockingPutsEverythingBack() throws Exception {
        block(true, false);
        this.mockMvc.perform(get("/admin/users/all").with(admin()))
                .andExpect(content().string(containsString("Posts hidden")));

        this.mockMvc.perform(post(admin("unblock")).with(admin()).with(csrf())).andExpect(redirectedUrl("/admin/users/all"));

        assertNull(reload().getBlockedReason());
        signIn(PASSWORD).andExpect(redirectedUrl("/"));
        this.mockMvc.perform(get(url(this.story))).andExpect(status().isOk());
        verify(this.emailService).sendUnblockedNotice(this.member.getFullName(), this.member.getEmail());
    }

    @Test
    void adminsCannotBeBlockedAndMembersCannotBlock() throws Exception {
        this.mockMvc.perform(get(admin("block")).with(admin())).andExpect(status().isOk());
        this.mockMvc.perform(post(admin("block")).param("reason", "SPAM").param("hidePosts", "true")
                .with(user(this.other.getEmail()).roles("USER")).with(csrf())).andExpect(status().isForbidden());
        assertFalse(reload().isBlocked());

        this.member = saveUser("Second admin", UserRoleEnum.USER, UserRoleEnum.ADMIN);
        block(true, true).andExpect(status().isForbidden());
        assertFalse(reload().isBlocked());
    }

    @Test
    void theReportsPageLeadsToBlockingTheWriter() throws Exception {
        this.mockMvc.perform(post("/report/story/" + this.story.getId()).param("reason", "SPAM")
                .param("g-recaptcha-response", "person").with(csrf())
                .with(request -> {
                    request.setRemoteAddr("10." + UUID.randomUUID());
                    return request;
                }));
        this.mockMvc.perform(get("/admin/reports").with(admin()))
                .andExpect(content().string(containsString(admin("block"))));

        this.mockMvc.perform(post("/admin/reports/story/" + this.story.getId() + "/remove").param("reason", "SPAM")
                        .with(admin()).with(csrf()))
                .andExpect(flash().attribute("writerId", this.member.getId()));
    }

    private ResultActions block(boolean hidePosts, boolean tell) throws Exception {
        return this.mockMvc.perform(post(admin("block")).param("reason", "SPAM")
                .param("hidePosts", String.valueOf(hidePosts)).param("tellMember", String.valueOf(tell))
                .with(admin()).with(csrf()));
    }

    private ResultActions signIn(String password) throws Exception {
        return this.mockMvc.perform(post("/users/login").param("email", this.member.getEmail())
                .param("password", password).param("remember-me", "on").with(csrf()));
    }

    /** MockMvc doesn't follow the forward to the error page, so this repeats it with the reason Spring Security left. */
    private static org.springframework.test.web.servlet.RequestBuilder forwardedAfter(ResultActions signIn) {
        final Object reason = signIn.andReturn().getRequest()
                .getAttribute(org.springframework.security.web.WebAttributes.AUTHENTICATION_EXCEPTION);
        return post("/users/login-error")
                .requestAttr(org.springframework.security.web.WebAttributes.AUTHENTICATION_EXCEPTION, reason).with(csrf());
    }

    private String admin(String action) {
        return "/admin/users/" + this.member.getId() + "/" + action;
    }

    private static String url(Article article) {
        return "/articles/single-article/" + article.getId();
    }

    private static RequestPostProcessor admin() {
        return user("secret@test.bg").roles("ADMIN", "USER");
    }

    private User reload() {
        return this.userRepository.findById(this.member.getId()).orElseThrow();
    }

    // ---------- Their profile picture ----------

    @Test
    void theProfilePictureIsHiddenWithThePostsAndComesBack() throws Exception {
        final String picture = "/media/profiles/" + saveProfilePicture(this.member);
        this.mockMvc.perform(get(picture)).andExpect(status().isOk());

        // Their posts stay, so the picture next to them does too.
        block(false, false);
        this.mockMvc.perform(get(picture + "/small")).andExpect(status().isOk());

        block(true, false);
        this.mockMvc.perform(get(picture)).andExpect(status().isNotFound());
        this.mockMvc.perform(get(picture + "/small")).andExpect(status().isNotFound());
        this.mockMvc.perform(get(picture).with(admin())).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"));

        this.mockMvc.perform(post(admin("unblock")).with(admin()).with(csrf()));
        this.mockMvc.perform(get(picture)).andExpect(status().isOk());
    }

    @Test
    void thePictureOfAnUnconfirmedSignUpIsSeenOnlyByAdmins() throws Exception {
        final User newcomer = saveUser("Newcomer", UserRoleEnum.USER);
        newcomer.setEnabled(false);
        final String picture = "/media/profiles/" + saveProfilePicture(newcomer);

        this.mockMvc.perform(get(picture)).andExpect(status().isNotFound());
        this.mockMvc.perform(get(picture + "/small")).andExpect(status().isNotFound());
        this.mockMvc.perform(get(picture).with(admin())).andExpect(status().isOk());

        // Switched off later by an admin: their posts are still there, with the picture next to them.
        this.member.setEnabled(false);
        this.mockMvc.perform(get("/media/profiles/" + saveProfilePicture(this.member))).andExpect(status().isOk());
    }

    private Long saveProfilePicture(User user) {
        user.setProfilePicture(this.profilePictureService.prepareAndSave(new org.springframework.mock.web.MockMultipartFile(
                "profilePicture", "me.png", "image/png", com.yourssincerelyjapan.media.TestImages.png(300, 300, false)), this.profilePictureService::saveProfilePicture));
        return this.userRepository.save(user).getProfilePicture().getId();
    }

    private User saveUser(String name, UserRoleEnum... roles) {
        final String suffix = UUID.randomUUID().toString().substring(0, 8);
        final List<UserRole> userRoles = new ArrayList<>();
        for (UserRoleEnum role : roles) {
            userRoles.addAll(this.userRoleRepository.findByName(role));
        }
        return this.userRepository.save(User.builder()
                .fullName(name + " " + suffix).email("block-" + suffix + "@test.bg")
                .password(this.passwordEncoder.encode(PASSWORD)).createdOn(LocalDateTime.now()).enabled(true)
                .roles(userRoles).articles(new ArrayList<>()).comments(new ArrayList<>()).build());
    }

    private Article saveStory(User writer) {
        Category travel = this.categoryRepository.findByName(CategoryEnum.TRAVEL);
        if (travel == null) {
            travel = new Category();
            travel.setName(CategoryEnum.TRAVEL);
            travel = this.categoryRepository.save(travel);
        }
        final ArticlePicture picture = this.articlePictureRepository.save(ArticlePicture.builder()
                .name("photo.png").type("image/png").storedOnDisk(true).build());
        this.pictureFiles.store(com.yourssincerelyjapan.media.PictureKind.ARTICLE, picture.getId(),
                com.yourssincerelyjapan.media.TestImages.png(8, 8, true));
        return this.articleRepository.save(Article.builder()
                .title("Story " + UUID.randomUUID().toString().substring(0, 8))
                .content("Some article content that is long enough.").createdOn(LocalDateTime.now())
                .categories(new ArrayList<>(List.of(travel))).pictures(new ArrayList<>(List.of(picture)))
                .comments(new ArrayList<>()).user(writer).build());
    }
}

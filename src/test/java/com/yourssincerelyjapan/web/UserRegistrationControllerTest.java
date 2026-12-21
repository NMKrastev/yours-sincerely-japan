package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.media.TestImages;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.service.EmailService;
import com.yourssincerelyjapan.service.ReCaptchaService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.mockito.Mockito.times;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Signing up, through the real web layer, security and database; only reCAPTCHA and email are stand-ins. */
@SpringBootTest
@AutoConfigureMockMvc
class UserRegistrationControllerTest {

    private static final String PASSWORD = "Qwerty1@";

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;
    @Autowired private com.yourssincerelyjapan.repository.ProfilePictureRepository pictures;

    @MockitoBean private ReCaptchaService reCaptchaService;
    @MockitoBean private EmailService emailService;

    private static final MockMultipartFile NO_PHOTO =
            new MockMultipartFile("profilePicture", "", "application/octet-stream", new byte[0]);

    private ResultActions signUp(String name, String email, boolean human) throws Exception {
        return signUp(name, email, human, NO_PHOTO);
    }

    private ResultActions signUp(String name, String email, boolean human, MockMultipartFile photo) throws Exception {
        when(this.reCaptchaService.isHuman("token", ReCaptchaService.REGISTER_ACTION)).thenReturn(human);
        // Like a browser: the form is sent as multipart, with an empty photo field when no photo was chosen.
        return this.mockMvc.perform(multipart("/users/registration")
                .file(photo)
                .param("fullName", name)
                .param("email", email)
                .param("password", PASSWORD)
                .param("confirmPassword", PASSWORD)
                .param("g-recaptcha-response", "token")
                .with(request -> {
                    // Each test signs up from its own address, so one test's sign-ups don't count toward another's limit.
                    request.setRemoteAddr("10.88.0." + (email.hashCode() & 0xff));
                    return request;
                })
                .with(csrf()));
    }

    private static String newEmail() {
        return "sign-up-" + UUID.randomUUID() + "@test.bg";
    }

    @Test
    void theSignUpPageOpens() throws Exception {
        this.mockMvc.perform(get("/users/registration")).andExpect(status().isOk());
    }

    @Test
    void aPersonWhoSignsUpGetsAnUnconfirmedAccountAndTheConfirmationEmail() throws Exception {
        final String email = newEmail();

        signUp("Yuki", email, true).andExpect(redirectedUrl("/users/login?isRegistered=true"));

        final User user = this.userRepository.findByEmail(email).orElseThrow();
        assertThat(user.getFullName()).isEqualTo("Yuki");
        assertThat(user.isEnabled()).isFalse();
        assertThat(user.getPassword()).isNotEqualTo(PASSWORD);
        verify(this.emailService).sendHtmlVerificationEmail(eq("Yuki"), eq(email), anyString());
    }

    @Test
    void aSpaceAfterTheEmailAddressIsDropped() throws Exception {
        final String email = newEmail();

        signUp("Yuki", email + " ", true).andExpect(redirectedUrl("/users/login?isRegistered=true"));
        assertThat(this.userRepository.findByEmail(email)).isPresent();

        final String wide = newEmail();
        signUp("Yuki", wide + "\u3000", true).andExpect(redirectedUrl("/users/login?isRegistered=true"));
        assertThat(this.userRepository.findByEmail(wide)).isPresent();
    }

    @Test
    void anAddressThatHasAnAccountGetsTheSameAnswerAndOnlyItsOwnerHearsOfIt() throws Exception {
        final String email = newEmail();
        signUp("Yuki", email, true);
        final long before = this.userRepository.count();

        for (int i = 0; i < 5; i++) {
            signUp("Stranger", email.toUpperCase(), true).andExpect(redirectedUrl("/users/login?isRegistered=true"));
        }

        assertThat(this.userRepository.count()).isEqualTo(before);
        assertThat(this.userRepository.findByEmail(email).orElseThrow().getFullName()).isEqualTo("Yuki");
        verify(this.emailService, times(1)).sendHtmlVerificationEmail(anyString(), anyString(), anyString());
        // At most three a day, so nobody can fill an inbox with them.
        verify(this.emailService, times(3)).sendAccountExistsNotice("Yuki", email);
    }

    /** Signs in and returns the page they see, without the parts that differ every time. */
    private String signInPage(String email, String ip) throws Exception {
        final org.springframework.test.web.servlet.MvcResult signIn = this.mockMvc.perform(post("/users/login")
                .param("email", email).param("password", PASSWORD).with(csrf())
                .with(request -> {
                    request.setRemoteAddr(ip);
                    return request;
                })).andExpect(forwardedUrl("/users/login-error")).andReturn();
        // MockMvc doesn't follow the forward, so this repeats it with what the sign-in left for the page.
        final var page = post("/users/login-error").param("email", "same").with(csrf());
        for (String name : new String[]{org.springframework.security.web.WebAttributes.AUTHENTICATION_EXCEPTION,
                com.yourssincerelyjapan.security.SignInLimitFilter.TOO_MANY_ATTEMPTS}) {
            final Object value = signIn.getRequest().getAttribute(name);
            if (value != null) {
                page.requestAttr(name, value);
            }
        }
        return this.mockMvc.perform(page).andReturn().getResponse().getContentAsString()
                .replaceAll("(name=\"_csrf\"[^>]*value|name=\"_csrf\"[^>]*content)=\"[^\"]*\"", "");
    }

    @Test
    void signingInAfterSigningUpDoesNotTellWhetherTheAddressHadAnAccount() throws Exception {
        final String taken = newEmail();
        this.userRepository.save(User.builder().email(taken).fullName("Yuki").password(this.passwordEncoder.encode("Other123!"))
                .enabled(true).createdOn(java.time.LocalDateTime.now()).build());
        final String free = newEmail();
        signUp("Stranger", taken, true).andExpect(redirectedUrl("/users/login?isRegistered=true"));
        signUp("Stranger", free, true).andExpect(redirectedUrl("/users/login?isRegistered=true"));

        // The sixth time there is a pause: at the same try for both.
        for (int i = 1; i <= 6; i++) {
            final String page = signInPage(taken, "10.89.1.1");
            assertThat(signInPage(free, "10.89.1.2")).isEqualTo(page);
            assertThat(page).contains(i < 6 ? "Incorrect email or password" : "Too many sign-in attempts");
        }
    }

    @Test
    void aFileThatIsNoPictureIsRefusedInTheSameWayWithOrWithoutAnAccount() throws Exception {
        final String email = newEmail();
        signUp("Yuki", email, true);
        final MockMultipartFile noPicture = new MockMultipartFile("profilePicture", "a.jpg", "image/jpeg", new byte[]{1, 2, 3});

        for (String address : new String[]{email, newEmail()}) {
            signUp("Stranger", address, true, noPicture).andExpect(status().isOk())
                    .andExpect(model().attributeExists("pictureProblem"));
        }
        verify(this.emailService, never()).sendAccountExistsNotice(anyString(), anyString());
    }

    @Test
    void aPhotoSentForAnAddressWithAnAccountIsNotKept() throws Exception {
        final String email = newEmail();
        signUp("Yuki", email, true);
        final long before = this.pictures.count();

        signUp("Stranger", email, true, new MockMultipartFile("profilePicture", "a.jpg", "image/jpeg",
                TestImages.jpeg(30, 20))).andExpect(redirectedUrl("/users/login?isRegistered=true"));

        assertThat(this.pictures.count()).isEqualTo(before);
    }

    @Test
    void whenTheCheckFailsTheFormSaysWhyAndNothingIsSaved() throws Exception {
        final String email = newEmail();

        signUp("Maybe a person", email, false).andExpect(status().isOk())
                .andExpect(content().string(containsString("check that you are a person")))
                .andExpect(content().string(containsString("value=\"Maybe a person\"")))
                .andExpect(content().string(containsString("value=\"" + email + "\"")))
                // The password is never sent back.
                .andExpect(content().string(not(containsString(PASSWORD))));

        assertThat(this.userRepository.findByEmail(email)).isEmpty();
        verify(this.emailService, never()).sendHtmlVerificationEmail(anyString(), anyString(), anyString());
    }

    @Test
    void withoutGooglesScriptTheFormSaysWhyToo() throws Exception {
        final String email = newEmail();

        this.mockMvc.perform(multipart("/users/registration").file(NO_PHOTO).param("fullName", "Yuki")
                        .param("email", email).param("password", PASSWORD).param("confirmPassword", PASSWORD).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("check that you are a person")));

        assertThat(this.userRepository.findByEmail(email)).isEmpty();
        verify(this.reCaptchaService, never()).isHuman(anyString(), anyString());
    }

    @Test
    void aNameWithALinkIsRefusedAndNoEmailIsSent() throws Exception {
        final String email = newEmail();

        signUp("win bit.ly/x", email, true).andExpect(status().isOk())
                .andExpect(content().string(containsString("write your name without a web address")));

        assertThat(this.userRepository.findByEmail(email)).isEmpty();
        verify(this.emailService, never()).sendHtmlVerificationEmail(anyString(), anyString(), anyString());
    }

    @Test
    void aRefusedFormLeavesNothingInTheSession() throws Exception {
        final var answer = signUp("x".repeat(5000), "not an email", true).andExpect(status().isOk())
                .andExpect(content().string(containsString("is-invalid"))).andReturn();

        assertThat(answer.getFlashMap().isEmpty()).isTrue();
    }

    @Test
    void aMadeUpConfirmationLinkIsRefused() throws Exception {
        this.mockMvc.perform(get("/users/account-verification").param("token", UUID.randomUUID().toString()))
                .andExpect(redirectedUrl("/users/login?isInvalidToken=true"));
    }
}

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

import static org.mockito.Mockito.times;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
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

    @Test
    void aFileThatIsNoPictureIsRefusedInTheSameWayWithOrWithoutAnAccount() throws Exception {
        final String email = newEmail();
        signUp("Yuki", email, true);
        final MockMultipartFile noPicture = new MockMultipartFile("profilePicture", "a.jpg", "image/jpeg", new byte[]{1, 2, 3});

        for (String address : new String[]{email, newEmail()}) {
            signUp("Stranger", address, true, noPicture).andExpect(redirectedUrl("/users/registration"))
                    .andExpect(flash().attributeExists("pictureProblem"));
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
    void aBotIsSentAwayAndNothingIsSaved() throws Exception {
        final String email = newEmail();

        signUp("Bot", email, false).andExpect(redirectedUrl("/"));

        assertThat(this.userRepository.findByEmail(email)).isEmpty();
        verify(this.emailService, never()).sendHtmlVerificationEmail(anyString(), anyString(), anyString());
    }

    @Test
    void aMadeUpConfirmationLinkIsRefused() throws Exception {
        this.mockMvc.perform(get("/users/account-verification").param("token", UUID.randomUUID().toString()))
                .andExpect(redirectedUrl("/users/login?isInvalidToken=true"));
    }
}

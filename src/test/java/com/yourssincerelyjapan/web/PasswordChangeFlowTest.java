package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.repository.UserRoleRepository;
import com.yourssincerelyjapan.service.EmailService;
import com.yourssincerelyjapan.service.ReCaptchaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.ParameterizedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

/**
 * Changing the password from My profile, through the real web layer, security and database.
 */
@SpringBootTest
@AutoConfigureMockMvc
class PasswordChangeFlowTest {

    private static final String PASSWORD = "Current1!";
    private static final String NEW_PASSWORD = "Fresh123#";

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private SessionRegistry sessionRegistry;

    @MockitoBean private EmailService emailService;
    @MockitoBean private ReCaptchaService reCaptchaService;

    private User owner;

    @BeforeEach
    void setUp() {
        when(this.reCaptchaService.isHuman("person", ReCaptchaService.PASSWORD_CHANGE_ACTION)).thenReturn(true);
        this.owner = this.userRepository.save(User.builder()
                .email("pw-" + UUID.randomUUID() + "@test.bg")
                .fullName("Password User")
                .password(this.passwordEncoder.encode(PASSWORD))
                .enabled(true)
                .createdOn(LocalDateTime.now())
                .roles(new ArrayList<>(this.userRoleRepository.findByName(UserRoleEnum.USER)))
                .build());
    }

    private void change(String current, String password, String confirm, String expected) throws Exception {
        this.mockMvc.perform(patch("/users/profile/password").param("g-recaptcha-response", "person")
                        .param("currentPassword", current)
                        .param("password", password)
                        .param("confirmPassword", confirm)
                        .with(user(this.owner.getEmail()).roles("USER"))
                        .with(csrf()))
                .andExpect(redirectedUrl("/users/profile"))
                .andExpect(flash().attribute("passwordChangeStatus", expected));
    }

    private boolean passwordIs(String password) {
        return this.passwordEncoder.matches(password,
                this.userRepository.findById(this.owner.getId()).orElseThrow().getPassword());
    }

    @Test
    void wrongCurrentPasswordChangesNothing() throws Exception {
        change("Wrong123!", NEW_PASSWORD, NEW_PASSWORD, "WRONG_PASSWORD");
        assertThat(passwordIs(PASSWORD)).isTrue();
        verify(this.emailService, never()).sendPasswordChangedNotice(anyString(), anyString());
    }

    @Test
    void missingCurrentPasswordChangesNothing() throws Exception {
        this.mockMvc.perform(patch("/users/profile/password").param("g-recaptcha-response", "person")
                        .param("password", NEW_PASSWORD)
                        .param("confirmPassword", NEW_PASSWORD)
                        .with(user(this.owner.getEmail()).roles("USER"))
                        .with(csrf()))
                .andExpect(flash().attribute("passwordChangeStatus", "WRONG_PASSWORD"));
        assertThat(passwordIs(PASSWORD)).isTrue();
    }

    @Test
    void mismatchedWeakAndUnchangedPasswordsAreRefused() throws Exception {
        change(PASSWORD, NEW_PASSWORD, "Other123#", "MISMATCH");
        change(PASSWORD, "short1!", "short1!", "TOO_WEAK");
        change(PASSWORD, "nouppercase1!", "nouppercase1!", "TOO_WEAK");
        change(PASSWORD, "NoNumberInHere", "NoNumberInHere", "TOO_WEAK");
        final String tooLong = "Aa1" + "x".repeat(62);
        change(PASSWORD, tooLong, tooLong, "TOO_WEAK");
        change(PASSWORD, PASSWORD, PASSWORD, "SAME_AS_CURRENT");
        assertThat(passwordIs(PASSWORD)).isTrue();
    }

    @Test
    void correctChangeUpdatesThePasswordAndSendsANotice() throws Exception {
        change(PASSWORD, NEW_PASSWORD, NEW_PASSWORD, "CHANGED");

        assertThat(passwordIs(NEW_PASSWORD)).isTrue();
        verify(this.emailService).sendPasswordChangedNotice("Password User", this.owner.getEmail());

        this.mockMvc.perform(formLogin("/users/login").userParameter("email").user(this.owner.getEmail()).password(NEW_PASSWORD))
                .andExpect(redirectedUrl("/"));
        this.mockMvc.perform(formLogin("/users/login").userParameter("email").user(this.owner.getEmail()).password(PASSWORD))
                .andExpect(forwardedUrl("/users/login-error"));
    }

    /** An iPhone's, a browser's and the longest one allowed: without a sign, or with one the old rules didn't know. */
    @ParameterizedTest
    @ValueSource(strings = {"hukgeq-7dyqbo-Zivtuh", "gT5kPq9ZrW2mXa7", "aA1bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"})
    void passwordsSuggestedByPhonesAndBrowsersAreAccepted(String suggested) throws Exception {
        change(PASSWORD, suggested, suggested, "CHANGED");

        this.mockMvc.perform(formLogin("/users/login").userParameter("email").user(this.owner.getEmail()).password(suggested))
                .andExpect(redirectedUrl("/"));
    }

    @Test
    void aProgramCannotChangeThePassword() throws Exception {
        for (String answer : new String[]{"program", ""}) {
            this.mockMvc.perform(patch("/users/profile/password").param("g-recaptcha-response", answer)
                            .param("currentPassword", PASSWORD).param("password", NEW_PASSWORD)
                            .param("confirmPassword", NEW_PASSWORD)
                            .with(user(this.owner.getEmail()).roles("USER")).with(csrf()))
                    .andExpect(flash().attribute("passwordChangeStatus", "NOT_CHECKED"));
        }
        assertThat(passwordIs(PASSWORD)).isTrue();
        org.mockito.Mockito.verifyNoInteractions(this.emailService);
        this.mockMvc.perform(get("/users/profile").flashAttr("passwordChangeStatus", "NOT_CHECKED")
                        .with(user(this.owner.getEmail()).roles("USER")))
                .andExpect(result -> assertThat(result.getResponse().getContentAsString())
                        .contains("so your password was not changed. Please try"));
    }

    @Test
    void changingToAndFroStopsAfterFiveTimesADay() throws Exception {
        for (int i = 0; i < 5; i++) {
            change(i % 2 == 0 ? PASSWORD : NEW_PASSWORD, i % 2 == 0 ? NEW_PASSWORD : PASSWORD,
                    i % 2 == 0 ? NEW_PASSWORD : PASSWORD, "CHANGED");
        }
        change(NEW_PASSWORD, PASSWORD, PASSWORD, "TOO_MANY_CHANGES");

        assertThat(passwordIs(NEW_PASSWORD)).isTrue();
        verify(this.emailService, org.mockito.Mockito.times(5)).sendPasswordChangedNotice(anyString(), anyString());
        this.mockMvc.perform(get("/users/profile").flashAttr("passwordChangeStatus", "TOO_MANY_CHANGES")
                        .with(user(this.owner.getEmail()).roles("USER")))
                .andExpect(result -> assertThat(result.getResponse().getContentAsString()).contains("five times today"));
    }

    @Test
    void otherDevicesAreSignedOutButThisOneStays() throws Exception {
        // Two real sign-ins, as from a laptop and a phone.
        MockHttpSession laptop = (MockHttpSession) this.mockMvc.perform(formLogin("/users/login").userParameter("email")
                .user(this.owner.getEmail()).password(PASSWORD)).andReturn().getRequest().getSession(false);
        MockHttpSession phone = (MockHttpSession) this.mockMvc.perform(formLogin("/users/login").userParameter("email")
                .user(this.owner.getEmail()).password(PASSWORD)).andReturn().getRequest().getSession(false);

        this.mockMvc.perform(patch("/users/profile/password").param("g-recaptcha-response", "person")
                        .session(laptop)
                        .param("currentPassword", PASSWORD)
                        .param("password", NEW_PASSWORD)
                        .param("confirmPassword", NEW_PASSWORD)
                        .with(csrf()))
                .andExpect(flash().attribute("passwordChangeStatus", "CHANGED"));

        assertThat(this.sessionRegistry.getSessionInformation(laptop.getId()).isExpired()).isFalse();
        assertThat(this.sessionRegistry.getSessionInformation(phone.getId()).isExpired()).isTrue();
    }

    @Test
    void profilePageShowsTheOutcome() throws Exception {
        String page = this.mockMvc.perform(get("/users/profile")
                        .flashAttr("passwordChangeStatus", "WRONG_PASSWORD")
                        .with(user(this.owner.getEmail()).roles("USER")))
                .andReturn().getResponse().getContentAsString();
        assertThat(page).contains("Your current password was not correct")
                .contains("name=\"currentPassword\"");
    }
}

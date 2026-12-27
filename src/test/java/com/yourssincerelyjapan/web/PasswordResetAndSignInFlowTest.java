package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.repository.RememberMeTokenRepository;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.repository.UserRoleRepository;
import com.yourssincerelyjapan.security.SignInLimitFilter;
import com.yourssincerelyjapan.service.EmailService;
import com.yourssincerelyjapan.service.ReCaptchaService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.net.URI;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Forgot password, "Keep me signed in" and the sign-in limits, through the real web layer, security and database.
 */
@SpringBootTest
@AutoConfigureMockMvc
class PasswordResetAndSignInFlowTest {

    private static final String PASSWORD = "Current1!";
    private static final String NEW_PASSWORD = "Fresh123#";
    /** Each test signs in from its own address, so the per-IP limits of one test don't affect another. */
    private static final AtomicInteger NEXT_IP = new AtomicInteger(1);

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private RememberMeTokenRepository rememberMeTokens;

    @MockitoBean private EmailService emailService;
    @MockitoBean private ReCaptchaService reCaptchaService;

    private User owner;
    private String ip;

    @BeforeEach
    void setUp() {
        when(this.reCaptchaService.isHuman("person", ReCaptchaService.PASSWORD_RESET_ACTION)).thenReturn(true);
        when(this.reCaptchaService.isHuman("person", ReCaptchaService.PASSWORD_CHANGE_ACTION)).thenReturn(true);
        when(this.reCaptchaService.isHuman("person", ReCaptchaService.FORGOT_PASSWORD_ACTION)).thenReturn(true);
        this.ip = "10.77.0." + NEXT_IP.getAndIncrement();
        this.owner = this.userRepository.save(User.builder()
                .email("reset-" + UUID.randomUUID() + "@test.bg")
                .fullName("Reset User")
                .password(this.passwordEncoder.encode(PASSWORD))
                .enabled(true)
                .createdOn(LocalDateTime.now())
                .roles(new ArrayList<>(this.userRoleRepository.findByName(UserRoleEnum.USER)))
                .build());
    }

    private RequestPostProcessor fromIp() {
        return request -> {
            request.setRemoteAddr(this.ip);
            return request;
        };
    }

    private void askForLink(String email, String expectedRedirect) throws Exception {
        this.mockMvc.perform(post("/users/password/forgot").param("email", email)
                        .param("g-recaptcha-response", "person").with(csrf()).with(fromIp()))
                .andExpect(redirectedUrl(expectedRedirect));
    }

    /** Asks for a link and returns the secret from the email that would have been sent. */
    private String emailedToken() throws Exception {
        askForLink(this.owner.getEmail(), "/users/password/forgot?sent=true");
        ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
        verify(this.emailService).sendPasswordResetLink(eq("Reset User"), eq(this.owner.getEmail()), token.capture());
        return token.getValue();
    }

    private MvcResult signIn(String email, String password, boolean rememberMe) throws Exception {
        var request = post("/users/login").param("email", email).param("password", password).with(csrf()).with(fromIp());
        if (rememberMe) {
            request.param("remember-me", "on");
        }
        return this.mockMvc.perform(request).andReturn();
    }

    private User reload() {
        return this.userRepository.findById(this.owner.getId()).orElseThrow();
    }

    // ---------- Forgot password ----------

    /** The same answer for every address, so a program doesn't learn who has an account. */
    @Test
    void aProgramGetsNoLinkSentAndLearnsNothing() throws Exception {
        for (String email : new String[]{this.owner.getEmail(), "nobody@test.bg"}) {
            for (String answer : new String[]{"program", ""}) {
                this.mockMvc.perform(post("/users/password/forgot").param("email", email)
                                .param("g-recaptcha-response", answer).with(csrf()).with(fromIp()))
                        .andExpect(status().isOk())
                        .andExpect(content().string(containsString("no link was sent")))
                        .andExpect(content().string(containsString("value=\"" + email + "\"")));
            }
        }
        org.mockito.Mockito.verifyNoInteractions(this.emailService);
    }

    /** The link still works afterwards, and its secret leaves the address before Google's script loads. */
    @Test
    void aProgramCannotUseTheLink() throws Exception {
        final String token = emailedToken();
        for (String answer : new String[]{"program", ""}) {
            this.mockMvc.perform(post("/users/password/reset").param("token", token).param("g-recaptcha-response", answer)
                            .param("password", NEW_PASSWORD).param("confirmPassword", NEW_PASSWORD).with(csrf()))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("so your password was not changed")))
                    .andExpect(content().string(containsString("value=\"" + token + "\"")));
        }
        assertThat(this.passwordEncoder.matches(PASSWORD, reload().getPassword())).isTrue();

        // A link that no longer works is refused at once, also without an answer from Google.
        this.mockMvc.perform(post("/users/password/reset").param("token", "made-up").with(csrf()))
                .andExpect(redirectedUrl("/users/password/forgot?linkInvalid=true"));
        this.mockMvc.perform(get("/users/password/forgot").param("openAgain", "true"))
                .andExpect(content().string(containsString("open the link in our email once more")));

        final String page = this.mockMvc.perform(get("/users/password/reset").param("token", token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(page).contains("data-action=\"" + ReCaptchaService.PASSWORD_RESET_ACTION + "\"")
                .contains("protected by reCAPTCHA").contains("data-send-once").contains("/js/checkedForm");
        assertThat(page.indexOf("/js/hideLinkSecret")).isPositive()
                .isLessThan(page.indexOf("https://www.google.com/recaptcha/api.js"));
    }

    @Test
    void forgotPasswordPageIsPublicAndLinkedFromSignIn() throws Exception {
        this.mockMvc.perform(get("/users/login"))
                .andExpect(content().string(containsString("/users/password/forgot")))
                .andExpect(content().string(containsString("Keep me signed in")));
        this.mockMvc.perform(get("/users/password/forgot"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Send me a link")));
    }

    @Test
    void theLinkLetsTheOwnerChooseANewPasswordOnce() throws Exception {
        final String token = emailedToken();

        assertThat(reload().getPasswordResetTokenHash()).isNotNull().isNotEqualTo(token);

        this.mockMvc.perform(get("/users/password/reset").param("token", token))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Choose a new password")));

        this.mockMvc.perform(post("/users/password/reset").param("g-recaptcha-response", "person").with(csrf())
                        .param("token", token).param("password", NEW_PASSWORD).param("confirmPassword", NEW_PASSWORD))
                .andExpect(redirectedUrl("/users/login?passwordReset=true"));

        final User after = reload();
        assertThat(this.passwordEncoder.matches(NEW_PASSWORD, after.getPassword())).isTrue();
        assertThat(after.getPasswordResetTokenHash()).isNull();
        verify(this.emailService).sendPasswordChangedNotice("Reset User", this.owner.getEmail());

        // The new password works, the old one doesn't.
        assertThat(signIn(this.owner.getEmail(), NEW_PASSWORD, false).getResponse().getRedirectedUrl()).isEqualTo("/");
        assertThat(signIn(this.owner.getEmail(), PASSWORD, false).getResponse().getForwardedUrl()).isEqualTo("/users/login-error");

        // The link works only once.
        this.mockMvc.perform(get("/users/password/reset").param("token", token))
                .andExpect(redirectedUrl("/users/password/forgot?linkInvalid=true"));
    }

    @Test
    void mismatchedOrWeakPasswordsKeepTheFormAndTheLink() throws Exception {
        final String token = emailedToken();

        this.mockMvc.perform(post("/users/password/reset").param("g-recaptcha-response", "person").with(csrf())
                        .param("token", token).param("password", NEW_PASSWORD).param("confirmPassword", "Other123#"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("The two passwords don't match")));

        this.mockMvc.perform(post("/users/password/reset").param("g-recaptcha-response", "person").with(csrf())
                        .param("token", token).param("password", "weak").param("confirmPassword", "weak"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("follow the rules below")));

        assertThat(this.passwordEncoder.matches(PASSWORD, reload().getPassword())).isTrue();
        assertThat(reload().getPasswordResetTokenHash()).isNotNull();
    }

    @Test
    void linksExpireAfterAnHour() throws Exception {
        final String token = emailedToken();
        final User user = reload();
        user.setPasswordResetRequestedOn(LocalDateTime.now().minusMinutes(61));
        this.userRepository.save(user);

        this.mockMvc.perform(get("/users/password/reset").param("token", token))
                .andExpect(redirectedUrl("/users/password/forgot?linkInvalid=true"));
        this.mockMvc.perform(post("/users/password/reset").param("g-recaptcha-response", "person").with(csrf())
                        .param("token", token).param("password", NEW_PASSWORD).param("confirmPassword", NEW_PASSWORD))
                .andExpect(redirectedUrl("/users/password/forgot?linkInvalid=true"));
        assertThat(this.passwordEncoder.matches(PASSWORD, reload().getPassword())).isTrue();
    }

    @Test
    void madeUpLinksAreRejected() throws Exception {
        this.mockMvc.perform(get("/users/password/reset").param("token", "made-up"))
                .andExpect(redirectedUrl("/users/password/forgot?linkInvalid=true"));
        this.mockMvc.perform(get("/users/password/reset"))
                .andExpect(redirectedUrl("/users/password/forgot?openAgain=true"));
    }

    @Test
    void unknownAddressesGetTheSameAnswerAndNoEmail() throws Exception {
        askForLink("nobody-" + UUID.randomUUID() + "@test.bg", "/users/password/forgot?sent=true");
        verify(this.emailService, never()).sendPasswordResetLink(anyString(), anyString(), anyString());
    }

    @Test
    void oneAddressGetsAtMostThreeEmailsAnHourWithoutSayingSo() throws Exception {
        for (int i = 0; i < 5; i++) {
            askForLink(this.owner.getEmail(), "/users/password/forgot?sent=true");
        }
        verify(this.emailService, times(3)).sendPasswordResetLink(anyString(), eq(this.owner.getEmail()), anyString());
    }

    @Test
    void oneConnectionCanAskTenTimesAnHour() throws Exception {
        for (int i = 0; i < 10; i++) {
            askForLink("someone-" + i + "-" + UUID.randomUUID() + "@test.bg", "/users/password/forgot?sent=true");
        }
        askForLink(this.owner.getEmail(), "/users/password/forgot?tooMany=true");
        verify(this.emailService, never()).sendPasswordResetLink(anyString(), anyString(), anyString());
    }

    @Test
    void resettingSignsOutRememberedBrowsers() throws Exception {
        signIn(this.owner.getEmail(), PASSWORD, true);
        assertThat(this.rememberMeTokens.countByUsernameIgnoreCase(this.owner.getEmail())).isEqualTo(1);

        final String token = emailedToken();
        this.mockMvc.perform(post("/users/password/reset").param("g-recaptcha-response", "person").with(csrf())
                .param("token", token).param("password", NEW_PASSWORD).param("confirmPassword", NEW_PASSWORD));

        assertThat(this.rememberMeTokens.countByUsernameIgnoreCase(this.owner.getEmail())).isZero();
    }

    @Test
    void resettingAlsoConfirmsAnUnconfirmedAccount() throws Exception {
        final User user = reload();
        user.setEnabled(false);
        this.userRepository.save(user);

        final String token = emailedToken();
        this.mockMvc.perform(post("/users/password/reset").param("g-recaptcha-response", "person").with(csrf())
                .param("token", token).param("password", NEW_PASSWORD).param("confirmPassword", NEW_PASSWORD));

        assertThat(reload().isEnabled()).isTrue();
    }

    @Test
    void anUnconfirmedMemberIsRemindedToConfirm() throws Exception {
        final User user = reload();
        user.setEnabled(false);
        this.userRepository.save(user);

        final MvcResult signIn = signIn(this.owner.getEmail(), PASSWORD, false);
        assertThat(signIn.getResponse().getForwardedUrl()).isEqualTo("/users/login-error");

        this.mockMvc.perform(forwardedAfter(signIn))
                .andExpect(content().string(containsString("you haven't confirmed your email address yet")));
    }

    @Test
    void anUnconfirmedMemberWithAWrongPasswordGetsTheSameAnswer() throws Exception {
        final User user = reload();
        user.setEnabled(false);
        this.userRepository.save(user);

        final MvcResult signIn = signIn(this.owner.getEmail(), "Wrong-password-1", false);
        assertThat(signIn.getResponse().getForwardedUrl()).isEqualTo("/users/login-error");

        this.mockMvc.perform(forwardedAfter(signIn))
                .andExpect(content().string(containsString("Incorrect email or password")));
    }

    /** MockMvc doesn't follow the forward to the error page, so this repeats it with the reason Spring Security left. */
    private static org.springframework.test.web.servlet.RequestBuilder forwardedAfter(MvcResult signIn) {
        final Object reason = signIn.getRequest().getAttribute(org.springframework.security.web.WebAttributes.AUTHENTICATION_EXCEPTION);
        return post("/users/login-error")
                .requestAttr(org.springframework.security.web.WebAttributes.AUTHENTICATION_EXCEPTION, reason).with(csrf());
    }

    // ---------- Keep me signed in ----------

    @Test
    void keepMeSignedInSetsALongLivedCookie() throws Exception {
        final MvcResult result = signIn(this.owner.getEmail(), PASSWORD, true);

        final Cookie cookie = result.getResponse().getCookie("remember-me");
        assertThat(cookie).isNotNull();
        assertThat(cookie.getMaxAge()).isEqualTo(30 * 24 * 60 * 60);
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(this.rememberMeTokens.countByUsernameIgnoreCase(this.owner.getEmail())).isEqualTo(1);

        // A new visit with only that cookie is signed in.
        this.mockMvc.perform(get("/users/profile").cookie(cookie))
                .andExpect(status().isOk());
    }

    /** A page and its pictures are asked for together, so several requests bring the same cookie. */
    @Test
    void severalRequestsWithTheSameCookieAreAllSignedInAndNoBrowserIsForgotten() throws Exception {
        final Cookie phone = signIn(this.owner.getEmail(), PASSWORD, true).getResponse().getCookie("remember-me");
        final Cookie laptop = signIn(this.owner.getEmail(), PASSWORD, true).getResponse().getCookie("remember-me");

        final var together = java.util.concurrent.Executors.newFixedThreadPool(6);
        final java.util.Set<String> renewed = new java.util.HashSet<>();
        try {
            final var answers = new ArrayList<java.util.concurrent.Future<MvcResult>>();
            for (int i = 0; i < 6; i++) {
                answers.add(together.submit(() -> this.mockMvc.perform(get("/users/profile").cookie(phone)).andReturn()));
            }
            for (var answer : answers) {
                final var response = answer.get(30, java.util.concurrent.TimeUnit.SECONDS).getResponse();
                assertThat(response.getStatus()).isEqualTo(200);
                renewed.add(response.getCookie("remember-me").getValue());
            }
        } finally {
            together.shutdownNow();
        }

        // All got the same new cookie, whichever answer the browser reads last.
        assertThat(renewed).hasSize(1).doesNotContain(phone.getValue());
        this.mockMvc.perform(get("/users/profile").cookie(new Cookie("remember-me", renewed.iterator().next())))
                .andExpect(status().isOk());
        this.mockMvc.perform(get("/users/profile").cookie(laptop)).andExpect(status().isOk());
        assertThat(this.rememberMeTokens.countByUsernameIgnoreCase(this.owner.getEmail())).isEqualTo(2);
    }

    // ---------- Writing for a long time ----------

    @Test
    void aVisitorWithoutASessionGetsAFreshSecurityCodeThatIsNotKept() throws Exception {
        this.mockMvc.perform(get("/session/keep"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Cache-Control", containsString("no-store")))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.signedIn").value(false))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.token").isNotEmpty());
    }

    @Test
    void afterTheSessionRanOutTheFreshCodeLetsARememberedMemberSendTheForm() throws Exception {
        final Cookie cookie = signIn(this.owner.getEmail(), PASSWORD, true).getResponse().getCookie("remember-me");

        // The old session is gone (30 minutes passed); the page asks for a fresh code with only the cookie.
        final MvcResult fresh = this.mockMvc.perform(get("/session/keep").cookie(cookie))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.signedIn").value(true))
                .andReturn();
        final String token = com.jayway.jsonpath.JsonPath.read(fresh.getResponse().getContentAsString(), "$.token");
        final org.springframework.mock.web.MockHttpSession session =
                (org.springframework.mock.web.MockHttpSession) fresh.getRequest().getSession(false);
        assertThat(session).isNotNull();

        // A form sent with an out-of-date code is refused, as before...
        this.mockMvc.perform(post("/users/logout").session(session).param("_csrf", "out-of-date"))
                .andExpect(status().isForbidden());
        // ...and with the fresh one it goes through.
        this.mockMvc.perform(post("/users/logout").session(session).param("_csrf", token))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void everyPageLoadsTheScriptThatKeepsLongWritingSafe() throws Exception {
        this.mockMvc.perform(get("/"))
                .andExpect(content().string(containsString("/js/keepWriting")));
    }

    @Test
    void withoutTheBoxTickedNothingIsRemembered() throws Exception {
        final MvcResult result = signIn(this.owner.getEmail(), PASSWORD, false);

        assertThat(result.getResponse().getCookie("remember-me")).isNull();
        assertThat(this.rememberMeTokens.countByUsernameIgnoreCase(this.owner.getEmail())).isZero();
    }

    @Test
    void changingThePasswordForgetsRememberedBrowsers() throws Exception {
        final Cookie cookie = signIn(this.owner.getEmail(), PASSWORD, true).getResponse().getCookie("remember-me");

        this.mockMvc.perform(patch("/users/profile/password").param("g-recaptcha-response", "person")
                .param("currentPassword", PASSWORD).param("password", NEW_PASSWORD).param("confirmPassword", NEW_PASSWORD)
                .with(user(this.owner.getEmail()).roles("USER")).with(csrf()));

        assertThat(this.rememberMeTokens.countByUsernameIgnoreCase(this.owner.getEmail())).isZero();
        this.mockMvc.perform(get("/users/profile").cookie(cookie))
                .andExpect(redirectedUrl("/users/login"));
    }

    @Test
    void signingOutForgetsThisBrowser() throws Exception {
        final MvcResult result = signIn(this.owner.getEmail(), PASSWORD, true);

        this.mockMvc.perform(post("/users/logout").with(csrf())
                        .cookie(result.getResponse().getCookie("remember-me"))
                        .session((org.springframework.mock.web.MockHttpSession) result.getRequest().getSession()))
                .andExpect(cookie().maxAge("remember-me", 0));

        assertThat(this.rememberMeTokens.countByUsernameIgnoreCase(this.owner.getEmail())).isZero();
    }

    // ---------- Sign-in limits ----------

    @Test
    void fiveWrongPasswordsPauseSignInForThatEmail() throws Exception {
        for (int i = 0; i < 5; i++) {
            this.mockMvc.perform(post("/users/login").param("email", this.owner.getEmail()).param("password", "Wrong123!")
                            .with(csrf()).with(fromIp()))
                    .andExpect(forwardedUrl("/users/login-error"))
                    .andExpect(request().attribute(SignInLimitFilter.TOO_MANY_ATTEMPTS, nullValue()));
        }

        // Even the right password is refused for now, with a clear message.
        this.ip = "10.78.0." + NEXT_IP.getAndIncrement();
        this.mockMvc.perform(post("/users/login").param("email", this.owner.getEmail()).param("password", PASSWORD)
                        .with(csrf()).with(fromIp()))
                .andExpect(forwardedUrl("/users/login-error"))
                .andExpect(request().attribute(SignInLimitFilter.TOO_MANY_ATTEMPTS, true));
    }

    /** Signs in from a new connection, with the cookies a browser would send. */
    private MvcResult signInWith(Cookie cookie, String email, String password) throws Exception {
        this.ip = "10.80.0." + NEXT_IP.getAndIncrement();
        return this.mockMvc.perform(post("/users/login").param("email", email).param("password", password)
                .cookie(cookie).with(csrf()).with(fromIp())).andReturn();
    }

    private static boolean paused(MvcResult signIn) {
        return Boolean.TRUE.equals(signIn.getRequest().getAttribute(SignInLimitFilter.TOO_MANY_ATTEMPTS));
    }

    private String knownName() {
        return "known-browser-" + this.owner.getId();
    }

    private Cookie knownBrowser() throws Exception {
        final Cookie cookie = signIn(this.owner.getEmail(), PASSWORD, false).getResponse().getCookie(knownName());
        assertThat(cookie).isNotNull();
        return cookie;
    }

    private void aStrangerGuessesFiveTimes() throws Exception {
        for (int i = 0; i < 5; i++) {
            signIn(this.owner.getEmail(), "Wrong123!", false);
        }
        assertThat(paused(signIn(this.owner.getEmail(), PASSWORD, false))).isTrue();
    }

    @Test
    void aStrangerCannotLockTheOwnerOutOfTheirOwnBrowser() throws Exception {
        final Cookie mine = knownBrowser();
        assertThat(mine.isHttpOnly()).isTrue();
        assertThat(mine.getPath()).isEqualTo("/users");
        assertThat(mine.getAttribute("SameSite")).isEqualTo("Lax");

        aStrangerGuessesFiveTimes();

        assertThat(signInWith(mine, this.owner.getEmail(), PASSWORD).getResponse().getRedirectedUrl()).isEqualTo("/");
        // The owner's sign-in gives the stranger no fresh tries.
        assertThat(paused(signIn(this.owner.getEmail(), PASSWORD, false))).isTrue();
    }

    @Test
    void aKnownBrowserHasFiveTriesOfItsOwn() throws Exception {
        final Cookie mine = knownBrowser();

        for (int i = 0; i < 5; i++) {
            assertThat(paused(signInWith(mine, this.owner.getEmail(), "Wrong123!"))).isFalse();
        }

        assertThat(paused(signInWith(mine, this.owner.getEmail(), PASSWORD))).isTrue();
        // Those count for that browser alone.
        assertThat(signIn(this.owner.getEmail(), PASSWORD, false).getResponse().getRedirectedUrl()).isEqualTo("/");
    }

    @Test
    void theKnownBrowserCookieAloneSignsNobodyIn() throws Exception {
        this.mockMvc.perform(get("/users/profile").cookie(knownBrowser())).andExpect(redirectedUrl("/users/login"));
    }

    @Test
    void anotherAccountsOrAChangedCookieDoesNotCount() throws Exception {
        final Cookie mine = knownBrowser();
        final User other = this.userRepository.save(User.builder()
                .email("other-" + UUID.randomUUID() + "@test.bg").fullName("Other User")
                .password(this.passwordEncoder.encode(PASSWORD)).enabled(true).createdOn(LocalDateTime.now())
                .roles(new ArrayList<>(this.userRoleRepository.findByName(UserRoleEnum.USER))).build());
        final Cookie theirs = signIn(other.getEmail(), PASSWORD, false).getResponse().getCookie("known-browser-" + other.getId());
        aStrangerGuessesFiveTimes();

        final String[] parts = mine.getValue().split("\\.");
        final String[] theirParts = theirs.getValue().split("\\.");
        for (String made : List.of(
                theirs.getValue(),
                // Their signature under the owner's number
                parts[0] + "." + theirParts[1] + "." + theirParts[2] + "." + theirParts[3],
                // A longer life, or another name for the browser, under the old signature
                parts[0] + "." + parts[1] + "." + (Long.parseLong(parts[2]) + 1) + "." + parts[3],
                parts[0] + "." + parts[1] + "x." + parts[2] + "." + parts[3],
                parts[0] + "." + parts[1] + "." + parts[2] + ".",
                parts[0] + "...", "made-up", "")) {
            assertThat(paused(signInWith(new Cookie(knownName(), made), this.owner.getEmail(), PASSWORD)))
                    .as(made).isTrue();
        }
    }

    @Test
    void choosingANewPasswordWithTheLinkEndsThePauseOnThatBrowserAndOldCookies() throws Exception {
        final Cookie before = knownBrowser();
        aStrangerGuessesFiveTimes();

        final Cookie after = this.mockMvc.perform(post("/users/password/reset").param("g-recaptcha-response", "person").with(csrf()).param("token", emailedToken())
                        .param("password", NEW_PASSWORD).param("confirmPassword", NEW_PASSWORD))
                .andExpect(redirectedUrl("/users/login?passwordReset=true"))
                .andReturn().getResponse().getCookie(knownName());

        assertThat(paused(signInWith(before, this.owner.getEmail(), NEW_PASSWORD))).isTrue();
        assertThat(signInWith(after, this.owner.getEmail(), NEW_PASSWORD).getResponse().getRedirectedUrl()).isEqualTo("/");
    }

    @Test
    void changingThePasswordOnMyProfileKeepsThisBrowserKnownAndEndsTheOthers() throws Exception {
        final Cookie elsewhere = knownBrowser();

        final Cookie here = this.mockMvc.perform(patch("/users/profile/password").param("g-recaptcha-response", "person").param("currentPassword", PASSWORD)
                        .param("password", NEW_PASSWORD).param("confirmPassword", NEW_PASSWORD)
                        .with(user(this.owner.getEmail()).roles("USER")).with(csrf()))
                .andReturn().getResponse().getCookie(knownName());
        assertThat(here).isNotNull();
        aStrangerGuessesFiveTimes();

        assertThat(signInWith(here, this.owner.getEmail(), NEW_PASSWORD).getResponse().getRedirectedUrl()).isEqualTo("/");
        assertThat(paused(signInWith(elsewhere, this.owner.getEmail(), NEW_PASSWORD))).isTrue();
    }

    @Test
    void aRefusedNewPasswordDoesNotMakeTheBrowserKnown() throws Exception {
        assertThat(this.mockMvc.perform(post("/users/password/reset").param("g-recaptcha-response", "person").with(csrf()).param("token", emailedToken())
                        .param("password", "weak").param("confirmPassword", "weak"))
                .andReturn().getResponse().getCookie(knownName())).isNull();
    }

    @Test
    void theSignInPageExplainsThePause() throws Exception {
        this.mockMvc.perform(post("/users/login-error").param("email", this.owner.getEmail())
                        .requestAttr(SignInLimitFilter.TOO_MANY_ATTEMPTS, true).with(csrf()))
                .andExpect(content().string(containsString("Too many sign-in attempts")))
                .andExpect(content().string(not(containsString("Incorrect email or password"))));
        this.mockMvc.perform(post("/users/login-error").param("email", this.owner.getEmail()).with(csrf()))
                .andExpect(content().string(containsString("Incorrect email or password")));
    }

    @Test
    void aSuccessfulSignInClearsEarlierMistakes() throws Exception {
        for (int i = 0; i < 4; i++) {
            signIn(this.owner.getEmail(), "Wrong123!", false);
        }
        assertThat(signIn(this.owner.getEmail(), PASSWORD, false).getResponse().getRedirectedUrl()).isEqualTo("/");

        for (int i = 0; i < 4; i++) {
            signIn(this.owner.getEmail(), "Wrong123!", false);
        }
        assertThat(signIn(this.owner.getEmail(), PASSWORD, false).getResponse().getRedirectedUrl()).isEqualTo("/");
    }

    @Test
    void twentyWrongPasswordsFromOneConnectionPauseIt() throws Exception {
        for (int i = 0; i < 20; i++) {
            signIn("guess-" + i + "-" + UUID.randomUUID() + "@test.bg", "Wrong123!", false);
        }
        this.mockMvc.perform(post("/users/login").param("email", this.owner.getEmail()).param("password", PASSWORD)
                        .with(csrf()).with(fromIp()))
                .andExpect(request().attribute(SignInLimitFilter.TOO_MANY_ATTEMPTS, true));
    }

    @Test
    void rightPasswordsNeverPauseAConnection() throws Exception {
        for (int i = 0; i < 25; i++) {
            assertThat(signIn(this.owner.getEmail(), PASSWORD, false).getResponse().getRedirectedUrl()).isEqualTo("/");
        }
    }

    @Test
    void aBlockedMemberWithTheRightPasswordIsNotPaused() throws Exception {
        this.owner.setBlockedOn(LocalDateTime.now());
        this.userRepository.saveAndFlush(this.owner);

        for (int i = 0; i < 25; i++) {
            final MvcResult answer = signIn(this.owner.getEmail(), PASSWORD, false);
            assertThat(answer.getResponse().getForwardedUrl()).isEqualTo("/users/login-error");
            assertThat(paused(answer)).isFalse();
        }
    }

    /** The sign-in address written in ways that still reach Spring's sign-in. */
    private static final List<String> CODED_SIGN_IN_ADDRESSES = List.of(
            "/users/%6cogin", "/users/%6C%6F%67%69%6E", "/%75sers/login");

    @Test
    void codedSignInAddressesStillSignIn() throws Exception {
        // Proves these addresses really reach the password check, so the next test means something.
        for (String address : CODED_SIGN_IN_ADDRESSES) {
            this.mockMvc.perform(post(URI.create(address)).param("email", this.owner.getEmail())
                            .param("password", PASSWORD).with(csrf()).with(fromIp()))
                    .andExpect(redirectedUrl("/"));
        }
    }

    @Test
    void theSignInPauseCannotBeSkippedWithACodedAddress() throws Exception {
        for (int i = 0; i < 5; i++) {
            signIn(this.owner.getEmail(), "Wrong123!", false);
        }

        for (String address : CODED_SIGN_IN_ADDRESSES) {
            // A new connection each time, so it is the limit on the email that holds.
            this.ip = "10.79.0." + NEXT_IP.getAndIncrement();
            this.mockMvc.perform(post(URI.create(address))
                            .param("email", this.owner.getEmail()).param("password", PASSWORD)
                            .with(csrf()).with(fromIp()))
                    .andExpect(forwardedUrl("/users/login-error"))
                    .andExpect(request().attribute(SignInLimitFilter.TOO_MANY_ATTEMPTS, true));
        }
    }

    @Test
    void anAddressWithDotsIsTurnedAwayBeforeSignIn() throws Exception {
        this.mockMvc.perform(post(URI.create("/users%2Dx/../login")).param("email", this.owner.getEmail())
                        .param("password", PASSWORD).with(csrf()).with(fromIp()))
                .andExpect(status().isBadRequest());
    }

    // ---------- Other spellings of the same email (only MySQL finds an account by them, as the live site does) ----------

    /** The owner's email with its first "e" written five other ways, all of which MySQL matches to the owner. */
    private List<String> otherSpellings() {
        final String email = this.owner.getEmail();
        return List.of("é", "è", "ê", "ë", "É").stream().map(letter -> email.replaceFirst("e", letter)).toList();
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "SPRING_PROFILES_ACTIVE", matches = ".*mysql.*")
    void otherSpellingsOfAnEmailSignInToNothingAndDoNotShowItsPause() throws Exception {
        // MySQL finds the account by this spelling, and still the right password doesn't sign in.
        assertThat(this.userRepository.findByEmailIgnoreCase(otherSpellings().get(0))).isPresent();
        assertThat(signIn(otherSpellings().get(0), PASSWORD, false).getResponse().getForwardedUrl())
                .isEqualTo("/users/login-error");

        for (int i = 0; i < 5; i++) {
            signIn(this.owner.getEmail(), "Wrong123!", false);
        }
        this.mockMvc.perform(post("/users/login").param("email", this.owner.getEmail()).param("password", PASSWORD)
                        .with(csrf()).with(fromIp()))
                .andExpect(request().attribute(SignInLimitFilter.TOO_MANY_ATTEMPTS, true));
        this.mockMvc.perform(post("/users/login").param("email", otherSpellings().get(1)).param("password", PASSWORD)
                        .with(csrf()).with(fromIp()))
                .andExpect(request().attribute(SignInLimitFilter.TOO_MANY_ATTEMPTS, nullValue()));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "SPRING_PROFILES_ACTIVE", matches = ".*mysql.*")
    void otherSpellingsOfAnEmailShareItsForgotPasswordLimit() throws Exception {
        for (String spelling : otherSpellings()) {
            this.ip = "10.81.0." + NEXT_IP.getAndIncrement();
            askForLink(spelling, "/users/password/forgot?sent=true");
        }
        verify(this.emailService, times(3)).sendPasswordResetLink(anyString(), eq(this.owner.getEmail()), anyString());
    }
}

package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.repository.UserRoleRepository;
import com.yourssincerelyjapan.model.enums.ReportReason;
import com.yourssincerelyjapan.model.dto.UserDTO;
import com.yourssincerelyjapan.service.AdminService;
import com.yourssincerelyjapan.service.EmailService;
import com.yourssincerelyjapan.service.ReCaptchaService;
import com.yourssincerelyjapan.service.MemberBlockService;
import com.yourssincerelyjapan.service.PasswordResetService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

/**
 * The two-step email change, through the real web layer, security and database.
 */
@SpringBootTest
@AutoConfigureMockMvc
class EmailChangeFlowTest {

    private static final String PASSWORD = "Change123!";

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @Autowired private PasswordResetService passwordResetService;
    @Autowired private MemberBlockService memberBlockService;
    @Autowired private AdminService adminService;
    @Autowired private com.yourssincerelyjapan.repository.EmailRepository emailRepository;
    @Autowired private com.yourssincerelyjapan.service.AccountDeletionService accountDeletionService;

    @MockitoBean private EmailService emailService;
    @MockitoBean private ReCaptchaService reCaptchaService;

    private User owner;
    private String newEmail;

    @BeforeEach
    void setUp() {
        when(this.reCaptchaService.isHuman("person", ReCaptchaService.PASSWORD_CHANGE_ACTION)).thenReturn(true);
        when(this.reCaptchaService.isHuman("person", ReCaptchaService.EMAIL_CHANGE_ACTION)).thenReturn(true);
        this.owner = saveUser("old-" + UUID.randomUUID() + "@test.bg");
        this.newEmail = "new-" + UUID.randomUUID() + "@test.bg";
    }

    private User saveUser(String email) {
        return this.userRepository.save(User.builder()
                .email(email)
                .fullName("Change User")
                .password(this.passwordEncoder.encode(PASSWORD))
                .enabled(true)
                .createdOn(LocalDateTime.now())
                .roles(new ArrayList<>(this.userRoleRepository.findByName(UserRoleEnum.USER)))
                .build());
    }

    private void requestChange(String email, String password, String expectedStatus) throws Exception {
        this.mockMvc.perform(patch("/users/profile/email").param("g-recaptcha-response", "person")
                        .param("email", email)
                        .param("currentPassword", password)
                        .with(user(this.owner.getEmail()).roles("USER"))
                        .with(csrf()))
                .andExpect(redirectedUrl("/users/profile"))
                .andExpect(flash().attribute("emailChangeStatus", expectedStatus));
    }

    private String sentToken() {
        ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
        verify(this.emailService).sendEmailChangeConfirmation(eq("Change User"), eq(this.newEmail), token.capture());
        return token.getValue();
    }

    private User reload() {
        return this.userRepository.findById(this.owner.getId()).orElseThrow();
    }

    @Test
    void aProgramCannotHaveALinkSent() throws Exception {
        for (String answer : new String[]{"program", ""}) {
            this.mockMvc.perform(patch("/users/profile/email").param("email", this.newEmail)
                            .param("currentPassword", PASSWORD).param("g-recaptcha-response", answer)
                            .with(user(this.owner.getEmail()).roles("USER")).with(csrf()))
                    .andExpect(redirectedUrl("/users/profile"))
                    .andExpect(flash().attribute("emailChangeStatus", "NOT_CHECKED"));
        }
        assertThat(reload().getPendingEmail()).isNull();
        org.mockito.Mockito.verifyNoInteractions(this.emailService);
        this.mockMvc.perform(get("/users/profile").with(user(this.owner.getEmail()).roles("USER"))
                        .flashAttr("emailChangeStatus", "NOT_CHECKED"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("so your email was not changed. Please try")));
    }

    @Test
    void wrongPasswordChangesNothing() throws Exception {
        requestChange(this.newEmail, "Wrong123!", "WRONG_PASSWORD");

        assertThat(reload().getPendingEmail()).isNull();
        verify(this.emailService, never()).sendEmailChangeConfirmation(anyString(), anyString(), anyString());
    }

    @Test
    void missingPasswordChangesNothing() throws Exception {
        this.mockMvc.perform(patch("/users/profile/email").param("g-recaptcha-response", "person")
                        .param("email", this.newEmail)
                        .with(user(this.owner.getEmail()).roles("USER"))
                        .with(csrf()))
                .andExpect(flash().attribute("emailChangeStatus", "WRONG_PASSWORD"));

        assertThat(reload().getPendingEmail()).isNull();
    }

    @Test
    void invalidAndSameAddressesAreRefused() throws Exception {
        requestChange("not-an-email", PASSWORD, "INVALID_EMAIL");
        requestChange("a".repeat(250) + "@test.bg", PASSWORD, "INVALID_EMAIL");
        // At most 64 characters before the @, and 63 between two dots.
        requestChange("a".repeat(65) + "@test.bg", PASSWORD, "INVALID_EMAIL");
        requestChange("a@" + "b".repeat(64) + ".bg", PASSWORD, "INVALID_EMAIL");
        requestChange(this.owner.getEmail().toUpperCase(), PASSWORD, "SAME_EMAIL");

        assertThat(reload().getPendingEmail()).isNull();
    }

    @Test
    void anAddressWithAnAccountGetsTheSameAnswerAndNoLink() throws Exception {
        final User other = saveUser("taken-" + UUID.randomUUID() + "@test.bg");

        requestChange(other.getEmail().toUpperCase(), PASSWORD, "SENT");

        assertThat(reload().getPendingEmail()).isEqualTo(other.getEmail());
        verify(this.emailService, never()).sendEmailChangeConfirmation(anyString(), anyString(), anyString());
        verify(this.emailService).sendAccountExistsNotice("Change User", other.getEmail());
        verify(this.emailService).sendEmailChangeRequestedNotice("Change User", this.owner.getEmail(), other.getEmail());
    }

    @Test
    void checkingAddressesCountsTowardTheDailyLimit() throws Exception {
        for (int i = 0; i < 5; i++) {
            requestChange(saveUser("taken-" + UUID.randomUUID() + "@test.bg").getEmail(), PASSWORD, "SENT");
        }
        requestChange(this.newEmail, PASSWORD, "TOO_MANY_LINKS");
    }

    @Test
    void deletingAnAccountKeepsTheEmailCopiesOfAnotherMemberWhoseAddressItAskedFor() throws Exception {
        final User other = saveUser("taken-" + UUID.randomUUID() + "@test.bg");
        this.emailRepository.save(com.yourssincerelyjapan.model.entity.Email.builder()
                .emailTo(other.getEmail()).emailSubject("Welcome").sent(true).createdOn(LocalDateTime.now()).build());
        requestChange(other.getEmail(), PASSWORD, "SENT");

        this.accountDeletionService.deleteAccount(this.owner.getId());

        assertThat(this.emailRepository.findAll()).anyMatch(email -> other.getEmail().equals(email.getEmailTo()));
    }

    @Test
    void emailChangesOnlyAfterTheLinkIsOpened() throws Exception {
        requestChange(this.newEmail.toUpperCase(), PASSWORD, "SENT");

        User waiting = reload();
        assertThat(waiting.getEmail()).isEqualTo(this.owner.getEmail());
        assertThat(waiting.getPendingEmail()).isEqualTo(this.newEmail);

        // The old address still signs in until the link is opened.
        this.mockMvc.perform(formLogin("/users/login").userParameter("email").user(this.owner.getEmail()).password(PASSWORD))
                .andExpect(redirectedUrl("/"));

        // Copies of emails to and from the old address; deleting the account later couldn't find them.
        // A contact message that couldn't be emailed yet goes with them, instead of being deleted.
        final Long message = this.emailRepository.save(com.yourssincerelyjapan.model.entity.Email.builder()
                .emailFrom(this.owner.getEmail()).emailTo("inbox@test.bg").emailSubject("Message from: Owner").emailContent("Hello")
                .received(true).waiting(true).receivedOn(LocalDateTime.now()).build()).getId();
        this.emailRepository.save(com.yourssincerelyjapan.model.entity.Email.builder()
                .emailTo(this.owner.getEmail()).emailSubject("Welcome").sent(true).createdOn(LocalDateTime.now()).build());
        this.emailRepository.save(com.yourssincerelyjapan.model.entity.Email.builder()
                .emailFrom(this.owner.getEmail()).emailSubject("Hello").received(true).receivedOn(LocalDateTime.now()).build());

        // The link works without being signed in, e.g. on a phone.
        this.mockMvc.perform(post("/users/profile/email/confirm").param("token", sentToken()).with(csrf()))
                .andExpect(redirectedUrl("/users/login?emailChange=confirmed"));

        User changed = reload();
        assertThat(changed.getEmail()).isEqualTo(this.newEmail);
        assertThat(changed.getPendingEmail()).isNull();
        assertThat(changed.getPendingEmailToken()).isNull();
        verify(this.emailService).sendEmailChangedNotice("Change User", this.owner.getEmail(), this.newEmail);
        assertThat(this.emailRepository.findById(message).orElseThrow().getEmailFrom()).isEqualTo(this.newEmail);
        this.emailRepository.deleteById(message);
        assertThat(this.emailRepository.findAll()).noneMatch(email -> this.owner.getEmail().equals(email.getEmailTo())
                || this.owner.getEmail().equals(email.getEmailFrom()));

        this.mockMvc.perform(formLogin("/users/login").userParameter("email").user(this.newEmail).password(PASSWORD))
                .andExpect(redirectedUrl("/"));
        this.mockMvc.perform(formLogin("/users/login").userParameter("email").user(this.owner.getEmail()).password(PASSWORD))
                .andExpect(forwardedUrl("/users/login-error"));
    }

    /** Programs that check emails open the links in them. */
    @Test
    void openingTheLinkOnlyShowsAButton() throws Exception {
        requestChange(this.newEmail, PASSWORD, "SENT");

        this.mockMvc.perform(get("/users/profile/email/confirm").param("token", sentToken()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("action=\"/users/profile/email/confirm\"")))
                .andExpect(content().string(containsString("Confirm new email</button>")));

        assertThat(reload().getEmail()).isEqualTo(this.owner.getEmail());
        assertThat(reload().getPendingEmail()).isEqualTo(this.newEmail);
    }

    @Test
    void aLinkWorksOnlyOnce() throws Exception {
        requestChange(this.newEmail, PASSWORD, "SENT");
        final String token = sentToken();

        this.mockMvc.perform(post("/users/profile/email/confirm").param("token", token).with(csrf()))
                .andExpect(redirectedUrl("/users/login?emailChange=confirmed"));
        this.mockMvc.perform(post("/users/profile/email/confirm").param("token", token).with(csrf()))
                .andExpect(redirectedUrl("/users/login?emailChange=link_invalid"));
    }

    @Test
    void aLinkOlderThan24HoursIsRefused() throws Exception {
        requestChange(this.newEmail, PASSWORD, "SENT");
        final String token = sentToken();

        User waiting = reload();
        waiting.setPendingEmailRequestedOn(LocalDateTime.now().minusHours(25));
        this.userRepository.save(waiting);

        // Opening it says so at once, and changes nothing.
        this.mockMvc.perform(get("/users/profile/email/confirm").param("token", token))
                .andExpect(redirectedUrl("/users/login?emailChange=link_invalid"));
        assertThat(reload().getPendingEmail()).isEqualTo(this.newEmail);
        this.mockMvc.perform(post("/users/profile/email/confirm").param("token", token).with(csrf()))
                .andExpect(redirectedUrl("/users/login?emailChange=link_invalid"));

        User unchanged = reload();
        assertThat(unchanged.getEmail()).isEqualTo(this.owner.getEmail());
        assertThat(unchanged.getPendingEmail()).isNull();
        verify(this.emailService, never()).sendEmailChangedNotice(anyString(), anyString(), anyString());
    }

    @Test
    void anAddressTakenMeanwhileIsNotApplied() throws Exception {
        requestChange(this.newEmail, PASSWORD, "SENT");
        final String token = sentToken();

        saveUser(this.newEmail);

        this.mockMvc.perform(post("/users/profile/email/confirm").param("token", token).with(csrf()))
                .andExpect(redirectedUrl("/users/login?emailChange=email_taken"));
        assertThat(reload().getEmail()).isEqualTo(this.owner.getEmail());
    }

    @Test
    void unknownOrMissingTokensAreRefused() throws Exception {
        this.mockMvc.perform(post("/users/profile/email/confirm").param("token", "no-such-token").with(csrf()))
                .andExpect(redirectedUrl("/users/login?emailChange=link_invalid"));
        this.mockMvc.perform(get("/users/profile/email/confirm"))
                .andExpect(redirectedUrl("/users/login?emailChange=link_invalid"));
        this.mockMvc.perform(post("/users/profile/email/confirm").with(csrf()))
                .andExpect(redirectedUrl("/users/login?emailChange=link_invalid"));
    }

    @Test
    void aNewRequestReplacesThePreviousLink() throws Exception {
        requestChange(this.newEmail, PASSWORD, "SENT");
        final String first = sentToken();

        final String secondEmail = "second-" + UUID.randomUUID() + "@test.bg";
        requestChange(secondEmail, PASSWORD, "SENT");

        this.mockMvc.perform(post("/users/profile/email/confirm").param("token", first).with(csrf()))
                .andExpect(redirectedUrl("/users/login?emailChange=link_invalid"));
        assertThat(reload().getPendingEmail()).isEqualTo(secondEmail);
    }

    @Test
    void anonymousVisitorsCannotRequestAChange() throws Exception {
        this.mockMvc.perform(patch("/users/profile/email").param("g-recaptcha-response", "person")
                        .param("email", this.newEmail)
                        .param("currentPassword", PASSWORD)
                        .with(csrf()))
                .andExpect(redirectedUrl("/users/login"));
        verify(this.emailService, never()).sendEmailChangeConfirmation(any(), any(), any());
    }

    @Test
    void profilePageShowsTheLinkWasSentAndThenThePendingAddress() throws Exception {
        requestChange(this.newEmail, PASSWORD, "SENT");

        String justSent = this.mockMvc.perform(get("/users/profile")
                        .flashAttr("emailChangeStatus", "SENT")
                        .with(user(this.owner.getEmail()).roles("USER")))
                .andReturn().getResponse().getContentAsString();
        assertThat(justSent).contains("We sent an email to", this.newEmail)
                .doesNotContain("Waiting for you to confirm");

        String later = this.mockMvc.perform(get("/users/profile")
                        .with(user(this.owner.getEmail()).roles("USER")))
                .andReturn().getResponse().getContentAsString();
        assertThat(later).contains("Waiting for you to confirm", this.newEmail)
                .contains("name=\"currentPassword\"");
    }

    // ---------- A waiting change can't outlive the password it was asked with ----------

    @Test
    void theAccountsOwnInboxHearsOfTheRequest() throws Exception {
        requestChange(this.newEmail, PASSWORD, "SENT");

        verify(this.emailService).sendEmailChangeRequestedNotice("Change User", this.owner.getEmail(), this.newEmail);
    }

    @Test
    void onlyAHashOfTheLinkIsStored() throws Exception {
        requestChange(this.newEmail, PASSWORD, "SENT");
        final String token = sentToken();

        final String stored = reload().getPendingEmailToken();
        assertThat(stored).isNotBlank().isNotEqualTo(token).hasSize(64);
        // The stored value itself doesn't open the link.
        this.mockMvc.perform(post("/users/profile/email/confirm").param("token", stored).with(csrf()))
                .andExpect(redirectedUrl("/users/login?emailChange=link_invalid"));
    }

    @Test
    void changingThePasswordCancelsAWaitingChange() throws Exception {
        requestChange(this.newEmail, PASSWORD, "SENT");
        final String token = sentToken();

        this.mockMvc.perform(patch("/users/profile/password").param("g-recaptcha-response", "person")
                        .param("currentPassword", PASSWORD).param("password", "Other456!").param("confirmPassword", "Other456!")
                        .with(user(this.owner.getEmail()).roles("USER")).with(csrf()))
                .andExpect(redirectedUrl("/users/profile"));

        assertThat(reload().getPendingEmail()).isNull();
        assertLinkNoLongerWorks(token);
    }

    @Test
    void resettingThePasswordCancelsAWaitingChange() throws Exception {
        requestChange(this.newEmail, PASSWORD, "SENT");
        final String token = sentToken();

        this.passwordResetService.requestReset(this.owner.getEmail(), "10.90.0.1");
        final ArgumentCaptor<String> reset = ArgumentCaptor.forClass(String.class);
        verify(this.emailService).sendPasswordResetLink(anyString(), eq(this.owner.getEmail()), reset.capture());
        this.passwordResetService.resetPassword(reset.getValue(), "Other456!", "Other456!");

        assertThat(reload().getPendingEmail()).isNull();
        assertLinkNoLongerWorks(token);
    }

    @Test
    void blockingTheMemberCancelsAWaitingChange() throws Exception {
        requestChange(this.newEmail, PASSWORD, "SENT");
        final String token = sentToken();

        this.memberBlockService.block(this.owner.getId(), ReportReason.UNKIND, false, false);

        assertThat(reload().getPendingEmail()).isNull();
        assertLinkNoLongerWorks(token);
    }

    @Test
    void anAdminChangingTheEmailOrSwitchingTheAccountOffCancelsAWaitingChange() throws Exception {
        final List<Long> userRole = this.userRoleRepository.findByName(UserRoleEnum.USER).stream()
                .map(role -> role.getId()).toList();

        requestChange(this.newEmail, PASSWORD, "SENT");
        final String first = sentToken();
        assertThat(this.adminService.saveEditedUser(adminEdit(this.owner.getEmail(), false), userRole)).isTrue();
        assertThat(reload().getPendingEmail()).isNull();
        this.mockMvc.perform(post("/users/profile/email/confirm").param("token", first).with(csrf()))
                .andExpect(redirectedUrl("/users/login?emailChange=link_invalid"));

        // Back on, then a new request, then the admin corrects the email.
        assertThat(this.adminService.saveEditedUser(adminEdit(this.owner.getEmail(), true), userRole)).isTrue();
        final String corrected = "fixed-" + UUID.randomUUID() + "@test.bg";
        org.mockito.Mockito.clearInvocations(this.emailService);
        requestChange(this.newEmail, PASSWORD, "SENT");
        final String second = sentToken();
        assertThat(this.adminService.saveEditedUser(adminEdit(corrected, true), userRole)).isTrue();
        this.mockMvc.perform(post("/users/profile/email/confirm").param("token", second).with(csrf()))
                .andExpect(redirectedUrl("/users/login?emailChange=link_invalid"));
        assertThat(reload().getEmail()).isEqualTo(corrected);
    }

    /** A "forgot password" link may lie in an inbox that no longer belongs to the account. */
    @Test
    void aNewEmailOrPasswordEndsAnOlderForgotPasswordLink() throws Exception {
        final List<Long> userRole = this.userRoleRepository.findByName(UserRoleEnum.USER).stream()
                .map(role -> role.getId()).toList();

        String link = forgotPasswordLink();
        requestChange(this.newEmail, PASSWORD, "SENT");
        assertThat(this.passwordResetService.isLinkValid(link)).isTrue();
        this.mockMvc.perform(post("/users/profile/email/confirm").param("token", sentToken()).with(csrf()));
        assertThat(reload().getEmail()).isEqualTo(this.newEmail);
        assertForgotPasswordLinkIsGone(link);

        this.owner = reload();
        link = forgotPasswordLink();
        this.mockMvc.perform(patch("/users/profile/password").param("g-recaptcha-response", "person")
                        .param("currentPassword", PASSWORD).param("password", "Other456!").param("confirmPassword", "Other456!")
                        .with(user(this.owner.getEmail()).roles("USER")).with(csrf()))
                .andExpect(flash().attribute("passwordChangeStatus", "CHANGED"));
        assertForgotPasswordLinkIsGone(link);

        link = forgotPasswordLink();
        assertThat(this.adminService.saveEditedUser(adminEdit(this.owner.getEmail(), true), userRole)).isTrue();
        assertThat(this.passwordResetService.isLinkValid(link)).isTrue();
        assertThat(this.adminService.saveEditedUser(
                adminEdit("fixed-" + UUID.randomUUID() + "@test.bg", true), userRole)).isTrue();
        assertForgotPasswordLinkIsGone(link);

        this.owner = reload();
        link = forgotPasswordLink();
        assertThat(this.adminService.saveEditedUser(adminEdit(this.owner.getEmail(), false), userRole)).isTrue();
        assertForgotPasswordLinkIsGone(link);
    }

    @Test
    void blockingTheMemberEndsAnOlderForgotPasswordLink() {
        final String link = forgotPasswordLink();

        this.memberBlockService.block(this.owner.getId(), ReportReason.UNKIND, false, false);

        assertForgotPasswordLinkIsGone(link);
    }

    private String forgotPasswordLink() {
        org.mockito.Mockito.clearInvocations(this.emailService);
        this.passwordResetService.requestReset(this.owner.getEmail(), "10.90.0.2");
        final ArgumentCaptor<String> link = ArgumentCaptor.forClass(String.class);
        verify(this.emailService).sendPasswordResetLink(anyString(), eq(this.owner.getEmail()), link.capture());
        return link.getValue();
    }

    private void assertForgotPasswordLinkIsGone(String link) {
        assertThat(this.passwordResetService.isLinkValid(link)).isFalse();
        assertThat(reload().getPasswordResetTokenHash()).isNull();
        assertThat(reload().getPasswordResetRequestedOn()).isNull();
    }

    private UserDTO adminEdit(String email, boolean enabled) {
        final UserDTO edit = new UserDTO();
        edit.setId(this.owner.getId());
        edit.setFullName("Change User");
        edit.setEmail(email);
        edit.setEnabled(enabled);
        return edit;
    }

    private void assertLinkNoLongerWorks(String token) throws Exception {
        this.mockMvc.perform(post("/users/profile/email/confirm").param("token", token).with(csrf()))
                .andExpect(redirectedUrl("/users/login?emailChange=link_invalid"));
        assertThat(reload().getEmail()).isEqualTo(this.owner.getEmail());
        verify(this.emailService, never()).sendEmailChangedNotice(anyString(), anyString(), anyString());
    }

    @Test
    void deletingTheAccountAlsoDeletesTheEmailToANewAddressStillWaiting() throws Exception {
        requestChange(this.newEmail, PASSWORD, "SENT");
        this.emailRepository.save(com.yourssincerelyjapan.model.entity.Email.builder()
                .emailTo(this.newEmail).emailSubject("Confirm").sent(true).createdOn(LocalDateTime.now()).build());
        // Not confirmed as theirs: what was received from it stays.
        this.emailRepository.save(com.yourssincerelyjapan.model.entity.Email.builder()
                .emailFrom(this.newEmail).emailSubject("Question").received(true).receivedOn(LocalDateTime.now()).build());

        this.accountDeletionService.deleteAccount(this.owner.getId());

        assertThat(this.emailRepository.findAll()).noneMatch(email -> this.newEmail.equals(email.getEmailTo()));
        assertThat(this.emailRepository.findAll()).anyMatch(email -> this.newEmail.equals(email.getEmailFrom()));
    }
}

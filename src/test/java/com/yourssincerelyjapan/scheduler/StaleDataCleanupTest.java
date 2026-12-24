package com.yourssincerelyjapan.scheduler;

import com.yourssincerelyjapan.model.entity.Email;
import com.yourssincerelyjapan.model.entity.RememberMeToken;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.entity.UserAccountConfirmation;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.repository.ConfirmationRepository;
import com.yourssincerelyjapan.repository.EmailRepository;
import com.yourssincerelyjapan.repository.RememberMeTokenRepository;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.repository.UserRoleRepository;
import com.yourssincerelyjapan.service.EmailService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** The nightly clean-up, against the real database. */
@SpringBootTest
class StaleDataCleanupTest {

    @Autowired private StaleDataCleanup cleanup;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private ConfirmationRepository confirmationRepository;
    @Autowired private RememberMeTokenRepository rememberMeTokenRepository;
    @Autowired private EmailRepository emailRepository;

    @Autowired private com.yourssincerelyjapan.service.PasswordResetService passwordResetService;
    @Autowired private com.yourssincerelyjapan.service.AdminService adminService;
    @Autowired private com.yourssincerelyjapan.service.UserAccountConfirmationService confirmationService;
    @Autowired private com.yourssincerelyjapan.repository.ArticleRepository articleRepository;
    @Autowired private com.yourssincerelyjapan.repository.CommentRepository commentRepository;
    @Autowired private com.yourssincerelyjapan.repository.DreamRepository dreamRepository;
    @Autowired private com.yourssincerelyjapan.repository.DreamMeTooRepository meTooRepository;

    @MockitoBean private EmailService emailService;

    private User saveUser(boolean enabled) {
        return this.userRepository.save(User.builder()
                .email("clean-" + UUID.randomUUID() + "@test.bg")
                .fullName("Clean User")
                .password("x")
                .enabled(enabled)
                .createdOn(LocalDateTime.now().minusDays(40))
                .roles(new ArrayList<>(this.userRoleRepository.findByName(UserRoleEnum.USER)))
                .build());
    }

    private void confirmationSent(User user, int daysAgo) {
        final UserAccountConfirmation confirmation = new UserAccountConfirmation();
        confirmation.setToken(UUID.randomUUID().toString());
        confirmation.setUser(user);
        confirmation.setCreatedOn(LocalDateTime.now().minusDays(daysAgo));
        this.confirmationRepository.save(confirmation);
    }

    @Test
    void signUpsNeverConfirmedWithin30DaysAreDeletedWithTheirEmails() {
        final User old = saveUser(false);
        confirmationSent(old, 31);
        this.emailRepository.save(Email.builder().emailTo(old.getEmail()).emailSubject("Confirm")
                .sent(true).createdOn(LocalDateTime.now().minusDays(31)).build());
        final User recent = saveUser(false);
        confirmationSent(recent, 29);

        this.cleanup.run();

        assertThat(this.userRepository.findById(old.getId())).isEmpty();
        assertThat(this.confirmationRepository.findUserIdsSentBefore(LocalDateTime.now())).doesNotContain(old.getId());
        assertThat(this.emailRepository.findAll()).noneMatch(email -> old.getEmail().equals(email.getEmailTo()));
        assertThat(this.userRepository.findById(recent.getId())).isPresent();
    }

    @Test
    void anAccountSwitchedOnByAnAdminStaysAndOnlyItsOldLinkGoes() {
        final User switchedOn = saveUser(true);
        confirmationSent(switchedOn, 31);

        this.cleanup.run();

        assertThat(this.userRepository.findById(switchedOn.getId())).isPresent();
        assertThat(this.confirmationRepository.findUserIdsSentBefore(LocalDateTime.now())).doesNotContain(switchedOn.getId());
    }

    @Test
    void keepMeSignedInRecordsUnusedFor30DaysGo() {
        final String old = UUID.randomUUID().toString().substring(0, 30);
        final String recent = UUID.randomUUID().toString().substring(0, 30);
        this.rememberMeTokenRepository.save(new RememberMeToken(old, "a@test.bg", "t", LocalDateTime.now().minusDays(31)));
        this.rememberMeTokenRepository.save(new RememberMeToken(recent, "a@test.bg", "t", LocalDateTime.now().minusDays(29)));

        this.cleanup.run();

        assertThat(this.rememberMeTokenRepository.findById(old)).isEmpty();
        assertThat(this.rememberMeTokenRepository.findById(recent)).isPresent();
    }

    @Test
    void runOutEmailChangeAndPasswordResetRequestsAreCleared() {
        final User expired = saveUser(true);
        expired.setPendingEmail("pending-" + UUID.randomUUID() + "@test.bg");
        expired.setPendingEmailToken(UUID.randomUUID().toString().replace("-", ""));
        expired.setPendingEmailRequestedOn(LocalDateTime.now().minusHours(25));
        expired.setPasswordResetTokenHash(UUID.randomUUID().toString().replace("-", ""));
        expired.setPasswordResetRequestedOn(LocalDateTime.now().minusMinutes(61));
        this.userRepository.save(expired);
        final User waiting = saveUser(true);
        waiting.setPendingEmail("pending-" + UUID.randomUUID() + "@test.bg");
        waiting.setPendingEmailToken(UUID.randomUUID().toString().replace("-", ""));
        waiting.setPendingEmailRequestedOn(LocalDateTime.now().minusHours(23));
        waiting.setPasswordResetTokenHash(UUID.randomUUID().toString().replace("-", ""));
        waiting.setPasswordResetRequestedOn(LocalDateTime.now().minusMinutes(59));
        this.userRepository.save(waiting);

        this.cleanup.run();

        final User a = this.userRepository.findById(expired.getId()).orElseThrow();
        assertThat(a.getPendingEmail()).isNull();
        assertThat(a.getPendingEmailToken()).isNull();
        assertThat(a.getPendingEmailRequestedOn()).isNull();
        assertThat(a.getPasswordResetTokenHash()).isNull();
        assertThat(a.getPasswordResetRequestedOn()).isNull();
        final User b = this.userRepository.findById(waiting.getId()).orElseThrow();
        assertThat(b.getPendingEmail()).isNotNull();
        assertThat(b.getPasswordResetTokenHash()).isNotNull();
    }

    /** Signed up, ignored the link, got in through "Forgot password", then an admin switched the account off. */
    @Test
    void aMemberWhoGotInThroughAPasswordResetIsNeverTakenForAnUnconfirmedSignUp() {
        final User member = saveUser(false);
        confirmationSent(member, 31);

        this.passwordResetService.requestReset(member.getEmail(), "203.0.113.9");
        final org.mockito.ArgumentCaptor<String> token = org.mockito.ArgumentCaptor.forClass(String.class);
        org.mockito.Mockito.verify(this.emailService).sendPasswordResetLink(
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.eq(member.getEmail()), token.capture());
        this.passwordResetService.resetPassword(token.getValue(), "Reset123!x", "Reset123!x");
        assertThat(this.confirmationRepository.findByUser(member)).isEmpty();

        final com.yourssincerelyjapan.model.dto.UserDTO off = new com.yourssincerelyjapan.model.dto.UserDTO();
        off.setId(member.getId());
        off.setFullName("Clean User");
        off.setEmail(member.getEmail());
        off.setEnabled(false);
        this.adminService.saveEditedUser(off, this.userRoleRepository.findByName(UserRoleEnum.USER).stream()
                .map(role -> role.getId()).toList());

        this.cleanup.run();

        assertThat(this.userRepository.findById(member.getId())).isPresent();
    }

    @Test
    void anAdminSwitchingAnAccountOnRemovesItsSignUpLink() {
        final User member = saveUser(false);
        confirmationSent(member, 2);
        final com.yourssincerelyjapan.model.dto.UserDTO on = new com.yourssincerelyjapan.model.dto.UserDTO();
        on.setId(member.getId());
        on.setFullName("Clean User");
        on.setEmail(member.getEmail());
        on.setEnabled(true);

        this.adminService.saveEditedUser(on, this.userRoleRepository.findByName(UserRoleEnum.USER).stream()
                .map(role -> role.getId()).toList());

        assertThat(this.confirmationRepository.findByUser(member)).isEmpty();
    }

    /** The link went to the address the admin replaced. */
    @Test
    void anAdminCorrectingTheEmailEndsTheOldSignUpLink() {
        final User member = saveUser(false);
        confirmationSent(member, 2);
        final String token = this.confirmationRepository.findByUser(member).orElseThrow().getToken();
        final com.yourssincerelyjapan.model.dto.UserDTO corrected = new com.yourssincerelyjapan.model.dto.UserDTO();
        corrected.setId(member.getId());
        corrected.setFullName("Clean User");
        corrected.setEmail("right-" + UUID.randomUUID() + "@test.bg");
        corrected.setEnabled(false);

        this.adminService.saveEditedUser(corrected, this.userRoleRepository.findByName(UserRoleEnum.USER).stream()
                .map(role -> role.getId()).toList());

        assertThat(this.confirmationService.accountVerification(token)).isFalse();
        assertThat(this.userRepository.findById(member.getId()).orElseThrow().isEnabled()).isFalse();
    }

    /** Each kind of post alone is enough to keep the account, however old its unconfirmed sign-up is. */
    @Test
    void aSwitchedOffAccountWithAnythingPostedStays() {
        final User storyteller = saveUser(false);
        final var story = this.articleRepository.save(com.yourssincerelyjapan.model.entity.Article.builder().title("Kept")
                .content("Some content that is long enough.").createdOn(LocalDateTime.now()).user(storyteller).build());
        final User commenter = saveUser(false);
        this.commentRepository.save(com.yourssincerelyjapan.model.entity.Comment.builder().commentContent("Kept")
                .createdOn(LocalDateTime.now()).user(commenter).article(story).build());
        final User dreamer = saveUser(false);
        final var dream = this.dreamRepository.save(com.yourssincerelyjapan.model.entity.Dream.builder().words("To see snow")
                .createdOn(LocalDateTime.now()).user(dreamer).build());
        final User joining = saveUser(false);
        this.meTooRepository.save(com.yourssincerelyjapan.model.entity.DreamMeToo.builder().dream(dream).user(joining)
                .createdOn(LocalDateTime.now()).build());
        final User nothing = saveUser(false);
        for (final User user : java.util.List.of(storyteller, commenter, dreamer, joining, nothing)) {
            confirmationSent(user, 31);
        }

        this.cleanup.run();

        assertThat(this.userRepository.findAllById(java.util.List.of(storyteller.getId(), commenter.getId(), dreamer.getId(),
                joining.getId(), nothing.getId()))).extracting(User::getId)
                .containsExactlyInAnyOrder(storyteller.getId(), commenter.getId(), dreamer.getId(), joining.getId());
    }

    /** Second safety check, for accounts already in such a state: changed or blocked means it stays. */
    @Test
    void aSwitchedOffAccountThatWasEverChangedOrBlockedStays() {
        final User changed = saveUser(false);
        changed.setModifiedOn(LocalDateTime.now().minusDays(20));
        this.userRepository.save(changed);
        confirmationSent(changed, 31);
        final User blocked = saveUser(false);
        blocked.setBlockedOn(LocalDateTime.now().minusDays(20));
        this.userRepository.save(blocked);
        confirmationSent(blocked, 31);

        this.cleanup.run();

        assertThat(this.userRepository.findById(changed.getId())).isPresent();
        assertThat(this.userRepository.findById(blocked.getId())).isPresent();
        assertThat(this.confirmationRepository.findByUser(changed)).isEmpty();
    }
}

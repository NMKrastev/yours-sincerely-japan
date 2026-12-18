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
}

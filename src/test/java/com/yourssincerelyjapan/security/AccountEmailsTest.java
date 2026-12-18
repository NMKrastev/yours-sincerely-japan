package com.yourssincerelyjapan.security;

import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.service.EmailService;
import com.yourssincerelyjapan.service.impl.PasswordResetServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.event.AuthenticationFailureBadCredentialsEvent;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The email limits count by the account, not by how the email was typed. Live MySQL finds {@code owner@x.com}
 * from {@code ówner@x.com} too, so each spelling must not get its own tries. The database here is a stand-in
 * that finds the account by any of those spellings, as MySQL does.
 */
class AccountEmailsTest {

    private static final String OWNER = "owner@test.bg";
    private static final Set<String> SPELLINGS =
            Set.of(OWNER, "ówner@test.bg", "òwner@test.bg", "öwner@test.bg", "ôwner@test.bg", "õwner@test.bg");

    private final UserRepository users = mock(UserRepository.class);
    private final AttemptLimits limits = new AttemptLimits(5, 20, 3, 10, 10, 5, 50, 30, 10, 20, 5, 5, 10, 20);
    private final AccountEmails accountEmails = new AccountEmails(this.users);
    private User owner;

    @BeforeEach
    void setUp() {
        this.owner = User.builder().email(OWNER).fullName("Owner").build();
        when(this.users.findByEmailIgnoreCase(anyString())).thenAnswer(call ->
                SPELLINGS.contains(call.<String>getArgument(0)) ? Optional.of(this.owner) : Optional.empty());
        when(this.users.findByEmail(anyString())).thenAnswer(call ->
                SPELLINGS.contains(call.<String>getArgument(0)) ? Optional.of(this.owner) : Optional.empty());
    }

    @Test
    void anEmailCountsAsTheAccountItFinds() {
        assertThat(this.accountEmails.limitKey(" ówner@test.bg ")).isEqualTo(OWNER);
        assertThat(this.accountEmails.limitKey("nobody@test.bg ")).isEqualTo("nobody@test.bg");
        assertThat(this.accountEmails.limitKey(null)).isNull();
        assertThat(this.accountEmails.limitKey(" ")).isBlank();
    }

    @Test
    void wrongPasswordsUnderOtherSpellingsAllCountForTheAccount() {
        final SignInAttemptListener listener = new SignInAttemptListener(this.limits, this.accountEmails);
        final List<String> five = List.of("ówner@test.bg", "òwner@test.bg", "öwner@test.bg", "ôwner@test.bg", "õwner@test.bg");

        for (int i = 0; i < five.size(); i++) {
            listener.onFailure(new AuthenticationFailureBadCredentialsEvent(
                    new UsernamePasswordAuthenticationToken(five.get(i), "Wrong123!"), new BadCredentialsException("no")));
            // From a different connection each time, so only the limit on the email can stop it.
        }

        for (String spelling : SPELLINGS) {
            assertThat(this.limits.isSignInBlocked(this.accountEmails.limitKey(spelling), "10.0.0.99"))
                    .as(spelling).isTrue();
        }
        assertThat(this.limits.isSignInBlocked(this.accountEmails.limitKey("nobody@test.bg"), "10.0.0.99")).isFalse();
    }

    @Test
    void forgotPasswordEmailsUnderOtherSpellingsAllCountForTheAccount() {
        final EmailService email = mock(EmailService.class);
        final PasswordResetServiceImpl resets = new PasswordResetServiceImpl(this.users, mock(PasswordEncoder.class),
                email, mock(UserSignOut.class), this.limits,
                mock(com.yourssincerelyjapan.repository.ConfirmationRepository.class));

        int ip = 1;
        for (String spelling : SPELLINGS) {
            resets.requestReset(spelling, "10.0.1." + ip++);
        }

        verify(email, times(3)).sendPasswordResetLink(eq("Owner"), eq(OWNER), anyString());
    }
}

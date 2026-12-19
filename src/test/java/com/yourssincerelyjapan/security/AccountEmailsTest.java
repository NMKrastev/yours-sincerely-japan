package com.yourssincerelyjapan.security;

import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.service.EmailService;
import com.yourssincerelyjapan.service.impl.PasswordResetServiceImpl;
import com.yourssincerelyjapan.user.AppUserDetailsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.event.AuthenticationFailureBadCredentialsEvent;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Live MySQL finds {@code owner@x.com} from {@code ówner@x.com} too. Such a spelling signs in to nothing, and it must
 * not share the account's pause, which would show that the account exists. "Forgot password" emails do count by the
 * account. The database here is a stand-in that finds the account by any of those spellings, as MySQL does.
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
    void aPlainEmailCountsAsTheAccountItFindsAndAnyOtherAsTyped() {
        assertThat(this.accountEmails.limitKey(" " + OWNER + " ")).isEqualTo(OWNER);
        assertThat(this.accountEmails.limitKey(" ówner@test.bg ")).isEqualTo("ówner@test.bg");
        assertThat(this.accountEmails.limitKey("nobody@test.bg ")).isEqualTo("nobody@test.bg");
        assertThat(this.accountEmails.limitKey(null)).isNull();
        assertThat(this.accountEmails.limitKey(" ")).isBlank();
    }

    @Test
    void anotherSpellingSignsInToNothing() {
        final AppUserDetailsService accounts = new AppUserDetailsService(this.users);
        this.owner.setPassword("x");
        this.owner.setRoles(List.of());

        assertThat(accounts.loadUserByUsername(OWNER).getUsername()).isEqualTo(OWNER);
        for (String spelling : SPELLINGS) {
            if (!spelling.equals(OWNER)) {
                assertThatThrownBy(() -> accounts.loadUserByUsername(spelling)).as(spelling)
                        .isInstanceOf(UsernameNotFoundException.class);
            }
        }
        // MySQL also skips characters nobody can see.
        assertThat(AccountEmails.isPlain("owner\u0001@test.bg")).isFalse();
    }

    @Test
    void thePauseOfAnAccountDoesNotShowUnderAnotherSpelling() {
        final SignInAttemptListener listener = new SignInAttemptListener(this.limits, this.accountEmails);
        for (int i = 0; i < 5; i++) {
            listener.onFailure(new AuthenticationFailureBadCredentialsEvent(
                    new UsernamePasswordAuthenticationToken(OWNER, "Wrong123!"), new BadCredentialsException("no")));
        }

        for (String spelling : SPELLINGS) {
            assertThat(this.limits.isSignInBlocked(this.accountEmails.limitKey(spelling), "10.0.0.99"))
                    .as(spelling).isEqualTo(spelling.equals(OWNER));
        }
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

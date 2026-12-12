package com.yourssincerelyjapan.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.rememberme.PersistentTokenRepository;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserSignOutTest {

    private final SessionRegistry registry = mock(SessionRegistry.class);
    private final PersistentTokenRepository tokens = mock(PersistentTokenRepository.class);
    private final UserSignOut signOut = new UserSignOut(registry, tokens);

    private final UserDetails anna = new User("anna@test.bg", "x", List.of());
    private final UserDetails other = new User("other@test.bg", "x", List.of());
    private final SessionInformation annaPhone = new SessionInformation(anna, "phone", new java.util.Date());
    private final SessionInformation annaLaptop = new SessionInformation(anna, "laptop", new java.util.Date());
    private final SessionInformation otherSession = new SessionInformation(other, "other", new java.util.Date());

    UserSignOutTest() {
        when(registry.getAllPrincipals()).thenReturn(List.of(anna, other));
        when(registry.getAllSessions(anna, false)).thenReturn(List.of(annaPhone, annaLaptop));
        when(registry.getAllSessions(other, false)).thenReturn(List.of(otherSession));
    }

    @Test
    void everywhereEndsAllTheUsersSessionsAndRememberedBrowsers() {
        signOut.everywhere("ANNA@test.bg");

        org.assertj.core.api.Assertions.assertThat(annaPhone.isExpired()).isTrue();
        org.assertj.core.api.Assertions.assertThat(annaLaptop.isExpired()).isTrue();
        org.assertj.core.api.Assertions.assertThat(otherSession.isExpired()).isFalse();
        verify(tokens).removeUserTokens("ANNA@test.bg");
        verify(tokens, never()).removeUserTokens("other@test.bg");
    }

    @Test
    void everywhereExceptKeepsTheCurrentSession() {
        signOut.everywhereExcept("anna@test.bg", "laptop");

        org.assertj.core.api.Assertions.assertThat(annaPhone.isExpired()).isTrue();
        org.assertj.core.api.Assertions.assertThat(annaLaptop.isExpired()).isFalse();
        verify(tokens).removeUserTokens("anna@test.bg");
    }
}

package com.yourssincerelyjapan.security;

import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.repository.UserRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class KnownBrowsersTest {

    private final UserRepository users = mock(UserRepository.class);
    private final KnownBrowsers knownBrowsers = new KnownBrowsers(this.users);
    private User ana;
    private User ben;

    @BeforeEach
    void setUp() {
        this.ana = member(7L, "ana@test.bg");
        this.ben = member(8L, "ben@test.bg");
    }

    private User member(Long id, String email) {
        final User user = User.builder().email(email).password("hash-" + id).build();
        ReflectionTestUtils.setField(user, "id", id);
        when(this.users.findById(id)).thenReturn(Optional.of(user));
        when(this.users.findByEmailIgnoreCase(email)).thenReturn(Optional.of(user));
        return user;
    }

    private Cookie remember(User user, boolean https) {
        final MockHttpServletRequest request = new MockHttpServletRequest();
        request.setSecure(https);
        final MockHttpServletResponse response = new MockHttpServletResponse();
        this.knownBrowsers.remember(user.getId(), request, response);
        return response.getCookies()[0];
    }

    private Optional<String> find(String email, Cookie... cookies) {
        final MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(cookies);
        return this.knownBrowsers.find(request, email);
    }

    @Test
    void overHttpsTheCookieIsSentOnlyOverHttps() {
        assertThat(remember(this.ana, true).getSecure()).isTrue();
        assertThat(remember(this.ana, false).getSecure()).isFalse();
    }

    @Test
    void twoAccountsInOneBrowserAreBothKnown() {
        final Cookie[] both = {remember(this.ana, true), remember(this.ben, true)};

        assertThat(find("ana@test.bg", both)).isPresent();
        assertThat(find("ben@test.bg", both)).isPresent();
        assertThat(find("ana@test.bg", both)).isNotEqualTo(find("ben@test.bg", both));
        assertThat(find("nobody@test.bg", both)).isEmpty();
    }

    @Test
    void anExpiredCookieDoesNotCountEvenWithARightSignature() {
        assertThat(find("ana@test.bg", signed(Instant.now().plusSeconds(60)))).isPresent();
        assertThat(find("ana@test.bg", signed(Instant.now().minusSeconds(1)))).isEmpty();
    }

    private Cookie signed(Instant expires) {
        final String text = "7.browser." + expires.getEpochSecond();
        return new Cookie("known-browser-7", text + "." + KnownBrowsers.sign(text, this.ana));
    }
}

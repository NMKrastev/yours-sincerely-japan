package com.yourssincerelyjapan.security;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.rememberme.InMemoryTokenRepositoryImpl;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

class KeepSignedInTest {

    private static final String MEMBER = "member@test.bg";

    private final InMemoryTokenRepositoryImpl tokens = new InMemoryTokenRepositoryImpl();
    private final TestClock clock = new TestClock();
    private KeepSignedIn keepSignedIn;
    private Cookie phone;
    private Cookie laptop;

    @BeforeEach
    void twoBrowsers() {
        final UserDetailsService members = name -> new User(name, "x", AuthorityUtils.createAuthorityList("ROLE_USER"));
        this.keepSignedIn = new KeepSignedIn("key", members, this.tokens, this.clock);
        this.keepSignedIn.setAlwaysRemember(true);
        this.phone = signIn();
        this.laptop = signIn();
    }

    @Test
    void theOldCookieCountsForAMinuteAndBringsTheNewOne() {
        final Cookie renewed = visit(this.phone);
        assertThat(renewed.getValue()).isNotEqualTo(this.phone.getValue());

        this.clock.now = this.clock.now.plus(KeepSignedIn.BOTH_COUNT).minusMillis(1);

        assertThat(visit(this.phone).getValue()).isEqualTo(renewed.getValue());
        assertThat(visit(renewed).getValue()).isEqualTo(renewed.getValue());
    }

    @Test
    void afterThatTheOldCookieForgetsAllBrowsersWithoutAnError() {
        final Cookie renewed = visit(this.phone);
        this.clock.now = this.clock.now.plus(KeepSignedIn.BOTH_COUNT);

        assertThat(visit(this.phone)).isNull();

        assertThat(visit(renewed)).isNull();
        assertThat(visit(this.laptop)).isNull();
    }

    @Test
    void aMadeUpTokenForgetsAllBrowsersEvenWithinTheMinute() {
        visit(this.phone);
        final String series = new String(java.util.Base64.getDecoder().decode(this.phone.getValue())).split(":")[0];
        final Cookie madeUp = new Cookie("remember-me", java.util.Base64.getEncoder().withoutPadding()
                .encodeToString((series + ":bWFkZS11cA%3D%3D").getBytes()));

        assertThat(visit(madeUp)).isNull();
        assertThat(visit(this.laptop)).isNull();
    }

    @Test
    void afterSigningOutTheOldCookieIsWorthNothing() {
        visit(this.phone);
        this.tokens.removeUserTokens(MEMBER);

        assertThat(visit(this.phone)).isNull();
    }

    @Test
    void laterVisitsStillChangeTheToken() {
        final Cookie first = visit(this.phone);
        this.clock.now = this.clock.now.plus(Duration.ofHours(1));

        assertThat(visit(first).getValue()).isNotEqualTo(first.getValue());
    }

    private Cookie signIn() {
        final MockHttpServletResponse response = new MockHttpServletResponse();
        this.keepSignedIn.loginSuccess(new MockHttpServletRequest(), response,
                new UsernamePasswordAuthenticationToken(MEMBER, "x", AuthorityUtils.createAuthorityList("ROLE_USER")));
        return response.getCookie("remember-me");
    }

    /** The cookie this visit brings back, or null if it wasn't signed in. */
    private Cookie visit(Cookie cookie) {
        final MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(cookie);
        final MockHttpServletResponse response = new MockHttpServletResponse();
        return this.keepSignedIn.autoLogin(request, response) == null ? null : response.getCookie("remember-me");
    }

    private static class TestClock extends Clock {

        private Instant now = Instant.now();

        @Override public Instant instant() { return this.now; }
        @Override public ZoneId getZone() { return ZoneId.of("UTC"); }
        @Override public Clock withZone(ZoneId zone) { return this; }
    }
}

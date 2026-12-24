package com.yourssincerelyjapan.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.rememberme.CookieTheftException;
import org.springframework.security.web.authentication.rememberme.PersistentRememberMeToken;
import org.springframework.security.web.authentication.rememberme.PersistentTokenBasedRememberMeServices;
import org.springframework.security.web.authentication.rememberme.PersistentTokenRepository;
import org.springframework.security.web.authentication.rememberme.RememberMeAuthenticationException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * "Keep me signed in" for browsers that ask for several things at once. Every automatic sign-in changes the token in
 * the cookie, and an old token normally means that somebody copied it: then all the member's browsers are forgotten.
 * But a page and its pictures, or two tabs, are asked for before the answer with the new cookie is back, so they
 * honestly bring the old one. For a minute after a change both tokens count, and the token doesn't change again.
 * <p>
 * The changes of the last minute are kept in memory: the site runs as one program.
 */
public class KeepSignedIn extends PersistentTokenBasedRememberMeServices {

    static final Duration BOTH_COUNT = Duration.ofMinutes(1);

    private static final Logger LOGGER = LoggerFactory.getLogger(KeepSignedIn.class);

    private final PersistentTokenRepository tokens;
    private final Clock clock;
    /** By series, which stands for one browser of one member. Guarded by this object's lock. */
    private final Map<String, Change> changes = new HashMap<>();

    private record Change(String before, Instant at) {
    }

    public KeepSignedIn(String key, UserDetailsService userDetailsService, PersistentTokenRepository tokens, Clock clock) {
        super(key, userDetailsService, tokens);
        this.tokens = tokens;
        this.clock = clock;
    }

    /**
     * One at a time: two requests that both read the token before either changed it would leave the browser and the
     * database with different ones. It happens once per visit, so nobody waits long.
     */
    @Override
    protected synchronized UserDetails processAutoLoginCookie(String[] cookie, HttpServletRequest request,
                                                              HttpServletResponse response) {

        final Instant now = this.clock.instant();
        this.changes.values().removeIf(change -> !now.isBefore(change.at().plus(BOTH_COUNT)));

        final Change change = cookie.length == 2 ? this.changes.get(cookie[0]) : null;
        if (change != null) {
            // Gone if the member signed out or changed the password in the meantime.
            final PersistentRememberMeToken token = this.tokens.getTokenForSeries(cookie[0]);
            if (token != null && (cookie[1].equals(token.getTokenValue()) || cookie[1].equals(change.before()))) {
                // The new cookie again: the answer that first brought it may never have arrived.
                this.setCookie(new String[] {token.getSeries(), token.getTokenValue()}, this.getTokenValiditySeconds(),
                        request, response);
                return this.getUserDetailsService().loadUserByUsername(token.getUsername());
            }
        }

        try {
            final UserDetails member = super.processAutoLoginCookie(cookie, request, response);
            this.changes.put(cookie[0], new Change(cookie[1], now));
            return member;
        } catch (CookieTheftException e) {
            // The tokens are deleted by now. Whoever this is goes on as a visitor, instead of seeing an error page.
            LOGGER.warn("An old \"keep me signed in\" cookie was used again, so its member has to sign in everywhere");
            throw new RememberMeAuthenticationException(e.getMessage());
        }
    }
}

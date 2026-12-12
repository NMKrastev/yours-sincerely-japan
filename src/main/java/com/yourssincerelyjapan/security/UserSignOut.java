package com.yourssincerelyjapan.security;

import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.rememberme.PersistentTokenRepository;
import org.springframework.stereotype.Component;

/**
 * Signs a user out of their devices: ends their sessions and forgets every "keep me signed in" browser.
 * Used after a password or email change, a password reset, and when an admin edits or deletes the user.
 */
@Component
public class UserSignOut {

    private final SessionRegistry sessionRegistry;
    private final PersistentTokenRepository rememberMeTokens;

    public UserSignOut(SessionRegistry sessionRegistry, PersistentTokenRepository rememberMeTokens) {
        this.sessionRegistry = sessionRegistry;
        this.rememberMeTokens = rememberMeTokens;
    }

    /** Signs the user out everywhere. */
    public void everywhere(String email) {
        this.everywhereExcept(email, null);
    }

    /**
     * Signs the user out everywhere except the given session (the one that made the change). Their
     * "keep me signed in" browsers are forgotten too, including this one's: it asks again next time.
     */
    public void everywhereExcept(String email, String keepSessionId) {

        for (Object principal : this.sessionRegistry.getAllPrincipals()) {
            if (principal instanceof UserDetails details && details.getUsername().equalsIgnoreCase(email)) {
                this.sessionRegistry.getAllSessions(details, false).stream()
                        .filter(session -> !session.getSessionId().equals(keepSessionId))
                        .forEach(SessionInformation::expireNow);
            }
        }

        this.rememberMeTokens.removeUserTokens(email);
    }
}

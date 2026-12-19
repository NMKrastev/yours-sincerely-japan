package com.yourssincerelyjapan.security;

import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.stereotype.Component;

/**
 * Takes a sign-in back out of the limits when its password was right, and clears the earlier wrong ones.
 * {@link SignInLimitFilter} counts every sign-in before its password is checked.
 * A browser that has signed in to the account before has its own count (see {@link KnownBrowsers}).
 */
@Component
public class SignInAttemptListener {

    private final AttemptLimits limits;

    public SignInAttemptListener(AttemptLimits limits) {
        this.limits = limits;
    }

    /** Only for the sign-in form: "keep me signed in" also ends here, but the filter never counted it. */
    @EventListener
    public void onSuccess(AuthenticationSuccessEvent event) {
        if (!(event.getAuthentication().getDetails() instanceof SignInDetails signIn)) {
            return;
        }
        if (signIn.getKnownBrowser() != null) {
            // Not the email's own count: that would give a stranger who is guessing a fresh set of tries.
            this.limits.signedInFromKnownBrowser(signIn.getKnownBrowser(), signIn.getRemoteAddress());
            return;
        }
        this.limits.signedIn(event.getAuthentication().getName(), signIn.getRemoteAddress());
    }
}

package com.yourssincerelyjapan.security;

import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AbstractAuthenticationFailureEvent;
import org.springframework.security.authentication.event.AuthenticationFailureBadCredentialsEvent;
import org.springframework.security.authentication.event.AuthenticationFailureDisabledEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.web.authentication.WebAuthenticationDetails;
import org.springframework.stereotype.Component;

/**
 * Counts wrong passwords for the sign-in limits, and clears an email's count when its owner signs in.
 * Wrong passwords count against the account the email finds, however it was spelled (see {@link AccountEmails}).
 * A browser that has signed in to the account before has its own count (see {@link KnownBrowsers}).
 */
@Component
public class SignInAttemptListener {

    private final AttemptLimits limits;
    private final AccountEmails accountEmails;

    public SignInAttemptListener(AttemptLimits limits, AccountEmails accountEmails) {
        this.limits = limits;
        this.accountEmails = accountEmails;
    }

    /** An unconfirmed account counts like a wrong password, or the limit would show which of the two it was. */
    @EventListener({AuthenticationFailureBadCredentialsEvent.class, AuthenticationFailureDisabledEvent.class})
    public void onFailure(AbstractAuthenticationFailureEvent event) {
        final Object details = event.getAuthentication().getDetails();
        final String ip = details instanceof WebAuthenticationDetails web ? web.getRemoteAddress() : null;
        if (details instanceof SignInDetails signIn && signIn.getKnownBrowser() != null) {
            this.limits.recordFailedSignInOfKnownBrowser(signIn.getKnownBrowser(), ip);
            return;
        }
        this.limits.recordFailedSignIn(this.accountEmails.limitKey(event.getAuthentication().getName()), ip);
    }

    @EventListener
    public void onSuccess(AuthenticationSuccessEvent event) {
        if (event.getAuthentication().getDetails() instanceof SignInDetails signIn && signIn.getKnownBrowser() != null) {
            // Not the email's own count: that would give a stranger who is guessing a fresh set of tries.
            this.limits.recordSuccessfulSignInOfKnownBrowser(signIn.getKnownBrowser());
            return;
        }
        this.limits.recordSuccessfulSignIn(event.getAuthentication().getName());
    }
}

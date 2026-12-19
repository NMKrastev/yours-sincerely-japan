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
        this.limits.recordFailedSignIn(this.accountEmails.limitKey(event.getAuthentication().getName()), ip);
    }

    @EventListener
    public void onSuccess(AuthenticationSuccessEvent event) {
        this.limits.recordSuccessfulSignIn(event.getAuthentication().getName());
    }
}

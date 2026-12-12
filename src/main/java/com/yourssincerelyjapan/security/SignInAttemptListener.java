package com.yourssincerelyjapan.security;

import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AuthenticationFailureBadCredentialsEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.web.authentication.WebAuthenticationDetails;
import org.springframework.stereotype.Component;

/** Counts wrong passwords for the sign-in limits, and clears an email's count when its owner signs in. */
@Component
public class SignInAttemptListener {

    private final AttemptLimits limits;

    public SignInAttemptListener(AttemptLimits limits) {
        this.limits = limits;
    }

    @EventListener
    public void onFailure(AuthenticationFailureBadCredentialsEvent event) {
        final Object details = event.getAuthentication().getDetails();
        final String ip = details instanceof WebAuthenticationDetails web ? web.getRemoteAddress() : null;
        this.limits.recordFailedSignIn(event.getAuthentication().getName(), ip);
    }

    @EventListener
    public void onSuccess(AuthenticationSuccessEvent event) {
        this.limits.recordSuccessfulSignIn(event.getAuthentication().getName());
    }
}

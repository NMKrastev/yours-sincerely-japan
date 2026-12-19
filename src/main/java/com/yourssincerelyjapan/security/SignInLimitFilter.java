package com.yourssincerelyjapan.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Counts every sign-in before its password is checked. When the email or the IP address has had too many wrong
 * passwords recently, it stops there and shows the sign-in page with a "try again later" message instead.
 * <p>
 * A browser that has signed in to the account before is stopped only by its own wrong passwords.
 * <p>
 * It recognises the sign-in address with the same matcher builder Spring's own sign-in uses, so an address
 * written another way (such as {@code /users/%6cogin}) can't reach the password check without passing here,
 * and a later change to how addresses are matched changes both together.
 */
public class SignInLimitFilter extends OncePerRequestFilter {

    public static final String TOO_MANY_ATTEMPTS = "tooManyAttempts";

    private final AttemptLimits limits;
    private final AccountEmails accountEmails;
    private final KnownBrowsers knownBrowsers;
    private final RequestMatcher signIn;
    private final String loginErrorUrl;

    public SignInLimitFilter(AttemptLimits limits, AccountEmails accountEmails, KnownBrowsers knownBrowsers,
                             PathPatternRequestMatcher.Builder paths, String loginUrl, String loginErrorUrl) {
        this.limits = limits;
        this.accountEmails = accountEmails;
        this.knownBrowsers = knownBrowsers;
        this.signIn = paths.matcher(HttpMethod.POST, loginUrl);
        this.loginErrorUrl = loginErrorUrl;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        if (this.signIn.matches(request) && !mayTry(request)) {
            request.setAttribute(TOO_MANY_ATTEMPTS, true);
            request.getRequestDispatcher(this.loginErrorUrl).forward(request, response);
            return;
        }

        chain.doFilter(request, response);
    }

    private boolean mayTry(HttpServletRequest request) {
        final String email = request.getParameter("email");
        return this.knownBrowsers.find(request, email)
                .map(browser -> this.limits.trySignInOfKnownBrowser(browser, request.getRemoteAddr()))
                .orElseGet(() -> this.limits.trySignIn(this.accountEmails.limitKey(email), request.getRemoteAddr()));
    }
}

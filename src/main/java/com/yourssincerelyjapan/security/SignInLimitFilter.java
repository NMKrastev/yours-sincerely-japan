package com.yourssincerelyjapan.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Stops a sign-in before the password is checked when the email or the IP address has had too many wrong
 * passwords recently, and shows the sign-in page with a "try again later" message instead.
 */
public class SignInLimitFilter extends OncePerRequestFilter {

    public static final String TOO_MANY_ATTEMPTS = "tooManyAttempts";

    private final AttemptLimits limits;
    private final String loginUrl;
    private final String loginErrorUrl;

    public SignInLimitFilter(AttemptLimits limits, String loginUrl, String loginErrorUrl) {
        this.limits = limits;
        this.loginUrl = loginUrl;
        this.loginErrorUrl = loginErrorUrl;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        if ("POST".equals(request.getMethod())
                && this.loginUrl.equals(pathOf(request))
                && this.limits.isSignInBlocked(request.getParameter("email"), request.getRemoteAddr())) {
            request.setAttribute(TOO_MANY_ATTEMPTS, true);
            request.getRequestDispatcher(this.loginErrorUrl).forward(request, response);
            return;
        }

        chain.doFilter(request, response);
    }

    private static String pathOf(HttpServletRequest request) {
        final String uri = request.getRequestURI();
        final String context = request.getContextPath();
        return context != null && !context.isEmpty() && uri.startsWith(context) ? uri.substring(context.length()) : uri;
    }
}

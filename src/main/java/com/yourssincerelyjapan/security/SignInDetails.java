package com.yourssincerelyjapan.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.web.authentication.WebAuthenticationDetails;

/** Where a sign-in came from: the IP address, as Spring keeps it, and the known browser if it is one. */
public class SignInDetails extends WebAuthenticationDetails {

    private static final long serialVersionUID = 1L;

    private final String knownBrowser;

    public SignInDetails(HttpServletRequest request, String knownBrowser) {
        super(request);
        this.knownBrowser = knownBrowser;
    }

    /** The key to count this browser's wrong passwords by, or null if it never signed in to this account. */
    public String getKnownBrowser() {
        return this.knownBrowser;
    }
}

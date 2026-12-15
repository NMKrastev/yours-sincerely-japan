package com.yourssincerelyjapan.security;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.util.ServletRequestPathUtils;

import java.io.IOException;

/**
 * What a visitor who isn't signed in gets for a page that needs signing in.
 * <p>
 * If the address is a real page, they go to the sign-in page, as before. If no page has that address (a typo, an
 * old link), they get the "page not found" page instead: sending them to sign in would only confuse them, and
 * search engines should hear "not found", not a redirect.
 */
public class NotFoundOrSignIn implements AuthenticationEntryPoint {

    private final ObjectProvider<RequestMappingHandlerMapping> pages;
    private final AuthenticationEntryPoint signIn;

    public NotFoundOrSignIn(ObjectProvider<RequestMappingHandlerMapping> pages, String loginUrl) {
        this.pages = pages;
        this.signIn = new LoginUrlAuthenticationEntryPoint(loginUrl);
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException reason)
            throws IOException, ServletException {

        if (isAPage(request)) {
            this.signIn.commence(request, response, reason);
        } else {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
        }
    }

    private boolean isAPage(HttpServletRequest request) {
        // Page lookups read a parsed path, which the dispatcher normally prepares; security runs before it.
        final boolean parsedHere = !ServletRequestPathUtils.hasParsedRequestPath(request);
        if (parsedHere) {
            ServletRequestPathUtils.parseAndCache(request);
        }
        try {
            return this.pages.getObject().getHandler(request) != null;
        } catch (Exception e) {
            // The address exists but not for this method or these parameters: it is still a page.
            return true;
        } finally {
            if (parsedHere) {
                ServletRequestPathUtils.clearParsedRequestPath(request);
            }
        }
    }
}

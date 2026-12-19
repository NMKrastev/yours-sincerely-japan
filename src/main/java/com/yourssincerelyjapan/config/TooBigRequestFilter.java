package com.yourssincerelyjapan.config;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Part;
import org.apache.tomcat.util.http.InvalidParameterException;
import org.springframework.boot.servlet.filter.OrderedHiddenHttpMethodFilter;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collection;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;

/**
 * Somebody who sends a photo or a text over the limit gets a page that says so. Tomcat refuses to read such a form each
 * time it is asked to, also while the error page is being made, so they used to get its own bare page instead.
 */
@Component
@Order(OrderedHiddenHttpMethodFilter.DEFAULT_ORDER - 1) // before the first filter that reads the form
public class TooBigRequestFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (request.getDispatcherType() == DispatcherType.ERROR) {
            chain.doFilter(problem(request) == 0 ? request : new WithoutForm(request), response);
            return;
        }
        final int problem = "POST".equals(request.getMethod()) ? problem(request) : 0;
        if (problem != 0) {
            refuse(response, problem);
            return;
        }
        try {
            chain.doFilter(request, response);
        } catch (InvalidParameterException e) {
            if (response.isCommitted()) {
                throw e;
            }
            refuse(response, e.getErrorCode());
        }
    }

    /** This comes before Spring Security, which would have told the browser what the page may do. */
    private static void refuse(HttpServletResponse response, int status) throws IOException {
        response.setHeader("Content-Security-Policy", BrowserRules.CONTENT_SECURITY_POLICY);
        response.setHeader("Permissions-Policy", BrowserRules.PERMISSIONS_POLICY);
        response.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("X-Frame-Options", "DENY");
        response.setHeader("Cache-Control", "no-store");
        response.sendError(status);
    }

    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return false;
    }

    /** The status to answer with when Tomcat refuses to read the form, or 0 when it can be read. */
    private static int problem(HttpServletRequest request) {
        try {
            request.getParameterMap();
            return 0;
        } catch (InvalidParameterException e) {
            return e.getErrorCode();
        } catch (IllegalStateException e) {
            // Too much text in a form that can also carry photos.
            return HttpStatus.CONTENT_TOO_LARGE.value();
        }
    }

    /** The request as if no form had been sent with it. */
    private static final class WithoutForm extends HttpServletRequestWrapper {

        private WithoutForm(HttpServletRequest request) {
            super(request);
        }

        @Override
        public String getContentType() {
            return null;
        }

        @Override
        public String getParameter(String name) {
            return null;
        }

        @Override
        public String[] getParameterValues(String name) {
            return null;
        }

        @Override
        public Enumeration<String> getParameterNames() {
            return Collections.emptyEnumeration();
        }

        @Override
        public Map<String, String[]> getParameterMap() {
            return Map.of();
        }

        @Override
        public Collection<Part> getParts() {
            return List.of();
        }

        @Override
        public Part getPart(String name) {
            return null;
        }
    }
}

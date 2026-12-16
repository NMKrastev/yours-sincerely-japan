package com.yourssincerelyjapan.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Tells browsers how long they may keep the site's own files (styles, scripts, fonts, pictures, icons).
 * <p>
 * Pages link them with an address that carries a fingerprint of the file's content, such as
 * {@code /css/base-3f2a9c....css} (see spring.web.resources.chain in application.properties). Such an address
 * always means the same bytes, so browsers may keep it for a year: when a file changes, its address changes.
 * Addresses without a fingerprint (asked for by a script, or by another site) may be kept for an hour.
 * <p>
 * Without this, Spring Security marks every answer "don't store", and browsers download every file again on
 * every page. Pages themselves still get that "don't store" marking.
 */
@Component
public class StaticFileCaching extends OncePerRequestFilter {

    static final String KEEP_A_YEAR = "max-age=31536000, public, immutable";
    static final String KEEP_AN_HOUR = "max-age=3600, public";

    private static final List<String> STATIC_FOLDERS = List.of("/css/", "/js/", "/fonts/", "/images/", "/favicon/");
    /** Browsers and search engines ask for this address on their own, without a link in the page. */
    private static final String ICON = "/favicon.ico";
    /** The fingerprint Spring adds before the extension: a dash and 32 hex characters (an MD5). */
    private static final Pattern FINGERPRINT = Pattern.compile("-[0-9a-f]{32}\\.[A-Za-z0-9]+$");

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        final String path = request.getRequestURI().substring(request.getContextPath().length());
        return !path.equals(ICON) && STATIC_FOLDERS.stream().noneMatch(path::startsWith);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        final String path = request.getRequestURI();
        response.setHeader(HttpHeaders.CACHE_CONTROL, FINGERPRINT.matcher(path).find() ? KEEP_A_YEAR : KEEP_AN_HOUR);
        chain.doFilter(request, response);
    }
}

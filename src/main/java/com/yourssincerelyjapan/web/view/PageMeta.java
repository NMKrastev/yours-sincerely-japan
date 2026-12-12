package com.yourssincerelyjapan.web.view;

import com.yourssincerelyjapan.config.SiteConfiguration;
import com.yourssincerelyjapan.utils.EmailUtils;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Values for the page head (title, description, share previews), used from
 * fragments/head.html as {@code ${@pageMeta...}}.
 */
@Component("pageMeta")
public class PageMeta {

    public static final String SITE_NAME = "Yours sincerely, Japan";
    public static final String DEFAULT_DESCRIPTION = "Stories, tips and dreams about Japan, shared by travellers "
            + "and everyone who longs to go. Read them, and share your own.";
    public static final String DEFAULT_IMAGE = "/images/header.jpg";
    private static final int EXCERPT_LENGTH = 160;

    private final SiteConfiguration siteConfiguration;

    public PageMeta(SiteConfiguration siteConfiguration) {
        this.siteConfiguration = siteConfiguration;
    }

    public String title(String pageTitle) {
        return pageTitle == null || pageTitle.isBlank() ? SITE_NAME + " · Share your Japan" : pageTitle + " · " + SITE_NAME;
    }

    /** The page's address on the public site, without query parameters. */
    public String canonicalUrl() {
        final ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        final String path = attributes == null ? "/" : pathOf(attributes.getRequest());
        return absolute(path);
    }

    /** Makes a site path absolute, as share previews require (e.g. /media/articles/5). */
    public String absolute(String path) {
        final String siteUrl = EmailUtils.siteUrl(this.siteConfiguration.getBaseUrl());
        if (path == null || path.isBlank()) {
            return siteUrl + DEFAULT_IMAGE;
        }
        if (path.startsWith("http://") || path.startsWith("https://")) {
            return path;
        }
        return siteUrl + (path.startsWith("/") ? path : "/" + path);
    }

    /** First ~160 characters of a text on one line, cut at a word boundary. */
    public String excerpt(String text) {
        if (text == null || text.isBlank()) {
            return DEFAULT_DESCRIPTION;
        }
        final String flat = text.replaceAll("\\s+", " ").trim();
        if (flat.length() <= EXCERPT_LENGTH) {
            return flat;
        }
        final int cut = flat.lastIndexOf(' ', EXCERPT_LENGTH - 1);
        return flat.substring(0, cut > EXCERPT_LENGTH / 2 ? cut : EXCERPT_LENGTH - 1) + "…";
    }

    private static String pathOf(HttpServletRequest request) {
        final String uri = request.getRequestURI();
        final String context = request.getContextPath();
        return context != null && !context.isEmpty() && uri.startsWith(context) ? uri.substring(context.length()) : uri;
    }
}

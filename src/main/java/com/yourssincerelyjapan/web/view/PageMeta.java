package com.yourssincerelyjapan.web.view;

import com.yourssincerelyjapan.config.SiteConfiguration;
import com.yourssincerelyjapan.model.dto.PictureDimensionsDTO;
import com.yourssincerelyjapan.utils.EmailUtils;
import com.yourssincerelyjapan.utils.FormText;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Locale;
import java.util.Map;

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
    static final PictureDimensionsDTO DEFAULT_IMAGE_SIZE = new PictureDimensionsDTO(1920, 1280);
    private static final int EXCERPT_LENGTH = 160;
    private static final String STORY_LISTS = "/dreams|/(categories|places|tags)/.+";

    private static final Map<String, String> CATEGORY_DESCRIPTIONS = Map.of(
            "TRAVEL", "Trips through Japan: places, routes and small moments, from Hokkaido to Okinawa.",
            "CARS", "Cars and driving in Japan: road trips, rented cars, and the cars people fall in love with.",
            "TIPS", "Tips for a trip to Japan: what to book, what to bring, and what is good to know before you go.",
            "GUIDES", "How things work in Japan, explained simply: trains, places, customs and planning a trip.",
            "FOOD", "What to eat in Japan and where, from station lunch boxes to a bowl of ramen you won't forget.",
            "LIFE", "Everyday life in Japan: the habits, the sounds and the small surprises.",
            "WORK", "Working in Japan: finding a job, the office, and what it is really like.");

    private final SiteConfiguration siteConfiguration;

    public PageMeta(SiteConfiguration siteConfiguration) {
        this.siteConfiguration = siteConfiguration;
    }

    public String title(String pageTitle) {
        return pageTitle == null || pageTitle.isBlank() ? SITE_NAME + " · Travel stories and tips" : pageTitle + " · " + SITE_NAME;
    }

    /** A category's title in search results, where its name alone says too little. */
    public String categoryTitle(String category) {
        return switch (category.toUpperCase(Locale.ROOT)) {
            case "TIPS" -> "Tips for Japan";
            case "GUIDES" -> "Guides to Japan";
            default -> category.substring(0, 1).toUpperCase(Locale.ROOT) + category.substring(1).toLowerCase(Locale.ROOT)
                    + " in Japan";
        };
    }

    public String categoryDescription(String category) {
        return CATEGORY_DESCRIPTIONS.get(category.toUpperCase(Locale.ROOT));
    }

    /** The page's address on the public site. Of its query parameters, only the page of a list of stories makes another page. */
    public String canonicalUrl() {
        final ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            return absolute("/");
        }
        final String path = pathOf(attributes.getRequest());
        final String page = attributes.getRequest().getParameter("page");
        final boolean laterPage = page != null && page.matches("[1-9]\\d{0,5}") && path.matches(STORY_LISTS);
        return absolute(path) + (laterPage ? "?page=" + page : "");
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

    /** The size of the picture in share previews, or null if the page doesn't know it. */
    public PictureDimensionsDTO imageSize(String image, PictureDimensionsDTO size) {
        return image == null || image.isBlank() ? DEFAULT_IMAGE_SIZE : size;
    }

    /** First ~160 characters of a text on one line, cut at a word boundary. */
    public String excerpt(String text) {
        if (text == null || text.isBlank()) {
            return DEFAULT_DESCRIPTION;
        }
        // Tidying the start is enough, a story can be long.
        final String flat = FormText.start(text.strip(), 10 * EXCERPT_LENGTH).replaceAll("\\s+", " ").trim();
        if (flat.length() <= EXCERPT_LENGTH) {
            return flat;
        }
        final int cut = flat.lastIndexOf(' ', EXCERPT_LENGTH - 1);
        return FormText.start(flat, cut > EXCERPT_LENGTH / 2 ? cut : EXCERPT_LENGTH - 1) + "…";
    }

    private static String pathOf(HttpServletRequest request) {
        final String uri = request.getRequestURI();
        final String context = request.getContextPath();
        return context != null && !context.isEmpty() && uri.startsWith(context) ? uri.substring(context.length()) : uri;
    }
}

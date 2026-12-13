package com.yourssincerelyjapan.web.view;

import com.yourssincerelyjapan.model.dto.index.GetArticleDTO;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What a page is about, in the form search engines read (schema.org, as JSON-LD), used from templates as
 * {@code ${@structuredData...}}. Readers don't see it.
 */
@Component("structuredData")
public class StructuredData {

    /** The site's own accounts, the same ones as in the footer. */
    private static final List<String> ACCOUNTS = List.of(
            "https://www.facebook.com/YoursSincerelyJapan",
            "https://www.instagram.com/yourssincerelyjapan/",
            "https://x.com/YoursJapan");

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final PageMeta pageMeta;

    public StructuredData(PageMeta pageMeta) {

        this.pageMeta = pageMeta;
    }

    /** Tells search engines the site's name, its logo and which social accounts belong to it. */
    public String site() {

        return json(thing("WebSite", Map.of(
                "name", PageMeta.SITE_NAME,
                "url", this.pageMeta.absolute("/"),
                "publisher", Map.of("@type", "Organization",
                        "name", PageMeta.SITE_NAME,
                        "url", this.pageMeta.absolute("/"),
                        "logo", this.pageMeta.absolute("/favicon/android-chrome-512x512.png"),
                        "sameAs", ACCOUNTS))));
    }

    /** @param image the path of its first photo, or null */
    public String story(GetArticleDTO story, String image) {

        final Map<String, Object> values = new LinkedHashMap<>();
        values.put("headline", story.getTitle());
        values.put("description", this.pageMeta.excerpt(story.getContent()));
        values.put("datePublished", moment(story.getCreatedOn()));
        if (story.getModifiedOn() != null) {
            values.put("dateModified", moment(story.getModifiedOn()));
        }
        if (image != null) {
            values.put("image", this.pageMeta.absolute(image));
        }
        if (story.getUser() != null) {
            values.put("author", Map.of("@type", "Person",
                    "name", story.getUser().getFullName(),
                    "url", this.pageMeta.absolute("/members/" + story.getUser().getId())));
        }
        if (story.getPlace() != null) {
            values.put("contentLocation", Map.of("@type", "Place", "name", story.getPlace().getLabel() + ", Japan"));
        }
        values.put("mainEntityOfPage", this.pageMeta.absolute("/articles/single-article/" + story.getId()));

        return json(thing("BlogPosting", values));
    }

    private static Map<String, Object> thing(String type, Map<String, Object> values) {

        final Map<String, Object> thing = new LinkedHashMap<>();
        thing.put("@context", "https://schema.org");
        thing.put("@type", type);
        thing.putAll(values);
        return thing;
    }

    /** Stories keep the server's local time, and search engines want to know the time zone. */
    private static String moment(LocalDateTime time) {

        return DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(
                time.truncatedTo(ChronoUnit.SECONDS).atZone(ZoneId.systemDefault()));
    }

    /** Members write parts of this, so nothing in it may end the script element it stands in. */
    private static String json(Map<String, Object> thing) {

        return JSON.writeValueAsString(thing)
                .replace("<", "\\u003c").replace(">", "\\u003e").replace("&", "\\u0026");
    }
}

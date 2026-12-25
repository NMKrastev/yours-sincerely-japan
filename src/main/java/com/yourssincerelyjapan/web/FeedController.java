package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.dto.index.GetArticleDTO;
import com.yourssincerelyjapan.model.dto.index.GetCategoryNameDTO;
import com.yourssincerelyjapan.service.ArticleService;
import com.yourssincerelyjapan.web.view.PageMeta;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The RSS feed of the newest stories, for feed readers and for tools that post new stories to social media.
 * Each story has its title, address, a short summary, its categories, its date and its cover photo.
 */
@RestController
public class FeedController {

    public static final String PATH = "/feed.xml";
    static final MediaType RSS = MediaType.parseMediaType("application/rss+xml;charset=UTF-8");
    /** Characters that XML doesn't allow, such as an invisible one pasted from a text editor. */
    private static final Pattern NOT_XML = Pattern.compile("[^\\t\\n\\r\\x{20}-\\x{D7FF}\\x{E000}-\\x{FFFD}\\x{10000}-\\x{10FFFF}]");

    private final ArticleService articleService;
    private final PageMeta pageMeta;

    public FeedController(ArticleService articleService, PageMeta pageMeta) {
        this.articleService = articleService;
        this.pageMeta = pageMeta;
    }

    @GetMapping(PATH)
    public ResponseEntity<String> feed() {

        final List<GetArticleDTO> stories = this.articleService.findFeedStories();
        final StringBuilder xml = new StringBuilder("""
                <?xml version="1.0" encoding="UTF-8"?>
                <rss version="2.0" xmlns:atom="http://www.w3.org/2005/Atom" xmlns:media="http://search.yahoo.com/mrss/">
                <channel>
                """);
        line(xml, "title", PageMeta.SITE_NAME);
        line(xml, "link", this.pageMeta.absolute("/"));
        line(xml, "description", PageMeta.DEFAULT_DESCRIPTION);
        line(xml, "language", "en");
        xml.append("<atom:link href=\"").append(escape(this.pageMeta.absolute(PATH)))
                .append("\" rel=\"self\" type=\"application/rss+xml\"/>\n");
        if (!stories.isEmpty()) {
            line(xml, "lastBuildDate", rfc1123(stories.get(0).getCreatedOn()));
        }
        for (final GetArticleDTO story : stories) {
            final String link = this.pageMeta.absolute("/articles/single-article/" + story.getId());
            xml.append("<item>\n");
            line(xml, "title", story.getTitle());
            line(xml, "link", link);
            xml.append("<guid isPermaLink=\"true\">").append(escape(link)).append("</guid>\n");
            line(xml, "description", this.pageMeta.excerpt(story.getContent()));
            line(xml, "pubDate", rfc1123(story.getCreatedOn()));
            if (story.getCategories() != null) {
                story.getCategories().stream().map(GetCategoryNameDTO::getName)
                        .forEach(category -> line(xml, "category", StringUtils.capitalize(category.toLowerCase(Locale.ROOT))));
            }
            if (story.getPictures() != null && !story.getPictures().isEmpty()) {
                xml.append("<media:content url=\"")
                        .append(escape(this.pageMeta.absolute("/media/articles/" + story.getPictures().get(0).getId())))
                        .append("\" medium=\"image\"/>\n");
            }
            xml.append("</item>\n");
        }
        xml.append("</channel>\n</rss>\n");

        return ResponseEntity.ok()
                .contentType(RSS)
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(15)).cachePublic())
                .body(xml.toString());
    }

    private static void line(StringBuilder xml, String tag, Object value) {
        xml.append('<').append(tag).append('>').append(escape(String.valueOf(value))).append("</").append(tag).append(">\n");
    }

    private static String rfc1123(LocalDateTime time) {
        return DateTimeFormatter.RFC_1123_DATE_TIME.format(time.atZone(ZoneId.systemDefault()));
    }

    /** Without them: one of them anywhere would make the whole feed unreadable. */
    static String escape(String text) {
        // Word's line break (a vertical tab) becomes a space, so it doesn't join two words.
        return NOT_XML.matcher(text.replace('\u000B', ' ')).replaceAll("").replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }
}

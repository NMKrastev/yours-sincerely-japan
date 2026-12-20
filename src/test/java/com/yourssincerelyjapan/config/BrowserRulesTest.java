package com.yourssincerelyjapan.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

@SpringBootTest
@AutoConfigureMockMvc
class BrowserRulesTest {

    private static final Pattern COMMENT = Pattern.compile("<!--.*?-->", Pattern.DOTALL);

    /** What the browser would block: a script without a file (data for search engines is fine), or style and on... attributes. */
    private static final Pattern BLOCKED = Pattern.compile(
            "<script(?![^>]*(src=|application/ld\\+json))[^>]*>|<style|\\s(th:)?style=|\\son[a-z]+=\"|javascript:");

    @Autowired private MockMvc mockMvc;

    @Test
    void everyPageTellsTheBrowserWhatItMayDo() throws Exception {
        for (final String page : List.of("/", "/users/login", "/robots.txt")) {
            this.mockMvc.perform(get(page))
                    .andExpect(header().string("Content-Security-Policy", BrowserRules.CONTENT_SECURITY_POLICY))
                    .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                    .andExpect(header().string("Permissions-Policy", BrowserRules.PERMISSIONS_POLICY))
                    .andExpect(header().string("X-Frame-Options", "DENY"))
                    .andExpect(header().string("X-Content-Type-Options", "nosniff"));
        }
    }

    @Test
    void scriptsInsidePagesAreNotAllowed() {
        assertThat(BrowserRules.CONTENT_SECURITY_POLICY).doesNotContain("unsafe-inline", "unsafe-eval");
    }

    @Test
    void noPageHasCodeTheBrowserWouldBlock() throws IOException {
        final List<String> blocked = new ArrayList<>();
        for (final Resource page : new PathMatchingResourcePatternResolver().getResources("classpath:/templates/**/*.html")) {
            if (page.getURL().getPath().contains("/emails/")) {
                continue;
            }
            final String html = COMMENT.matcher(page.getContentAsString(StandardCharsets.UTF_8)).replaceAll("");
            BLOCKED.matcher(html).results().forEach(found -> blocked.add(page.getFilename() + ": " + found.group()));
        }

        assertThat(blocked).isEmpty();
    }

    /** Only Google's robot check on the sign-up and contact forms comes from another site. */
    @Test
    void pagesLoadNoScriptsOrStylesFromOtherSites() throws IOException {
        final Pattern outside = Pattern.compile("<(script|link rel=\"(stylesheet|preconnect)\")[^>]*https?://[^>]*>");
        final List<String> found = new ArrayList<>();
        for (final Resource page : new PathMatchingResourcePatternResolver().getResources("classpath:/templates/**/*.html")) {
            outside.matcher(page.getContentAsString(StandardCharsets.UTF_8)).results().map(MatchResult::group)
                    .filter(tag -> !tag.contains("https://www.google.com/recaptcha/"))
                    .forEach(tag -> found.add(page.getFilename() + ": " + tag));
        }

        assertThat(found).isEmpty();
    }

    /** Every font comes from this site, so visitors' browsers don't contact Google Fonts. */
    @Test
    void everyFontComesFromThisSite() throws IOException {
        assertThat(BrowserRules.CONTENT_SECURITY_POLICY).contains("font-src 'self';");
        final Pattern fontUrl = Pattern.compile("url\\(([^)]+\\.woff2)\\)");
        final List<String> missing = new ArrayList<>();
        int fonts = 0;
        for (final Resource css : new PathMatchingResourcePatternResolver().getResources("classpath:/static/css/*.css")) {
            final String text = css.getContentAsString(StandardCharsets.UTF_8);
            assertThat(text).as(css.getFilename()).doesNotContain("fonts.gstatic.com", "fonts.googleapis.com");
            for (final MatchResult url : fontUrl.matcher(text).results().toList()) {
                fonts++;
                final String path = url.group(1).replace("../", "static/");
                if (!new org.springframework.core.io.ClassPathResource(path).exists()) {
                    missing.add(css.getFilename() + ": " + url.group(1));
                }
            }
        }

        assertThat(fonts).isPositive();
        assertThat(missing).isEmpty();
    }
}

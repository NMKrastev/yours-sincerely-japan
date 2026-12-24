package com.yourssincerelyjapan.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class StaticFileCachingTest {

    private static final Pattern FINGERPRINTED = Pattern.compile("(/(css|js|favicon)/[a-z0-9-]+-[0-9a-f]{32}\\.(css|js|png))\"");

    @Autowired private MockMvc mockMvc;

    private String firstLink(String html, String folder) {
        final Matcher found = FINGERPRINTED.matcher(html);
        while (found.find()) {
            if (found.group(2).equals(folder)) {
                return found.group(1);
            }
        }
        throw new AssertionError("No fingerprinted /" + folder + "/ link in the page");
    }

    @Test
    void pagesLinkTheirFilesWithAFingerprintAndBrowsersMayKeepThoseForAYear() throws Exception {
        final String home = this.mockMvc.perform(get("/")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(home).doesNotContain("href=\"/css/base.css\"", "src=\"/js/theme.js\"");
        for (final String folder : new String[] {"css", "js", "favicon"}) {
            this.mockMvc.perform(get(firstLink(home, folder)))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", StaticFileCaching.KEEP_A_YEAR));
        }
    }

    @Test
    void filesAskedForWithoutAFingerprintAreKeptForAnHour() throws Exception {
        this.mockMvc.perform(get("/css/base.css"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", StaticFileCaching.KEEP_AN_HOUR));
        this.mockMvc.perform(get("/images/news.svg"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", StaticFileCaching.KEEP_AN_HOUR));
    }

    /** Google wants an icon of more than 48 pixels on the home page; others ask for /favicon.ico without a link. */
    @Test
    void searchEnginesFindTheIcon() throws Exception {
        final String home = this.mockMvc.perform(get("/")).andReturn().getResponse().getContentAsString();
        final Matcher link = Pattern.compile("<link rel=\"icon\"[^>]*sizes=\"192x192\" href=\"([^\"]+)\"").matcher(home);
        assertThat(link.find()).isTrue();

        final byte[] icon = this.mockMvc.perform(get(link.group(1))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        final BufferedImage picture = ImageIO.read(new ByteArrayInputStream(icon));
        assertThat(picture.getWidth()).isEqualTo(192);
        assertThat(picture.getHeight()).isEqualTo(192);

        this.mockMvc.perform(get("/favicon.ico"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", StaticFileCaching.KEEP_AN_HOUR));
    }

    @Test
    void pagesAreStillNeverStored() throws Exception {
        this.mockMvc.perform(get("/"))
                .andExpect(header().string("Cache-Control", containsString("no-store")));
    }

    @Test
    void theSeasonPhotoAndTheGuidePhotosAreFingerprintedToo() throws Exception {
        this.mockMvc.perform(get("/"))
                .andExpect(content().string(org.hamcrest.Matchers.matchesPattern(
                        "(?s).*/images/postcard-[a-z]+-[0-9a-f]{32}\\.jpg.*")));
        this.mockMvc.perform(get("/japan/history"))
                .andExpect(content().string(org.hamcrest.Matchers.matchesPattern(
                        "(?s).*/images/guide-himeji-[0-9a-f]{32}\\.jpg.*")));
    }

    /** Every file in the two font stylesheets is there, and is asked for with a fingerprint. */
    @ParameterizedTest
    @ValueSource(strings = {"fonts", "fonts-japanese"})
    void theFontsComeFromOurOwnSite(String stylesheet) throws Exception {
        final String home = this.mockMvc.perform(get("/")).andReturn().getResponse().getContentAsString();
        final Matcher link = Pattern.compile("/css/" + stylesheet + "-[0-9a-f]{32}\\.css").matcher(home);
        assertThat(link.find()).isTrue();

        final String css = this.mockMvc.perform(get(link.group())).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        final List<String> fonts = Pattern.compile("url\\((/fonts/[^)]+)\\)").matcher(css).results()
                .map(found -> found.group(1)).toList();
        assertThat(fonts).hasSize(css.split("@font-face", -1).length - 1).isNotEmpty();
        for (final String font : fonts) {
            this.mockMvc.perform(get(font))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Type", "font/woff2"))
                    .andExpect(header().string("Cache-Control", StaticFileCaching.KEEP_A_YEAR));
        }
    }
}

package com.yourssincerelyjapan.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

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
}

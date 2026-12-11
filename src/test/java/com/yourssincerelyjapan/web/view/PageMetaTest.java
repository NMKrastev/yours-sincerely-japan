package com.yourssincerelyjapan.web.view;

import com.yourssincerelyjapan.config.SiteConfiguration;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PageMetaTest {

    private final PageMeta meta;

    PageMetaTest() {
        SiteConfiguration site = new SiteConfiguration();
        site.setBaseUrl("https://yourssincerelyjapan.com/");
        meta = new PageMeta(site);
    }

    @Test
    void titlesNameThePageAndTheSite() {
        assertThat(meta.title("About")).isEqualTo("About · Yours sincerely, Japan");
        assertThat(meta.title(null)).isEqualTo("Yours sincerely, Japan · Share your Japan");
    }

    @Test
    void pathsBecomeAbsoluteForSharePreviews() {
        assertThat(meta.absolute("/media/articles/5")).isEqualTo("https://yourssincerelyjapan.com/media/articles/5");
        assertThat(meta.absolute(null)).isEqualTo("https://yourssincerelyjapan.com/images/header.jpg");
        assertThat(meta.absolute("https://cdn.example/x.jpg")).isEqualTo("https://cdn.example/x.jpg");
    }

    @Test
    void excerptsAreOneLineAndCutAtAWord() {
        assertThat(meta.excerpt("Short\n\ntext")).isEqualTo("Short text");
        String longText = "word ".repeat(60);
        String excerpt = meta.excerpt(longText);
        assertThat(excerpt).endsWith("word…").hasSizeLessThanOrEqualTo(161);
        assertThat(meta.excerpt(" ")).isEqualTo(PageMeta.DEFAULT_DESCRIPTION);
    }
}

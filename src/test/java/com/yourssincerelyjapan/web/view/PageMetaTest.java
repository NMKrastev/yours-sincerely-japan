package com.yourssincerelyjapan.web.view;

import com.yourssincerelyjapan.config.SiteConfiguration;
import com.yourssincerelyjapan.model.enums.CategoryEnum;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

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
        assertThat(meta.title(null)).isEqualTo("Yours sincerely, Japan · Travel stories and tips");
    }

    @Test
    void pathsBecomeAbsoluteForSharePreviews() {
        assertThat(meta.absolute("/media/articles/5")).isEqualTo("https://yourssincerelyjapan.com/media/articles/5");
        assertThat(meta.absolute(null)).isEqualTo("https://yourssincerelyjapan.com/images/header.jpg");
        assertThat(meta.absolute("https://cdn.example/x.jpg")).isEqualTo("https://cdn.example/x.jpg");
    }

    @ParameterizedTest
    @CsvSource({
            "/places/gunma, 0, /places/gunma",
            "/places/gunma, 2, /places/gunma?page=2",
            "/categories/travel, x, /categories/travel",
            "/articles/single-article/5, 2, /articles/single-article/5"}) // a page of comments, not of stories
    void laterPagesOfListsHaveTheirOwnAddress(String path, String page, String expected) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        request.setParameter("page", page);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        assertThat(meta.canonicalUrl()).isEqualTo("https://yourssincerelyjapan.com" + expected);
    }

    @AfterEach
    void forgetTheRequest() {
        RequestContextHolder.resetRequestAttributes();
    }

    @ParameterizedTest
    @EnumSource
    void everyCategoryHasADescriptionThatFits(CategoryEnum category) {
        assertThat(meta.categoryDescription(category.name())).isNotBlank().hasSizeLessThanOrEqualTo(160);
        assertThat(meta.categoryTitle(category.name().toLowerCase())).contains("Japan");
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

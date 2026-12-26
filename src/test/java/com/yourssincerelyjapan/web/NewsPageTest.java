package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.entity.NewsData;
import com.yourssincerelyjapan.repository.NewsDataRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The headlines are in the page itself, so it works without JavaScript. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class NewsPageTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private NewsDataRepository newsDataRepository;

    private void save(String title, String link, String picture, String description) {
        this.newsDataRepository.save(new NewsData(title, title, link, description, picture, LocalDateTime.now().plusYears(1)));
    }

    private String page() throws Exception {
        return this.mockMvc.perform(get("/japan/news")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    @Test
    void theHeadlinesAreInThePage() throws Exception {
        save("Snow in <Tokyo>", "https://news.example/snow?a=1&b=2", "https://news.example/snow.jpg", "It snowed all day...");

        assertThat(page()).contains("Snow in &lt;Tokyo&gt;", "href=\"https://news.example/snow?a=1&amp;b=2\"",
                "src=\"https://news.example/snow.jpg\"", ">It snowed all day…</p>", "rel=\"noopener noreferrer\"",
                "referrerpolicy=\"no-referrer\"").doesNotContain("No news right now");
    }

    @Test
    void onlyWebAddressesBecomeLinksAndPictures() throws Exception {
        save("Bad link", " JavaScript:alert(1)", "data:image/svg+xml,x", null);

        assertThat(page()).contains("Bad link", "href=\"#\"", "src=\"/images/news.svg\"")
                .doesNotContainIgnoringCase("javascript:alert").doesNotContain("data:image", "null…");
    }

    @Test
    void theNewsSiteAndTheNewsServiceAreNamed() throws Exception {
        save("Snow", "https://WWW.News.example:443/snow?from=other.example", null, null);
        save("Two names", "https://a@good.example@real.example/x", null, null);
        save("No link", "nowhere", null, null);

        final String page = page();
        assertThat(page).contains("<p class=\"news-site\">news.example</p>", "<p class=\"news-site\">real.example</p>",
                "<a href=\"https://www.newsdata.io\" target=\"_blank\" rel=\"noopener noreferrer\">Powered by NewsData.io API</a>");
        assertThat(page.split("<p class=\"news-site\">", -1)).as("none for the one without a link").hasSize(3);
    }

    @Test
    void aSpaceInAnAddressIsWrittenAsBrowsersDo() throws Exception {
        save("Spaces", "https://news.example/a story", "https://news.example/photo 1.jpg ", null);

        assertThat(page()).contains("href=\"https://news.example/a%20story\"", "src=\"https://news.example/photo%201.jpg\"");
    }

    @Test
    void withoutNewsThePageSaysSo() throws Exception {
        this.newsDataRepository.deleteAllInBatch();

        assertThat(page()).contains("No news right now").doesNotContain("news-list");
    }
}

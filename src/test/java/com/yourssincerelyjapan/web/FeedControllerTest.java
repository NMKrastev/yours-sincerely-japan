package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.Category;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.CategoryEnum;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.CategoryRepository;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.repository.UserRoleRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class FeedControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ArticleRepository articleRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleRepository userRoleRepository;

    private void saveStory() {
        final User writer = this.userRepository.save(User.builder().email("feed-" + UUID.randomUUID() + "@test.bg")
                .fullName("Feed Writer").password("x").enabled(true).createdOn(LocalDateTime.now())
                .roles(new ArrayList<>(this.userRoleRepository.findByName(UserRoleEnum.USER))).build());
        this.articleRepository.saveAndFlush(Article.builder().title("Soba at noon").content("A bowl of noodles by the river.")
                .createdOn(LocalDateTime.now()).user(writer)
                .categories(new ArrayList<>(List.of(this.categoryRepository.findByName(CategoryEnum.FOOD)))).build());
    }

    private Document feed() throws Exception {
        final byte[] body = this.mockMvc.perform(get(FeedController.PATH))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("application/rss+xml")))
                .andReturn().getResponse().getContentAsByteArray();
        final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        return factory.newDocumentBuilder().parse(new ByteArrayInputStream(body));
    }

    private static String text(Element parent, String tag) {
        return parent.getElementsByTagName(tag).item(0).getTextContent();
    }

    @Test
    void anyoneCanReadTheFeedAndItIsValidRss() throws Exception {
        final Document feed = feed();
        assertThat(feed.getDocumentElement().getTagName()).isEqualTo("rss");
        assertThat(feed.getDocumentElement().getAttribute("version")).isEqualTo("2.0");
        final Element channel = (Element) feed.getElementsByTagName("channel").item(0);
        assertThat(text(channel, "title")).isEqualTo("Yours sincerely, Japan");
        assertThat(text(channel, "link")).startsWith("http");
    }

    @Test
    @Transactional
    void everyStoryHasItsTitleAddressDateAndSummary() throws Exception {
        saveStory();
        final NodeList items = feed().getElementsByTagName("item");
        assertThat(items.getLength()).isBetween(1, 20);
        assertThat(text((Element) items.item(0), "category")).isEqualTo("Food");
        ZonedDateTime previous = null;
        for (int i = 0; i < items.getLength(); i++) {
            final Element item = (Element) items.item(i);
            assertThat(text(item, "title")).isNotBlank();
            assertThat(text(item, "link")).matches("https?://.+/articles/single-article/\\d+");
            assertThat(text(item, "guid")).isEqualTo(text(item, "link"));
            assertThat(text(item, "description")).isNotBlank();
            final NodeList categories = item.getElementsByTagName("category");
            for (int c = 0; c < categories.getLength(); c++) {
                assertThat(categories.item(c).getTextContent()).matches("[A-Z][a-z]+");   // as on the site
            }
            final ZonedDateTime date = ZonedDateTime.parse(text(item, "pubDate"), DateTimeFormatter.RFC_1123_DATE_TIME);
            if (previous != null) {
                assertThat(date).isBeforeOrEqualTo(previous);   // newest first
            }
            previous = date;
        }
    }

    @Test
    void readersThatAskWithHeadFirstGetTheFeedsHeaders() throws Exception {
        for (final String path : new String[] {FeedController.PATH, "/robots.txt", "/sitemap.xml"}) {
            this.mockMvc.perform(head(path)).andExpect(status().isOk());
        }
    }

    @Test
    void textIsEscapedForXml() {
        assertThat(FeedController.escape("Tom & Jerry <3 \"Japan\"")).isEqualTo("Tom &amp; Jerry &lt;3 &quot;Japan&quot;");
    }

    @Test
    void charactersXmlDoesNotAllowAreLeftOut() throws Exception {
        // A vertical tab, as Word uses it, a zero byte and half of an emoji; everything readable stays.
        final String text = FeedController.escape("Kyoto\u000Bfood\u0000 京都\t\uD83C\uDF38\uD83C\n");
        assertThat(text).isEqualTo("Kyoto food 京都\t\uD83C\uDF38\n");
        DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(new ByteArrayInputStream(("<a>" + text + "</a>").getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    @Test
    void pagesTellBrowsersAndReadersWhereTheFeedIs() throws Exception {
        this.mockMvc.perform(get("/"))
                .andExpect(content().string(containsString("type=\"application/rss+xml\"")))
                .andExpect(content().string(containsString("href=\"/feed.xml\"")));
    }
}

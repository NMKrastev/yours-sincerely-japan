package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.Category;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.CategoryEnum;
import com.yourssincerelyjapan.model.enums.Prefecture;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.CategoryRepository;
import com.yourssincerelyjapan.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SearchEngineTest {

    private static final String SITE = "http://localhost:8080";
    private static final String TITLE = "Tea & </script> \"cakes\"";

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private ArticleRepository articleRepository;
    @Autowired private CategoryRepository categoryRepository;

    private User writer;
    private User blocked;
    private Article story;
    private Article hidden;

    @BeforeEach
    void seed() {
        this.writer = saveUser(false);
        this.blocked = saveUser(true);
        this.story = saveStory(this.writer, TITLE, Prefecture.NARA);
        this.hidden = saveStory(this.blocked, "Hidden", Prefecture.TOTTORI);
    }

    @AfterEach
    void clean() {
        this.articleRepository.deleteAll(List.of(this.story, this.hidden));
        this.userRepository.deleteAll(List.of(this.writer, this.blocked));
    }

    @Test
    void robotsFileLeadsToTheSitemap() throws Exception {
        this.mockMvc.perform(get("/robots.txt"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/plain"))
                .andExpect(content().string(containsString("Sitemap: " + SITE + "/sitemap.xml\n")));
    }

    @Test
    void everyPageInTheSitemapOpensAndMayBeIndexed() throws Exception {
        final List<String> pages = sitemap();

        assertThat(pages).doesNotHaveDuplicates()
                .contains("/", "/categories/food", "/places/nara", "/articles/single-article/" + this.story.getId());

        for (String page : pages) {
            final String html = this.mockMvc.perform(get(page))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertThat(html).as(page)
                    .doesNotContain("content=\"noindex\"")
                    .contains("<link rel=\"canonical\" href=\"" + SITE + page + "\"/>");
        }
    }

    @Test
    void storiesOfBlockedMembersStayOutOfTheSitemap() throws Exception {
        assertThat(sitemap()).doesNotContain("/articles/single-article/" + this.hidden.getId(), "/places/tottori");
    }

    @Test
    void placesWithoutStoriesAreNotIndexed() throws Exception {
        this.mockMvc.perform(get("/places/tottori"))
                .andExpect(content().string(containsString("content=\"noindex\"")));
    }

    @Test
    void storiesSayWhoWroteThemAndWhen() throws Exception {
        final String html = this.mockMvc.perform(get("/articles/single-article/" + this.story.getId()))
                .andReturn().getResponse().getContentAsString();
        final Matcher data = Pattern.compile("<script type=\"application/ld\\+json\">(.*?)</script>").matcher(html);

        assertThat(data.find()).isTrue();
        final JsonNode json = JsonMapper.builder().build().readTree(data.group(1));
        assertThat(json.get("@type").asString()).isEqualTo("BlogPosting");
        assertThat(json.get("headline").asString()).isEqualTo(TITLE);
        assertThat(json.get("author").get("name").asString()).isEqualTo(this.writer.getFullName());
        assertThat(json.get("datePublished").asString()).matches("2026-12-01T10:00:00(Z|[+-]\\d\\d:\\d\\d)");
        assertThat(html).doesNotContain(this.writer.getEmail());
    }

    /** The paths of the pages in the sitemap. */
    @Test
    void homePageSaysWhichAccountsBelongToTheSite() throws Exception {
        final String page = this.mockMvc.perform(get("/")).andReturn().getResponse().getContentAsString();
        final Matcher data = Pattern.compile("<script type=\"application/ld\\+json\">(.*?)</script>", Pattern.DOTALL).matcher(page);
        assertThat(data.find()).isTrue();
        final JsonNode publisher = JsonMapper.builder().build().readTree(data.group(1)).get("publisher");

        assertThat(publisher.get("sameAs")).hasSize(3)
                .allSatisfy(account -> assertThat(page).contains("<a href=\"" + account.asString() + "\""));
        this.mockMvc.perform(get(publisher.get("logo").asString().substring(SITE.length()))).andExpect(status().isOk());
    }

    private List<String> sitemap() throws Exception {
        final String xml = this.mockMvc.perform(get("/sitemap.xml"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/xml"))
                .andReturn().getResponse().getContentAsString();
        return Pattern.compile("<loc>" + SITE + "(.*?)</loc>").matcher(xml).results().map(m -> m.group(1)).toList();
    }

    private User saveUser(boolean postsHidden) {
        final String suffix = UUID.randomUUID().toString().substring(0, 8);
        return this.userRepository.save(User.builder().fullName("Writer " + suffix).email(suffix + "@test.bg").password("x")
                .createdOn(LocalDateTime.now()).enabled(true).postsHidden(postsHidden)
                .roles(new ArrayList<>()).articles(new ArrayList<>()).comments(new ArrayList<>()).build());
    }

    private Article saveStory(User user, String title, Prefecture place) {
        Category food = this.categoryRepository.findByName(CategoryEnum.FOOD);
        if (food == null) {
            food = new Category();
            food.setName(CategoryEnum.FOOD);
            food = this.categoryRepository.save(food);
        }
        return this.articleRepository.save(Article.builder().title(title).content("A story that is long enough to be one.")
                .createdOn(LocalDateTime.of(2026, 12, 1, 10, 0)).user(user).place(place)
                .categories(new ArrayList<>(List.of(food))).pictures(new ArrayList<>()).build());
    }
}

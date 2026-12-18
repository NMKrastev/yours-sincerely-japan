package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.Category;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.CategoryEnum;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.CategoryRepository;
import com.yourssincerelyjapan.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Searching the stories as a visitor, with the real web layer and database. */
@SpringBootTest
@AutoConfigureMockMvc
class SearchFlowTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private ArticleRepository articleRepository;
    @Autowired private CategoryRepository categoryRepository;

    /** In every story of one test, so the stories of other tests don't count. */
    private String mark;
    private User writer;

    @BeforeEach
    void setUp() {
        this.mark = "q" + UUID.randomUUID().toString().replace("-", "").substring(0, 10) + "x";
        this.writer = this.userRepository.save(User.builder().email(this.mark + "@test.bg").fullName("Writer Hanako")
                .password("x").enabled(true).createdOn(LocalDateTime.now()).roles(new ArrayList<>()).build());
    }

    private Article story(String title, String content, int daysAgo, CategoryEnum... categories) {
        final Article story = Article.builder().title(title).content(content + " " + this.mark)
                .pictures(new ArrayList<>()).createdOn(LocalDateTime.now().minusDays(daysAgo)).user(this.writer).build();
        for (CategoryEnum name : categories) {
            story.getCategories().add(category(name));
        }
        return this.articleRepository.save(story);
    }

    /** data.sql loads the categories (see TestDataTest); this only covers a test database without them. */
    private Category category(CategoryEnum name) {
        return this.categoryRepository.findAll().stream().filter(category -> category.getName() == name).findFirst()
                .orElseGet(() -> {
                    final Category category = new Category();
                    category.setName(name);
                    return this.categoryRepository.save(category);
                });
    }

    private String search(String text) throws Exception {
        return this.mockMvc.perform(get("/search").param("q", text)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void findsWordsInTheTitleTheTextAndTheWritersName() throws Exception {
        story("Old temple", "We had breakfast by the river.", 1);
        story("Night trains", "Sleeping on the way to Hokkaido.", 2);

        assertThat(search(this.mark)).contains("2 stories for", "Old temple", "Night trains");
        assertThat(search(this.mark + " TEMPLES")).contains("1 story for", "Old temple").doesNotContain("Night trains");
        assertThat(search("hokkaido " + this.mark)).contains("Night trains").doesNotContain("Old temple");
        assertThat(search(this.mark + " hanako")).contains("2 stories for");
        assertThat(search(this.mark + " temple hokkaido")).contains("Nothing found for");
    }

    @Test
    void looksForTheBeginningOfAWord() throws Exception {
        story("Rainy week", "Great weather it was not.", 1);
        story("Market lunch", "We were (eating) all day.", 2);

        assertThat(search(this.mark + " eat")).contains("Market lunch").doesNotContain("Rainy week");
    }

    @Test
    void wordsInTheTitleComeFirstThenTheNewest() throws Exception {
        story("Newest", "A walk around Nara with the deer.", 1);
        story("Nara at dawn", "Nobody there but us two.", 9);

        final String page = search("nara " + this.mark);
        assertThat(page.indexOf("Nara at dawn")).isPositive().isLessThan(page.indexOf(">Newest<"));
    }

    @Test
    void findsTheCategoryAndShowsAStoryInTwoOfThemOnce() throws Exception {
        story("Bowl of soba", "Cold noodles with a hot broth.", 1, CategoryEnum.FOOD, CategoryEnum.TRAVEL);

        assertThat(search("food " + this.mark)).contains("1 story for", "Bowl of soba");
        assertThat(search("work " + this.mark)).contains("Nothing found for");
    }

    @Test
    void storiesOfABlockedMemberStayHidden() throws Exception {
        story("Unkind words", "Something that had to go away.", 1);
        this.writer.setPostsHidden(true);
        this.userRepository.save(this.writer);

        assertThat(search(this.mark)).contains("Nothing found for");
    }

    @Test
    void morePagesKeepTheSearchedWords() throws Exception {
        for (int i = 0; i < 13; i++) {
            story("Story number " + i, "One of many stories here.", i);
        }

        assertThat(search(this.mark + " story")).contains("13 stories for")
                .contains("/search?q=" + this.mark + "%20story&amp;page=1");
        this.mockMvc.perform(get("/search").param("q", this.mark).param("page", "1"))
                .andExpect(content().string(containsString("Story number 12")));
    }

    @Test
    void oddSearchesAreHarmless() throws Exception {
        for (String text : new String[]{"", "   ", "%", "_", "'; drop table articles; --", "<script>alert(1)</script>", "x".repeat(5000)}) {
            assertThat(search(text)).doesNotContain("<script>alert(1)");
        }
        this.mockMvc.perform(get("/search").param("q", "kyoto").param("page", "-3")).andExpect(status().isOk());
    }
}

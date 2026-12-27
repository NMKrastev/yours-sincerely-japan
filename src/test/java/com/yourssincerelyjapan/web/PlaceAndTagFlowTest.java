package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.ArticlePicture;
import com.yourssincerelyjapan.model.entity.Category;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.CategoryEnum;
import com.yourssincerelyjapan.model.enums.Prefecture;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.repository.ArticlePictureRepository;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.CategoryRepository;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.repository.UserRoleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.Limit;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Writing a story with a place and tags, and finding it by them, with the real web layer and database. */
@SpringBootTest
@AutoConfigureMockMvc
class PlaceAndTagFlowTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ArticlePictureRepository pictureRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private ArticleRepository articleRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private TransactionTemplate inTransaction;

    private User writer;
    private String tag;
    private String title;

    @BeforeEach
    void setUp() {
        final String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        this.tag = "t" + suffix;
        this.title = "Steam " + suffix;
        this.writer = this.userRepository.save(User.builder().email(suffix + "@test.bg").fullName("Writer").password("x")
                .enabled(true).createdOn(LocalDateTime.now())
                .roles(new ArrayList<>(this.userRoleRepository.findByName(UserRoleEnum.USER))).build());
        if (this.categoryRepository.findByName(CategoryEnum.TRAVEL) == null) {
            final Category travel = new Category();
            travel.setName(CategoryEnum.TRAVEL);
            this.categoryRepository.save(travel);
        }
    }

    private ResultActions send(HttpMethod method, String url, String place, String tags) throws Exception {
        return this.mockMvc.perform(multipart(method, url).param("title", this.title)
                .param("content", "Hot water and cold air, all day long.").param("selected", "travel")
                .param("place", place).param("tags", tags)
                .with(user(this.writer.getEmail()).roles("USER")).with(csrf()));
    }

    private Article post(String place, String tags) throws Exception {
        send(HttpMethod.POST, "/articles/new", place, tags).andExpect(status().is3xxRedirection());
        return this.articleRepository.findAll().stream().filter(story -> story.getTitle().equals(this.title)).findFirst().orElseThrow();
    }

    private String page(String url, Object... values) throws Exception {
        return this.mockMvc.perform(get(url, values)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    @Test
    void aStoryIsFoundByItsPlaceAndItsTags() throws Exception {
        final Article story = post("OITA", "#" + this.tag.toUpperCase() + ", hot " + this.tag);

        assertThat(page("/articles/single-article/" + story.getId()))
                .contains("/places/oita", "/tags/" + this.tag, "/tags/hot%20" + this.tag);
        assertThat(page("/places")).contains("/places/oita").containsPattern("<title>Oita: \\d+ stor(y|ies)</title>");
        assertThat(page("/places/oita")).contains(this.title, "A prefecture in Kyushu and Okinawa");
        assertThat(page("/places/OITA")).contains(this.title);
        assertThat(page("/tags")).contains("#" + this.tag, "/tags/hot%20" + this.tag);
        assertThat(page("/tags/{tag}", "hot " + this.tag)).contains(this.title);
        // Searching finds the tag, and the region around the place.
        assertThat(page("/search?q={q}", this.tag + " kyushu")).contains("1 story for", this.title);
        assertThat(page("/search?q={q}", this.tag + " kansai")).contains("Nothing found for");
    }

    @Test
    void moreStoriesShowsTheClosestFirst() throws Exception {
        // From the furthest to the closest, each a day newer than the next: only the closeness puts them in order.
        final Article story = saved("the story", 100, Prefecture.OITA, CategoryEnum.TRAVEL, "a", "b");
        final Article twoTags = saved("two tags", 90, null, null, "a", "b");
        final Article tagAndPlace = saved("a tag and the place", 80, Prefecture.OITA, null, "a", "c");
        final Article oneTag = saved("one tag", 70, null, CategoryEnum.TRAVEL, "b");
        final Article place = saved("the place", 60, Prefecture.OITA, null, "c");
        final Article category = saved("the category", 50, null, CategoryEnum.TRAVEL);
        final Article nothing = saved("nothing", 0, Prefecture.KYOTO, null);

        assertThat(closest(story, 3)).containsExactly(twoTags.getId(), tagAndPlace.getId(), oneTag.getId());
        assertThat(closest(story, 5000)).contains(place.getId(), nothing.getId()).doesNotContain(story.getId()).doesNotHaveDuplicates();
        assertThat(closest(story, 5000)).containsSubsequence(place.getId(), category.getId(), nothing.getId());

        assertThat(page("/articles/single-article/" + story.getId())).containsSubsequence("More stories",
                "two tags " + this.tag, "a tag and the place " + this.tag, "one tag " + this.tag);

        // One without tags, place or category still has something to show: its place in the order comes from the date.
        assertThat(closest(nothing, 3)).hasSize(3);
        final Article bare = saved("bare", 50, null, null);
        assertThat(closest(bare, 3)).hasSize(3).doesNotContain(bare.getId());

        this.writer.setPostsHidden(true);
        this.userRepository.save(this.writer);
        assertThat(closest(story, 5000)).doesNotContain(twoTags.getId(), place.getId());
    }

    private List<Long> closest(Article story, int howMany) {
        return this.inTransaction.execute(status -> this.articleRepository.findClosestTo(
                this.articleRepository.findById(story.getId()).orElseThrow(), Limit.of(howMany)).stream().map(Article::getId).toList());
    }

    private Article saved(String title, int daysAgo, Prefecture place, CategoryEnum category, String... tags) {
        final Article story = Article.builder().title(title + " " + this.tag).content("Hot water and cold air, all day long.")
                .createdOn(LocalDateTime.now().minusDays(daysAgo)).place(place).user(this.writer)
                .categories(category == null ? new ArrayList<>() : new ArrayList<>(List.of(this.categoryRepository.findByName(category))))
                .pictures(new ArrayList<>()).comments(new ArrayList<>()).build();
        for (final String word : tags) {
            story.getTags().add(word + this.tag);
        }
        return this.articleRepository.save(story);
    }

    @Test
    void theWriterCanChangeThemAndLeaveThemOut() throws Exception {
        final Article story = post("OITA", this.tag);
        final String edit = "/articles/edit/" + story.getId();

        assertThat(this.mockMvc.perform(get(edit).with(user(this.writer.getEmail()).roles("USER"))).andReturn().getResponse()
                .getContentAsString()).contains("value=\"" + this.tag + "\"").containsPattern("value=\"OITA\"\\s+selected");

        send(HttpMethod.PATCH, edit, "", "").andExpect(status().is3xxRedirection());

        assertThat(this.articleRepository.findById(story.getId()).orElseThrow().getPlace()).isNull();
        this.mockMvc.perform(get("/tags/" + this.tag)).andExpect(status().isNotFound());
    }

    /** "eat" finds "eating" and "(eat", not "weather": the word has to begin there, wherever in the text it is. */
    @Test
    void aWordIsFoundWhereItBegins() throws Exception {
        post("OITA", "a" + this.tag);
        final Article story = this.articleRepository.findAll().stream().filter(one -> one.getTitle().equals(this.title)).findFirst().orElseThrow();
        for (final String text : new String[]{"%s first", "in the %s", "a line\n%s", "(%s)", "\"%s\"", "'%s'", "\u201c%s\u201d", "\u2018%s\u2019",
                "slow-%s", "a\u2013%s", "a\u2014%s", "on/%s", "the %sing", "THE %S"}) {
            story.setContent(String.format(text, "q" + this.tag) + ", and more of the story after it.");
            this.articleRepository.save(story);
            assertThat(page("/search?q={q}", "q" + this.tag)).as(text).contains(this.title);
        }
        for (final String text : new String[]{"w%s", "1%s", "nothing"}) {
            story.setContent(String.format(text, "q" + this.tag) + ", and more of the story after it.");
            this.articleRepository.save(story);
            assertThat(page("/search?q={q}", "q" + this.tag)).as(text).contains("Nothing found for");
        }
    }

    @Test
    void tooManyTagsOrAnUnknownPlaceAreNotSaved() throws Exception {
        assertThat(send(HttpMethod.POST, "/articles/new", "", "a, b, c, d, e, f").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).contains("Please use at most five tags", "a, b, c, d, e, f");
        send(HttpMethod.POST, "/articles/new", "", "x".repeat(31)).andExpect(status().isOk());
        send(HttpMethod.POST, "/articles/new", "ATLANTIS", "").andExpect(status().isOk());

        assertThat(this.articleRepository.findAll()).noneMatch(story -> story.getTitle().equals(this.title));
    }

    /** The first photo of a list is on the first screen, so it doesn't wait. The others load when the reader comes near. */
    @Test
    void onlyTheFirstPhotoOfAListIsLoadedAtOnce() throws Exception {
        final ArrayList<Category> categories = new ArrayList<>();
        for (final CategoryEnum name : new CategoryEnum[]{CategoryEnum.TRAVEL, CategoryEnum.CARS, CategoryEnum.FOOD}) {
            Category category = this.categoryRepository.findByName(name);
            if (category == null) {
                category = new Category();
                category.setName(name);
                category = this.categoryRepository.save(category);
            }
            categories.add(category);
        }
        // Newer than every other story, so they are deleted again: other tests look for theirs among the newest.
        final ArrayList<Article> stories = new ArrayList<>();
        try {
            for (int i = 0; i < 3; i++) {
                final Article story = Article.builder().title(this.title + i).content("Hot water and cold air, all day long.")
                        .createdOn(LocalDateTime.now().plusDays(1)).place(Prefecture.OITA).user(this.writer)
                        .categories(new ArrayList<>(categories)).pictures(new ArrayList<>()).comments(new ArrayList<>()).build();
                story.getTags().add(this.tag);
                story.getPictures().add(this.pictureRepository.save(ArticlePicture.builder().name("a.jpg").type("image/jpeg").build()));
                stories.add(this.articleRepository.save(story));
                this.mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/articles/single-article/" + story.getId() + "/saved").param("on", "true")
                        .with(user(this.writer.getEmail()).roles("USER")).with(csrf())).andExpect(status().is3xxRedirection());
            }

            for (final String list : new String[]{"/tags/" + this.tag, "/places/oita", "/categories/travel", "/search?q=" + this.tag,
                    "/categories/all", "/users/saved"}) {
                final String html = this.mockMvc.perform(get(list).with(user(this.writer.getEmail()).roles("USER")))
                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
                final String[] photos = html.split("<img class=\"story-card-photo\"");
                assertThat(photos).as(list).hasSizeGreaterThanOrEqualTo(4);
                assertThat(photos[1].substring(0, photos[1].indexOf('>'))).as(list).contains("fetchpriority=\"high\"").doesNotContain("loading");
                for (int i = 2; i < photos.length; i++) {
                    assertThat(photos[i].substring(0, photos[i].indexOf('>'))).as(list).contains("loading=\"lazy\"").doesNotContain("fetchpriority");
                }
            }
            // Far down the page
            assertThat(page("/")).doesNotContainPattern("story-card-photo\"[^>]*fetchpriority");
        } finally {
            for (final Article story : stories) {
                this.mockMvc.perform(delete("/articles/delete/" + story.getId()).with(user(this.writer.getEmail()).roles("USER")).with(csrf()))
                        .andExpect(status().is3xxRedirection());
            }
        }
    }

    @Test
    void hiddenAndDeletedStoriesAreLeftOut() throws Exception {
        final Article story = post("TOTTORI", this.tag);
        this.writer.setPostsHidden(true);
        this.userRepository.save(this.writer);

        assertThat(page("/places/tottori")).doesNotContain(this.title).contains("No stories from here yet");
        assertThat(page("/tags")).doesNotContain(this.tag);
        this.mockMvc.perform(get("/tags/" + this.tag)).andExpect(status().isNotFound());

        this.writer.setPostsHidden(false);
        this.userRepository.save(this.writer);
        this.mockMvc.perform(delete("/articles/delete/" + story.getId()).with(user(this.writer.getEmail()).roles("USER")).with(csrf()))
                .andExpect(status().is3xxRedirection());
        this.mockMvc.perform(get("/tags/" + this.tag)).andExpect(status().isNotFound());
    }

    @Test
    void theFirstStoryFromAPlaceEarnsItsStamp() throws Exception {
        final String book = "/members/" + this.writer.getId() + "/stamps";
        this.mockMvc.perform(get("/users/stamps").with(user(this.writer.getEmail()).roles("USER"))).andExpect(redirectedUrl(book));

        send(HttpMethod.POST, "/articles/new", "OITA", "").andExpect(flash().attribute("newStamp", "Oita"));
        final Article first = this.articleRepository.findAll().stream().filter(story -> story.getTitle().equals(this.title)).findFirst().orElseThrow();
        send(HttpMethod.POST, "/articles/new", "OITA", "").andExpect(flash().attributeCount(1));
        send(HttpMethod.POST, "/articles/new", "", "").andExpect(flash().attributeCount(1));

        assertThat(page(book)).contains("1 of 47 prefectures", "/articles/single-article/" + first.getId() + "\" title=\"" + this.title);
        assertThat(page(book).split("no stamp yet")).hasSize(46 + 1);
        assertThat(page("/members/" + this.writer.getId())).contains("Stamp book (1)");

        this.writer.setPostsHidden(true);
        this.userRepository.save(this.writer);
        this.mockMvc.perform(get(book)).andExpect(status().isNotFound());
    }

    @Test
    void theMapDrawsEveryPrefecture() throws Exception {
        assertThat(page("/places").split(" d=\"M")).hasSize(47 + 1);
    }

    @Test
    void unknownPlacesAreNotFound() throws Exception {
        this.mockMvc.perform(get("/places/atlantis")).andExpect(status().isNotFound());
        assertThat(Prefecture.values()).hasSize(47);
    }

    @Test
    void searchEnginesLeaveOutATagWithFewStories() throws Exception {
        post("OITA", this.tag);
        assertThat(page("/places/oita")).doesNotContain("noindex");
        assertThat(page("/tags/" + this.tag)).contains("noindex");
        post("OITA", this.tag);
        assertThat(page("/tags/" + this.tag)).contains("noindex");
        post("OITA", this.tag);
        assertThat(page("/tags/" + this.tag)).doesNotContain("noindex");
    }
}

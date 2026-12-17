package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Readers open a story, and an admin sees how many. */
@SpringBootTest
@AutoConfigureMockMvc
class VisitCountFlowTest {

    private static final RequestPostProcessor ADMIN = user("admin@test.bg").roles("ADMIN", "USER");

    @Autowired private MockMvc mockMvc;
    @Autowired private ArticleRepository articleRepository;
    @Autowired private UserRepository userRepository;

    private Article story;

    @BeforeEach
    void setUp() {
        final User writer = this.userRepository.save(User.builder().email("writer-" + UUID.randomUUID() + "@test.bg")
                .fullName("writer").password("x").enabled(true).createdOn(LocalDateTime.now()).roles(new ArrayList<>()).build());
        this.story = this.articleRepository.save(Article.builder().title("Story " + UUID.randomUUID())
                .content("A quiet week on the islands of Goto.").pictures(new ArrayList<>()).createdOn(LocalDateTime.now())
                .user(writer).build());
    }

    private static RequestPostProcessor from(String address) {
        return request -> {
            request.setRemoteAddr(address);
            return request;
        };
    }

    private void open(RequestPostProcessor... who) throws Exception {
        var request = get("/articles/single-article/" + this.story.getId())
                .header("User-Agent", "Mozilla/5.0 Firefox/145.0").header("Accept-Language", "en");
        for (final RequestPostProcessor one : who) {
            request = request.with(one);
        }
        this.mockMvc.perform(request).andExpect(status().isOk());
    }

    private String words(String url) throws Exception {
        return this.mockMvc.perform(get(url).with(ADMIN)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()
                .replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ");
    }

    @Test
    void adminsSeeVisitorsAndHowOftenAStoryWasOpened() throws Exception {

        open(from("1.1.1.1"));
        open(from("1.1.1.1"));
        open(from("2.2.2.2"), user("reader@test.bg").roles("USER"));
        // An admin isn't a reader.
        open(from("3.3.3.3"), ADMIN);

        assertThat(words("/admin/visits")).contains(this.story.getTitle() + " 2 3 ");
        assertThat(words("/admin/visits/" + this.story.getId() + "?days=7")).contains(this.story.getTitle(), "Today 2 3 ");
    }

    @Test
    void storiesNobodyOpenedAreNotListed() throws Exception {

        assertThat(words("/admin/visits?days=7")).doesNotContain(this.story.getTitle());
        assertThat(words("/admin/visits/" + this.story.getId())).contains("Today 0 0 ");
    }

    @Test
    void oddAddressesDoNoHarm() throws Exception {

        assertThat(words("/admin/visits?days=2000000000")).contains("By day");
        this.mockMvc.perform(get("/admin/visits/999999999").with(ADMIN)).andExpect(status().isNotFound());
    }

    @Test
    void onlyAdminsHaveTheMenuLink() throws Exception {

        this.mockMvc.perform(get("/about").with(ADMIN)).andExpect(content().string(containsString("/admin/visits")));
        this.mockMvc.perform(get("/about").with(user("reader@test.bg").roles("USER")))
                .andExpect(content().string(not(containsString("/admin/visits"))));
    }
}

package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.StoryMark;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.StoryMarkKind;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.StoryMarkRepository;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.repository.UserRoleRepository;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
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
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** "Save" and "I want to go", with the real web layer and database. */
@SpringBootTest
@AutoConfigureMockMvc
class StoryMarkFlowTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private ArticleRepository articleRepository;
    @Autowired private StoryMarkRepository storyMarkRepository;
    @Autowired private EntityManagerFactory entityManagerFactory;

    private User writer;
    private User reader;
    private Article story;

    @BeforeEach
    void setUp() {
        this.writer = newUser("writer");
        this.reader = newUser("reader");
        this.story = newStory();
    }

    private User newUser(String name) {
        return this.userRepository.save(User.builder().email(name + "-" + UUID.randomUUID() + "@test.bg")
                .fullName(name).password("x").enabled(true).createdOn(LocalDateTime.now())
                .roles(new ArrayList<>(this.userRoleRepository.findByName(UserRoleEnum.USER))).build());
    }

    private Article newStory() {
        return this.articleRepository.save(Article.builder()
                .title("Story " + UUID.randomUUID()).content("A quiet week on the islands of Goto.")
                .pictures(new ArrayList<>()).createdOn(LocalDateTime.now()).user(this.writer).build());
    }

    private String page() {
        return "/articles/single-article/" + this.story.getId();
    }

    private void press(User user, String list, boolean on) throws Exception {
        this.mockMvc.perform(post(page() + "/" + list).param("on", String.valueOf(on))
                        .with(user(user.getEmail()).roles("USER")).with(csrf()))
                .andExpect(redirectedUrl(page() + "#keep"));
    }

    private void expectOnList(User user, String list, boolean expected) throws Exception {
        this.mockMvc.perform(get("/users/" + list).with(user(user.getEmail()).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(content().string(expected ? containsString(this.story.getTitle())
                        : not(containsString(this.story.getTitle()))));
    }

    @Test
    void eachListIsKeptApartAndIsOnlyTheMembersOwn() throws Exception {

        press(this.reader, "saved", true);

        expectOnList(this.reader, "saved", true);
        expectOnList(this.reader, "want-to-go", false);
        expectOnList(this.writer, "saved", false);

        press(this.reader, "saved", false);
        expectOnList(this.reader, "saved", false);
    }

    /** Two clicks at once: reading the row and then deleting it failed for the second one. */
    @Test
    void takingAStoryOffDoesntReadTheRowFirst() throws Exception {

        press(this.reader, "saved", true);

        final Statistics statistics = this.entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        try {
            statistics.clear();
            press(this.reader, "saved", false);
            press(this.reader, "saved", false);
            assertThat(statistics.getEntityStatistics(StoryMark.class.getName()).getLoadCount()).isZero();
        } finally {
            statistics.setStatisticsEnabled(false);
        }
        expectOnList(this.reader, "saved", false);
    }

    @Test
    void pressingTwiceCountsOnceAndTheStoryShowsHowManyWantToGoButNotWho() throws Exception {

        press(this.reader, "want-to-go", true);
        press(this.reader, "want-to-go", true);

        assertThat(this.storyMarkRepository.countByArticle_IdAndKind(this.story.getId(), StoryMarkKind.WANT_TO_GO)).isEqualTo(1);
        this.mockMvc.perform(get(page()))
                .andExpect(content().string(containsString("1 member wants to go")))
                .andExpect(content().string(not(containsString(this.reader.getEmail()))));

        press(this.writer, "want-to-go", true);
        this.mockMvc.perform(get(page())).andExpect(content().string(containsString("2 members want to go")));
    }

    @Test
    void visitorsSeeNoButtonsAndStillNeedNoSession() throws Exception {

        this.mockMvc.perform(get(page()))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("/want-to-go\""))))
                .andExpect(content().string(containsString("to save this story")))
                .andExpect(result -> assertThat(result.getRequest().getSession(false)).isNull());

        for (String list : new String[]{"saved", "want-to-go"}) {
            this.mockMvc.perform(get("/users/" + list)).andExpect(redirectedUrl("/users/login"));
            this.mockMvc.perform(post(page() + "/" + list).param("on", "true").with(csrf()))
                    .andExpect(redirectedUrl("/users/login"));
            this.mockMvc.perform(post(page() + "/" + list).param("on", "true").with(user(this.reader.getEmail()).roles("USER")))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void hiddenStoriesLeaveTheListsAndCannotBeKept() throws Exception {

        press(this.reader, "saved", true);
        this.writer.setPostsHidden(true);
        this.userRepository.save(this.writer);

        expectOnList(this.reader, "saved", false);
        this.mockMvc.perform(post(page() + "/want-to-go").param("on", "true")
                        .with(user(this.reader.getEmail()).roles("USER")).with(csrf()))
                .andExpect(status().isNotFound());
    }

    @Test
    void deletingAStoryTakesItOffEveryList() throws Exception {

        press(this.reader, "saved", true);

        this.mockMvc.perform(delete("/articles/delete/" + this.story.getId())
                        .with(user(this.writer.getEmail()).roles("USER")).with(csrf()))
                .andExpect(redirectedUrl("/"));

        assertThat(this.storyMarkRepository.findByUser_IdOrderByCreatedOnDesc(this.reader.getId())).isEmpty();
    }

    @Test
    void longListsHavePages() throws Exception {

        for (int i = 0; i < 7; i++) {
            this.story = newStory();
            press(this.reader, "want-to-go", true);
        }

        this.mockMvc.perform(get("/users/want-to-go").with(user(this.reader.getEmail()).roles("USER")))
                .andExpect(content().string(containsString("href=\"/users/want-to-go?page=1\"")))
                .andExpect(content().string(containsString(this.story.getTitle())));
        this.mockMvc.perform(get("/users/want-to-go?page=-3").with(user(this.reader.getEmail()).roles("USER")))
                .andExpect(status().isOk());
    }
}

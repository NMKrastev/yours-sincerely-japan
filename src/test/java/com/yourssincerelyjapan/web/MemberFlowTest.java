package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.dto.MemberDTO;
import com.yourssincerelyjapan.model.dto.index.GetArticleDTO;
import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.Category;
import com.yourssincerelyjapan.model.entity.Dream;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.CategoryEnum;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.CategoryRepository;
import com.yourssincerelyjapan.repository.DreamRepository;
import com.yourssincerelyjapan.repository.FollowRepository;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.repository.UserRoleRepository;
import com.yourssincerelyjapan.service.ArticleService;
import com.yourssincerelyjapan.service.MemberService;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Members' pages and following, with the real web layer and database. */
@SpringBootTest
@AutoConfigureMockMvc
class MemberFlowTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private ArticleRepository articleRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private DreamRepository dreamRepository;
    @Autowired private FollowRepository followRepository;
    @Autowired private MemberService memberService;
    @Autowired private ArticleService articleService;
    @Autowired private EntityManagerFactory entityManagerFactory;

    private User writer;
    private User reader;
    private Article story;

    @BeforeEach
    void setUp() {
        this.writer = newUser("Writer");
        this.reader = newUser("Reader");
        this.story = this.articleRepository.save(Article.builder().title("Story " + UUID.randomUUID())
                .content("A quiet week on the islands of Goto.").pictures(new ArrayList<>())
                .createdOn(LocalDateTime.now()).user(this.writer).build());
    }

    private User newUser(String name) {
        final String suffix = UUID.randomUUID().toString().substring(0, 8);
        return this.userRepository.save(User.builder().email(name.toLowerCase() + "-" + suffix + "@test.bg")
                .fullName(name + " " + suffix).password("x").enabled(true).createdOn(LocalDateTime.now())
                .roles(new ArrayList<>(this.userRoleRepository.findByName(UserRoleEnum.USER))).build());
    }

    private static RequestPostProcessor as(User member) {
        return user(member.getEmail()).roles("USER");
    }

    private static RequestPostProcessor admin() {
        return user("secret@test.bg").roles("ADMIN", "USER");
    }

    private static String pageOf(User member) {
        return "/members/" + member.getId();
    }

    private void follow(User member, boolean on) throws Exception {
        this.mockMvc.perform(post(pageOf(member) + "/follow").param("on", String.valueOf(on)).with(as(this.reader)).with(csrf()))
                .andExpect(redirectedUrl(pageOf(member)));
    }

    @Test
    void everyoneCanReadAWritersPageButNotTheirEmail() throws Exception {
        this.dreamRepository.save(Dream.builder().user(this.writer).words("See the snow monkeys").createdOn(LocalDateTime.now()).build());

        this.mockMvc.perform(get(pageOf(this.writer)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(this.story.getTitle())))
                .andExpect(content().string(containsString("See the snow monkeys")))
                .andExpect(content().string(containsString("content=\"noindex\"")))
                .andExpect(content().string(not(containsString(this.writer.getEmail()))))
                .andExpect(content().string(not(containsString("/follow\""))))
                .andExpect(result -> assertThat(result.getRequest().getSession(false)).isNull());
        this.mockMvc.perform(get("/articles/single-article/" + this.story.getId()))
                .andExpect(content().string(containsString("href=\"" + pageOf(this.writer) + "\"")));
    }

    @Test
    void whoHasNotPostedHasNoPageForOthers() throws Exception {
        this.mockMvc.perform(get(pageOf(this.reader))).andExpect(status().isNotFound());
        this.mockMvc.perform(get(pageOf(this.reader)).with(as(this.writer))).andExpect(status().isNotFound());
        this.mockMvc.perform(post(pageOf(this.reader) + "/follow").param("on", "true").with(as(this.writer)).with(csrf()))
                .andExpect(status().isNotFound());
        this.mockMvc.perform(get("/members/999999999")).andExpect(status().isNotFound());

        this.mockMvc.perform(get("/users/page").with(as(this.reader))).andExpect(redirectedUrl(pageOf(this.reader)));
        this.mockMvc.perform(get(pageOf(this.reader)).with(as(this.reader))).andExpect(status().isOk());
    }

    @Test
    void followingShowsTheirStoriesUntilYouStop() throws Exception {
        follow(this.writer, true);
        follow(this.writer, true);

        assertThat(this.followRepository.countByMember_Id(this.writer.getId())).isEqualTo(1);
        this.mockMvc.perform(get("/users/following").with(as(this.reader)))
                .andExpect(content().string(containsString(this.writer.getFullName())))
                .andExpect(content().string(containsString(this.story.getTitle())));
        // The number is public, the names aren't.
        this.mockMvc.perform(get(pageOf(this.writer)).with(as(this.writer)))
                .andExpect(content().string(containsString("1 follower")))
                .andExpect(content().string(not(containsString(this.reader.getFullName()))));

        follow(this.writer, false);
        this.mockMvc.perform(get("/users/following").with(as(this.reader)))
                .andExpect(content().string(containsString("follow anyone yet")));
    }

    @Test
    void followingManyMembersTakesNoMoreQueriesThanOne() throws Exception {
        follow(this.writer, true);
        final long one = queriesForFollowing(1);

        for (int i = 0; i < 4; i++) {
            final User another = newUser("Writer");
            this.articleRepository.save(Article.builder().title("Another story").content("Rain on the roofs of Kanazawa.")
                    .pictures(new ArrayList<>()).createdOn(LocalDateTime.now()).user(another).build());
            follow(another, true);
        }

        assertThat(queriesForFollowing(5)).isEqualTo(one);
        assertThat(followed())
                .allMatch(member -> member.followers() == 1 && member.followed() && !member.mine());
    }

    private List<MemberDTO> followed() {
        return this.memberService.findFollowed(org.springframework.security.core.userdetails.User
                .withUsername(this.reader.getEmail()).password("x").roles("USER").build());
    }

    private long queriesForFollowing(int members) {
        final Statistics statistics = this.entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        try {
            statistics.clear();
            assertThat(followed()).hasSize(members);
            return statistics.getPrepareStatementCount();
        } finally {
            statistics.setStatisticsEnabled(false);
        }
    }

    @Test
    void theRowUnderAStoryHasTheNewestOthers() {
        final User hidden = newUser("Hidden");
        hidden.setPostsHidden(true);
        this.userRepository.save(hidden);
        final Category food = this.categoryRepository.findByName(CategoryEnum.FOOD);
        final List<Article> saved = new ArrayList<>();
        try {
            // Later than the stories of the other tests, the first one the newest. The second is in its category twice.
            for (int i = 0; i < 6; i++) {
                saved.add(this.articleRepository.save(Article.builder().title("Newest " + UUID.randomUUID())
                        .content("Snow on the bridges of Kanazawa.").pictures(new ArrayList<>())
                        .categories(new ArrayList<>(i == 1 ? List.of(food, food) : List.of(food)))
                        .createdOn(LocalDateTime.now().plusYears(1).minusDays(i)).user(i == 2 ? hidden : this.writer).build()));
            }

            assertThat(this.articleService.findMoreStories(saved.get(0).getId())).extracting(GetArticleDTO::getTitle)
                    .containsExactly(saved.get(1).getTitle(), saved.get(3).getTitle(), saved.get(4).getTitle());
            // A story without a category: the newest of all.
            assertThat(this.articleService.findMoreStories(this.story.getId())).extracting(GetArticleDTO::getTitle)
                    .containsExactly(saved.get(0).getTitle(), saved.get(1).getTitle(), saved.get(3).getTitle());
        } finally {
            this.articleRepository.deleteAll(saved);
        }
    }

    @Test
    void nobodyFollowsThemselvesAndVisitorsSignInFirst() throws Exception {
        this.mockMvc.perform(post(pageOf(this.writer) + "/follow").param("on", "true").with(as(this.writer)).with(csrf()));
        this.mockMvc.perform(post(pageOf(this.writer) + "/follow").param("on", "true").with(csrf()))
                .andExpect(redirectedUrl("/users/login"));
        this.mockMvc.perform(get("/users/following")).andExpect(redirectedUrl("/users/login"));

        assertThat(this.followRepository.countByMember_Id(this.writer.getId())).isZero();
    }

    @Test
    void aBlockedMembersPageIsHidden() throws Exception {
        follow(this.writer, true);
        this.writer.setPostsHidden(true);
        this.userRepository.save(this.writer);

        this.mockMvc.perform(get(pageOf(this.writer))).andExpect(status().isNotFound());
        this.mockMvc.perform(get("/users/following").with(as(this.reader)))
                .andExpect(content().string(not(containsString(this.writer.getFullName()))))
                .andExpect(content().string(not(containsString(this.story.getTitle()))));
        this.mockMvc.perform(get(pageOf(this.writer)).with(admin()))
                .andExpect(content().string(containsString("Only admins can see this page")));
    }

    @Test
    void aMemberWritesAboutThemselvesAndAnAdminCanRemoveIt() throws Exception {
        saveAbout(" From Sofia.\r\n<b>I love</b> trains. ");
        assertThat(about()).isEqualTo("From Sofia.\n<b>I love</b> trains.");
        this.mockMvc.perform(get(pageOf(this.writer))).andExpect(content().string(containsString("&lt;b&gt;I love&lt;/b&gt; trains.")));

        saveAbout("x".repeat(301));
        assertThat(about()).startsWith("From Sofia.");

        final String remove = "/admin/members/" + this.writer.getId() + "/about";
        this.mockMvc.perform(delete(remove).with(as(this.reader)).with(csrf())).andExpect(status().isForbidden());
        this.mockMvc.perform(delete(remove).with(admin()).with(csrf())).andExpect(redirectedUrl(pageOf(this.writer)));
        assertThat(about()).isNull();
    }

    private void saveAbout(String text) throws Exception {
        this.mockMvc.perform(patch("/users/profile/about").param("about", text).with(as(this.writer)).with(csrf()))
                .andExpect(redirectedUrl("/users/profile#about"));
    }

    private String about() {
        return this.userRepository.findById(this.writer.getId()).orElseThrow().getAbout();
    }
}

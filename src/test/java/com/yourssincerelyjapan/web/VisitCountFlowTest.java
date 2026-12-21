package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.VisitedPart;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.SiteVisitsRepository;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.visits.VisitCounter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.net.URI;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** People open pages, and an admin sees how many. */
@SpringBootTest
@AutoConfigureMockMvc
class VisitCountFlowTest {

    private static final RequestPostProcessor ADMIN = user("admin@test.bg").roles("ADMIN", "USER");

    @Autowired private MockMvc mockMvc;
    @Autowired private ArticleRepository articleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private SiteVisitsRepository siteVisits;
    @Autowired private VisitCounter visitCounter;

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
        open("/articles/single-article/" + this.story.getId(), status().isOk(), who);
    }

    private void open(String url, ResultMatcher expected, RequestPostProcessor... who) throws Exception {
        open(URI.create(url), expected, who);
    }

    private void open(URI url, ResultMatcher expected, RequestPostProcessor... who) throws Exception {
        var request = get(url).header("User-Agent", "Mozilla/5.0 Firefox/145.0").header("Accept-Language", "en")
                .header("Sec-Fetch-Dest", "document");
        for (final RequestPostProcessor one : who) {
            request = request.with(one);
        }
        this.mockMvc.perform(request).andExpect(expected);
    }

    /** Today's numbers for a part of the site: visitors, then pages opened. */
    private List<Integer> today(VisitedPart part) {
        this.visitCounter.save();
        return this.siteVisits.findByDateGreaterThanEqual(LocalDate.now()).stream().filter(visits -> visits.getPart() == part)
                .findFirst().map(visits -> List.of(visits.getVisitors(), visits.getOpened())).orElse(List.of(0, 0));
    }

    private static List<Integer> plus(List<Integer> numbers, int visitors, int opened) {
        return List.of(numbers.get(0) + visitors, numbers.get(1) + opened);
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
    void aStoryLinkCopiedWithASpaceOpensAndCounts() throws Exception {

        final String story = "/articles/single-article/";
        open(URI.create(story + this.story.getId() + "%20"), status().isOk(), from("8.8.8.8"));
        open(URI.create(story + "%20" + this.story.getId()), status().isOk(), from("8.8.8.8"));
        open(URI.create(story + "0x" + Long.toHexString(this.story.getId())), status().isOk(), from("9.9.9.9"));

        assertThat(words("/admin/visits")).contains(this.story.getTitle() + " 2 3 ");
    }

    @Test
    void everyPublicPageCountsForTheSite() throws Exception {

        final List<Integer> site = today(VisitedPart.SITE);
        final List<Integer> home = today(VisitedPart.HOME);
        final RequestPostProcessor visitor = from("5.5.5.5");

        open("/", status().isOk(), visitor);
        open("/about", status().isOk(), visitor);
        open("/japan/phrases", status().isOk(), visitor);
        open("/dreams", status().isOk(), from("6.6.6.6"));

        assertThat(today(VisitedPart.SITE)).isEqualTo(plus(site, 2, 4));
        assertThat(today(VisitedPart.HOME)).isEqualTo(plus(home, 1, 1));
        assertThat(words("/admin/visits")).contains("Home page ", "Whole site by day");
    }

    @Test
    void filesMissingPagesRedirectsAndAdminsDontCount() throws Exception {

        final List<Integer> site = today(VisitedPart.SITE);
        final RequestPostProcessor visitor = from("7.7.7.7");

        open("/feed.xml", status().isOk(), visitor);
        open("/sitemap.xml", status().isOk(), visitor);
        open("/robots.txt", status().isOk(), visitor);
        open("/css/admin.css", status().isOk(), visitor);
        open("/articles/single-article/999999999", status().isNotFound(), visitor);
        open("/no-such-page", status().isNotFound(), visitor);
        open("/articles/single-article", status().is3xxRedirection(), visitor);
        open("/dreams?page=999", status().is3xxRedirection(), visitor);
        open("/", status().isOk(), visitor, ADMIN);
        this.mockMvc.perform(get("/error").with(visitor).accept("text/html").header("User-Agent", "Mozilla/5.0 Firefox/145.0")
                .header("Accept-Language", "en").header("Sec-Fetch-Dest", "document")
                .requestAttr("jakarta.servlet.error.status_code", 404));

        assertThat(today(VisitedPart.SITE)).isEqualTo(site);
    }

    @Test
    void storiesNobodyOpenedAreNotListed() throws Exception {

        assertThat(words("/admin/visits?days=7")).doesNotContain(this.story.getTitle());
        assertThat(words("/admin/visits/" + this.story.getId())).contains("Today 0 0 ");
    }

    @Test
    void oddAddressesDoNoHarm() throws Exception {

        assertThat(words("/admin/visits?days=2000000000")).contains("Whole site by day");
        this.mockMvc.perform(get("/admin/visits/999999999").with(ADMIN)).andExpect(status().isNotFound());
    }

    @Test
    void onlyAdminsHaveTheMenuLink() throws Exception {

        this.mockMvc.perform(get("/about").with(ADMIN)).andExpect(content().string(containsString("/admin/visits")));
        this.mockMvc.perform(get("/about").with(user("reader@test.bg").roles("USER")))
                .andExpect(content().string(not(containsString("/admin/visits"))));
    }
}

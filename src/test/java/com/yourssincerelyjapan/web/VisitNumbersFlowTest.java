package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.SiteVisits;
import com.yourssincerelyjapan.model.entity.StoryVisits;
import com.yourssincerelyjapan.model.enums.VisitedPart;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.SiteVisitsRepository;
import com.yourssincerelyjapan.repository.StoryVisitsRepository;
import com.yourssincerelyjapan.visits.VisitCounter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The numbers an admin sees for the last 7, 30 and 90 days. Nothing here stays in the database. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class VisitNumbersFlowTest {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);

    @Autowired private MockMvc mockMvc;
    @Autowired private ArticleRepository stories;
    @Autowired private SiteVisitsRepository siteVisits;
    @Autowired private StoryVisitsRepository storyVisits;
    @Autowired private VisitCounter visitCounter;

    private final LocalDate today = LocalDate.now();
    private Article kyoto;
    private Article nara;

    @BeforeEach
    void onlyTheVisitsOfThisTest() {

        // Otherwise the page itself would save what other tests left to count.
        this.visitCounter.save();
        this.storyVisits.deleteAllInBatch();
        this.siteVisits.deleteAllInBatch();
        this.kyoto = story("Kyoto walk");
        this.nara = story("Nara deer");
    }

    private Article story(String title) {
        return this.stories.save(Article.builder().title(title).content("A quiet week on the islands of Goto.").pictures(new ArrayList<>())
                .createdOn(LocalDateTime.now()).build());
    }

    private void site(VisitedPart part, int daysAgo, int visitors, int opened) {
        this.siteVisits.saveAndFlush(new SiteVisits(part, this.today.minusDays(daysAgo), opened, visitors));
    }

    private void story(Article story, int daysAgo, int visitors, int opened) {
        this.storyVisits.saveAndFlush(new StoryVisits(story, this.today.minusDays(daysAgo), opened, visitors));
    }

    private String day(int daysAgo) {
        return daysAgo == 0 ? "Today" : this.today.minusDays(daysAgo).format(DAY);
    }

    /** The rows of a table, the words in each with single spaces between them. */
    private List<String> rows(String url, String table) throws Exception {

        final String page = this.mockMvc.perform(get(url).with(user("admin@test.bg").roles("ADMIN", "USER")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        final String body = page.split("<table class=\"table\" aria-labelledby=\"" + table + "\">")[1]
                .split("<tbody>")[1].split("</tbody>")[0];
        return Pattern.compile("<tr>(.*?)</tr>", Pattern.DOTALL).matcher(body).results()
                .map(row -> row.group(1).replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ").strip()).toList();
    }

    @Test
    void everyDaySinceCountingBeganIsThereNewestFirst() throws Exception {

        site(VisitedPart.SITE, 4, 11, 22);
        site(VisitedPart.STORIES, 4, 5, 8);
        site(VisitedPart.SITE, 2, 1234, 5678);
        site(VisitedPart.STORIES, 2, 321, 654);
        site(VisitedPart.SITE, 0, 3, 7);

        // Visitors, readers, pages opened. Nobody came on the days between.
        final List<String> expected = List.of("Today 3 0 7", day(1) + " 0 0 0", day(2) + " 1,234 321 5,678",
                day(3) + " 0 0 0", day(4) + " 11 5 22");
        assertThat(rows("/admin/visits?days=7", "by-day")).isEqualTo(expected);
        assertThat(rows("/admin/visits?days=90", "by-day")).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(ints = {7, 30, 90})
    void aPeriodEndsWithItsLastDay(int days) throws Exception {

        for (final VisitedPart part : VisitedPart.values()) {
            site(part, 0, 1, 2);
            site(part, days - 1, 10, 20);
            // One day too old.
            site(part, days, 100, 200);
        }
        story(this.kyoto, 0, 1, 2);
        story(this.kyoto, days - 1, 10, 20);
        story(this.kyoto, days, 100, 200);
        story(this.nara, days, 100, 200);

        assertThat(rows("/admin/visits?days=" + days, "by-day")).hasSize(days).startsWith("Today 1 1 2")
                .endsWith(day(days - 1) + " 10 10 20");
        assertThat(rows("/admin/visits?days=" + days, "by-page")).containsExactly("Home page 11 22", "Kyoto walk 11 22");
        assertThat(rows("/admin/visits/" + this.kyoto.getId() + "?days=" + days, "by-day")).hasSize(days)
                .startsWith("Today 1 2").endsWith(day(days - 1) + " 10 20");
    }

    @Test
    void theStoryWithTheMostVisitorsComesFirst() throws Exception {

        site(VisitedPart.SITE, 1, 9, 30);
        site(VisitedPart.HOME, 1, 4, 6);
        story(this.kyoto, 1, 2, 20);
        story(this.nara, 1, 3, 4);

        assertThat(rows("/admin/visits", "by-page")).containsExactly("Home page 4 6", "Nara deer 3 4", "Kyoto walk 2 20");
    }
}

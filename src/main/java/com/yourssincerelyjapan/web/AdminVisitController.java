package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.exception.ResourceNotFoundException;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.visits.VisitNumbers;
import com.yourssincerelyjapan.visits.VisitNumbers.Day;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

import java.util.List;

/** How many people visit the site and read the stories. Only for admins (see /admin/** in the security rules). */
@Controller
@RequestMapping("/admin/visits")
public class AdminVisitController {

    private static final List<Integer> PERIODS = List.of(7, 30, 90);
    private static final int USUAL_PERIOD = 30;

    private final VisitNumbers visitNumbers;
    private final ArticleRepository articleRepository;

    public AdminVisitController(VisitNumbers visitNumbers, ArticleRepository articleRepository) {

        this.visitNumbers = visitNumbers;
        this.articleRepository = articleRepository;
    }

    @GetMapping
    public ModelAndView wholeSite(@RequestParam(value = "days", defaultValue = "30") int days) {

        final int period = period(days);
        final VisitNumbers.Site site = this.visitNumbers.site(period);
        return page(period, site.days()).addObject("site", site);
    }

    @GetMapping("/{id}")
    public ModelAndView oneStory(@PathVariable("id") Long id, @RequestParam(value = "days", defaultValue = "30") int days) {

        final String title = this.articleRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("No story " + id)).getTitle();
        final int period = period(days);
        return page(period, this.visitNumbers.story(period, id)).addObject("storyId", id).addObject("storyTitle", title);
    }

    private static int period(int days) {
        return PERIODS.contains(days) ? days : USUAL_PERIOD;
    }

    private static ModelAndView page(int period, List<Day> days) {

        return new ModelAndView("admin-visits")
                .addObject("periods", PERIODS)
                .addObject("period", period)
                .addObject("days", days)
                // The longest bar. At least 1, to divide by.
                .addObject("most", Math.max(1, days.stream().mapToInt(Day::visitors).max().orElse(1)));
    }
}

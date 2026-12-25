package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.dto.index.GetArticleDTO;
import com.yourssincerelyjapan.service.ArticleService;
import com.yourssincerelyjapan.utils.FormText;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * Searching reads the words of every story, and anybody may search. So only a few searches run at the same time and
 * the next ones wait a moment: however many come at once, the rest of the site keeps its database connections.
 */
@Controller
public class SearchController {

    private static final int STORIES_PER_PAGE = 12;
    /** As long as the search box allows. */
    private static final int MAX_LENGTH = 100;

    static final int AT_A_TIME = 3;
    /** With more than this waiting, the next one is asked to try again at once. */
    static final int MOST_WAITING = 20;

    private final Semaphore turns = new Semaphore(AT_A_TIME, true);
    private final ArticleService articleService;
    private final long waitMillis;

    /** @param waitMillis how long a search waits for its turn */
    public SearchController(ArticleService articleService,
                            @Value("${yours.sincerely.japan.search.wait-millis:3000}") long waitMillis) {

        this.articleService = articleService;
        this.waitMillis = waitMillis;
    }

    @GetMapping("/search")
    public ModelAndView search(@RequestParam(value = "q", defaultValue = "") String text,
                               @RequestParam(value = "page", defaultValue = "0") int page) throws InterruptedException {

        final String trimmed = text.strip();
        final String searched = FormText.start(trimmed, MAX_LENGTH);
        final ModelAndView view = new ModelAndView("search").addObject("searched", searched)
                .addObject("busy", false);
        final PageRequest wanted = PageRequest.of(Math.max(page, 0), STORIES_PER_PAGE);

        if (searched.isEmpty()) {
            return view.addObject("stories", Page.<GetArticleDTO>empty(wanted));
        }
        if (this.turns.getQueueLength() >= MOST_WAITING || !this.turns.tryAcquire(this.waitMillis, TimeUnit.MILLISECONDS)) {
            view.setStatus(HttpStatus.SERVICE_UNAVAILABLE);
            return view.addObject("stories", Page.<GetArticleDTO>empty(wanted)).addObject("busy", true);
        }
        try {
            return view.addObject("stories", this.articleService.search(searched, wanted));
        } finally {
            this.turns.release();
        }
    }
}

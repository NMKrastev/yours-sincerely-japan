package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.service.ArticleService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

@Controller
public class SearchController {

    private static final int STORIES_PER_PAGE = 12;
    /** As long as the search box allows. */
    private static final int MAX_LENGTH = 100;

    private final ArticleService articleService;

    public SearchController(ArticleService articleService) {

        this.articleService = articleService;
    }

    @GetMapping("/search")
    public ModelAndView search(@RequestParam(value = "q", defaultValue = "") String text,
                               @RequestParam(value = "page", defaultValue = "0") int page) {

        final String trimmed = text.strip();
        final String searched = trimmed.substring(0, Math.min(trimmed.length(), MAX_LENGTH));

        return new ModelAndView("search")
                .addObject("searched", searched)
                .addObject("stories", this.articleService.search(searched, PageRequest.of(Math.max(page, 0), STORIES_PER_PAGE)));
    }
}

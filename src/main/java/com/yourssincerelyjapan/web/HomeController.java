package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.service.ArticleService;
import com.yourssincerelyjapan.web.view.Season;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.servlet.ModelAndView;

@Controller
public class HomeController {

    private final ArticleService articleService;

    public HomeController(ArticleService articleService) {

        this.articleService = articleService;
    }

    @GetMapping("/")
    public ModelAndView index(ModelAndView modelAndView) {

        modelAndView.addObject("stories", this.articleService.findLatestStories());
        modelAndView.addObject("season", Season.now());

        modelAndView.setViewName("index");

        return modelAndView;
    }
}

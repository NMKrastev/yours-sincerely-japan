package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.service.impl.NewsDataServiceImpl;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.ModelAndView;

@Controller
@RequestMapping("/japan")
public class NewsController {

    private final NewsDataServiceImpl newsDataService;

    public NewsController(NewsDataServiceImpl newsDataService) {
        this.newsDataService = newsDataService;
    }

    @GetMapping("/news")
    public ModelAndView news(ModelAndView modelAndView) {

        modelAndView.setViewName("news");
        modelAndView.addObject("news", this.newsDataService.getLatestNews());

        return modelAndView;
    }
}

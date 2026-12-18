package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.dto.index.GetArticleDTO;
import com.yourssincerelyjapan.service.ArticleService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.ModelAndView;

@Controller
@RequestMapping("/users")
public class UserArticleController {

    private final ArticleService articleService;

    public UserArticleController(ArticleService articleService) {

        this.articleService = articleService;
    }

    @GetMapping("/articles")
    public ModelAndView getUserArticles(ModelAndView modelAndView,
                                        @AuthenticationPrincipal UserDetails principal,
                                        @RequestParam(value = "page", defaultValue = "0") int page) {

        // Only a page number from the address: a "sort" or "size" from a visitor could cause an error page.
        final Pageable pageable = PageRequest.of(Math.max(page, 0), 6);

        final Page<GetArticleDTO> userArticles =
                this.articleService.findUserArticles(pageable, principal);

        modelAndView.addObject("userArticles", userArticles);

        modelAndView.setViewName("user-articles");

        return modelAndView;
    }
}

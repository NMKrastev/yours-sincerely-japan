package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.dto.index.GetArticleDTO;
import com.yourssincerelyjapan.model.dto.index.GetCategoryDTO;
import com.yourssincerelyjapan.service.CategoryService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.ModelAndView;

@Controller
@RequestMapping("/categories")
public class CategoryController {

    private final CategoryService categoryService;

    public CategoryController(CategoryService categoryService) {

        this.categoryService = categoryService;
    }

    @GetMapping("/all")
    public ModelAndView allCategories(ModelAndView modelAndView,
                                      @RequestParam(value = "page", defaultValue = "0") int page) {

        // Only a page number from the address: a "sort" or "size" from a visitor could cause an error page.
        final Pageable pageable = PageRequest.of(Math.max(page, 0), 5);

        final Page<GetCategoryDTO> allCategories = this.categoryService.getAllCategories(pageable);

        modelAndView.addObject("allCategories", allCategories);

        modelAndView.setViewName("all-categories");

        return modelAndView;
    }

    @GetMapping("/{category}")
    public ModelAndView category(ModelAndView modelAndView,
                                 @RequestParam(value = "page", defaultValue = "0") int page,
                                 @PathVariable("category") String categoryName) {

        // Only a page number from the address: a "sort" or "size" from a visitor could cause an error page.
        final Pageable pageable = PageRequest.of(Math.max(page, 0), 10);

        final Page<GetArticleDTO> allArticlesFromCategory =
                this.categoryService.getSingleCategoryWithAllArticles(pageable, categoryName);

        modelAndView.addObject("categoryName", categoryName);
        modelAndView.addObject("allArticlesFromCategory", allArticlesFromCategory);

        modelAndView.setViewName("category");

        return modelAndView;
    }
}

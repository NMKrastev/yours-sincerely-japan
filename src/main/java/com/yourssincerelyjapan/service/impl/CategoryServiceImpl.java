package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.exception.ResourceNotFoundException;
import com.yourssincerelyjapan.model.dto.index.GetArticleDTO;
import com.yourssincerelyjapan.model.dto.index.GetCategoryDTO;
import com.yourssincerelyjapan.model.dto.index.GetCategoryNameDTO;
import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.Category;
import com.yourssincerelyjapan.model.enums.CategoryEnum;
import com.yourssincerelyjapan.model.mapper.ArticleMapper;
import com.yourssincerelyjapan.model.mapper.CategoryMapper;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.CategoryRepository;
import com.yourssincerelyjapan.service.CategoryService;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import static com.yourssincerelyjapan.constant.AppConstants.CATEGORIES_CANNOT_BE_NULL_EMPTY;

@Service
public class CategoryServiceImpl implements CategoryService {

    private final CategoryRepository categoryRepository;
    private final ArticleRepository articleRepository;
    private final CategoryMapper categoryMapper;
    private final ArticleMapper articleMapper;

    public CategoryServiceImpl(CategoryRepository categoryRepository, ArticleRepository articleRepository,
                               CategoryMapper categoryMapper, ArticleMapper articleMapper) {

        this.categoryRepository = categoryRepository;
        this.articleRepository = articleRepository;
        this.categoryMapper = categoryMapper;
        this.articleMapper = articleMapper;
    }

    @Override
    public Category findCategoryByName(String name) {

        final CategoryEnum categoryName;
        try {
            categoryName = CategoryEnum.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ResourceNotFoundException("Category " + name + " not found");
        }

        return this.categoryRepository
                .findByName(categoryName);
    }

    @Override
    public void saveCategories(List<Category> selectedCategories) {

        this.categoryRepository.saveAll(selectedCategories);
    }

    @Override
    @Transactional(readOnly = true)
    public List<GetCategoryDTO> findFiveLatestCategoriesWithArticles() {

        return this.categoryRepository
                .findFiveLatestCategories()
                .stream()
                .map(category -> this.toCategoryDto(category,
                        this.articleRepository.findTop5ByCategoriesOrderByCreatedOnDesc(category)))
                .toList();
    }

    @Cacheable("categories")
    @Override
    public List<GetCategoryNameDTO> findAllCategoriesByName() {

        return this.categoryRepository
                .findAll()
                .stream()
                .map(this.categoryMapper::categoryToGetCategoryNameDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<GetArticleDTO> getSingleCategoryWithAllArticles(Pageable pageable, String categoryName) {

        final Category category = this.findCategoryByName(categoryName);

        final Page<Article> allCategoryArticles =
                this.articleRepository.findArticleByCategoriesOrderByCreatedOnDesc(pageable, category);

        final List<GetArticleDTO> allArticles = allCategoryArticles
                .getContent()
                .stream()
                .map(this.articleMapper::articleToGetArticleDto)
                .toList();

        return new PageImpl<>(allArticles, pageable, allCategoryArticles.getTotalElements());
    }

    @Override
    @Transactional(readOnly = true)
    public Page<GetCategoryDTO> getAllCategories(Pageable pageable) {

        final Page<Category> categories = this.categoryRepository
                .findAllByOrderByName(pageable);

        final List<GetCategoryDTO> allCategories = categories
                .stream()
                .map(category -> this.toCategoryDto(category,
                        this.articleRepository.findTop10ByCategoriesOrderByCreatedOnDesc(category)))
                .toList();

        return new PageImpl<>(allCategories, pageable, categories.getTotalElements());
    }

    @Override
    public List<Category> getSelectedCategories(List<String> selected) {

        if (!selected.isEmpty()) {

            // Mutable on purpose: Hibernate updates an article's category list in place when saving.
            return selected
                        .stream()
                        .map(this::findCategoryByName)
                        .collect(Collectors.toCollection(ArrayList::new));
        } else {

            throw new IllegalArgumentException(CATEGORIES_CANNOT_BE_NULL_EMPTY);
        }
    }

    /**
     * Recalculates each category's "latest article" date from the database: the newest article's date,
     * or null when the category has no articles left.
     */
    @Override
    @Transactional
    public void checkForCategoriesWithoutArticles() {

        final List<Category> categories = this.categoryRepository.findAll();

        for (Category category : categories) {

            final LocalDateTime latest = this.articleRepository
                    .findFirstByCategoriesOrderByCreatedOnDesc(category)
                    .map(Article::getCreatedOn)
                    .orElse(null);

            category.setLatestCreatedArticle(latest);
        }

        this.categoryRepository.saveAll(categories);
    }

    private GetCategoryDTO toCategoryDto(Category category, List<Article> latestArticles) {

        final GetCategoryDTO categoryDto = this.categoryMapper.categoryToGetCategoryDto(category);

        categoryDto.setArticles(latestArticles
                .stream()
                .map(this.articleMapper::articleToGetArticleDto)
                .toList());

        return categoryDto;
    }
}

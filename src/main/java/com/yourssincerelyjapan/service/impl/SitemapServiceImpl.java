package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.model.enums.Prefecture;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.ArticleRepository.PlaceCount;
import com.yourssincerelyjapan.service.SitemapService;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class SitemapServiceImpl implements SitemapService {

    private static final List<String> FIXED_PAGES = List.of(
            "/", "/categories/all", "/places", "/tags", "/dreams",
            "/japan/good-to-know", "/japan/history", "/japan/manners", "/japan/news", "/japan/phrases",
            "/japan/regions", "/japan/seasons",
            "/about", "/contacts", "/house-rules", "/privacy-policy");

    private final ArticleRepository articleRepository;

    public SitemapServiceImpl(ArticleRepository articleRepository) {

        this.articleRepository = articleRepository;
    }

    @Override
    public List<SitemapPage> findPages() {

        final List<SitemapPage> pages = new ArrayList<>();

        FIXED_PAGES.forEach(path -> pages.add(new SitemapPage(path, null)));

        this.articleRepository.findCategoriesWithStories().stream()
                .map(category -> "/categories/" + category.name().toLowerCase(Locale.ROOT))
                .sorted()
                .forEach(path -> pages.add(new SitemapPage(path, null)));

        this.articleRepository.countByPlace().stream()
                .map(PlaceCount::getPlace)
                .map(Prefecture::getSlug)
                .sorted()
                .forEach(slug -> pages.add(new SitemapPage("/places/" + slug, null)));

        this.articleRepository.findStoryDates().forEach(story -> {
            final LocalDateTime changed = story.getModifiedOn() == null ? story.getCreatedOn() : story.getModifiedOn();
            pages.add(new SitemapPage("/articles/single-article/" + story.getId(), changed.toLocalDate()));
        });

        return pages;
    }
}

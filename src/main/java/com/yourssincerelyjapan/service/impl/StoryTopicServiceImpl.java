package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.model.dto.index.GetArticleDTO;
import com.yourssincerelyjapan.model.enums.Prefecture;
import com.yourssincerelyjapan.model.mapper.ArticleMapper;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.ArticleRepository.TagCount;
import com.yourssincerelyjapan.service.StoryTopicService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class StoryTopicServiceImpl implements StoryTopicService {

    private final ArticleRepository articleRepository;
    private final ArticleMapper articleMapper;

    public StoryTopicServiceImpl(ArticleRepository articleRepository, ArticleMapper articleMapper) {

        this.articleRepository = articleRepository;
        this.articleMapper = articleMapper;
    }

    @Override
    public Map<Prefecture, Long> countByPlace() {

        final Map<Prefecture, Long> counts = new EnumMap<>(Prefecture.class);
        this.articleRepository.countByPlace().forEach(count -> counts.put(count.getPlace(), count.getStories()));

        return counts;
    }

    @Override
    public List<TagCount> countByTag() {

        return this.articleRepository.countByTag();
    }

    @Override
    public Page<GetArticleDTO> findAtPlace(Prefecture place, Pageable pageable) {

        return this.articleRepository.findByPlace(place, pageable).map(this.articleMapper::articleToGetArticleDto);
    }

    @Override
    public Page<GetArticleDTO> findWithTag(String tag, Pageable pageable) {

        return this.articleRepository.findByTag(tag, pageable).map(this.articleMapper::articleToGetArticleDto);
    }
}

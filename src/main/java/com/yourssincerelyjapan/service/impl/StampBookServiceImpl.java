package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.model.dto.StampDTO;
import com.yourssincerelyjapan.model.enums.Prefecture;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.service.StampBookService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.Map;

@Service
public class StampBookServiceImpl implements StampBookService {

    private final ArticleRepository articleRepository;

    public StampBookServiceImpl(ArticleRepository articleRepository) {

        this.articleRepository = articleRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Prefecture, StampDTO> findStamps(Long memberId) {

        final Map<Prefecture, StampDTO> stamps = new EnumMap<>(Prefecture.class);
        this.articleRepository.findPlacedStories(memberId).forEach(story -> stamps.putIfAbsent(story.getPlace(),
                new StampDTO(story.getId(), story.getTitle(), story.getCreatedOn())));

        return stamps;
    }
}

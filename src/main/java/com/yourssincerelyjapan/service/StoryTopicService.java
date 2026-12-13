package com.yourssincerelyjapan.service;

import com.yourssincerelyjapan.model.dto.index.GetArticleDTO;
import com.yourssincerelyjapan.model.enums.Prefecture;
import com.yourssincerelyjapan.repository.ArticleRepository.TagCount;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Map;

/** Stories by place and by tag, as readers see them. */
public interface StoryTopicService {

    /** How many stories each place has. Places without one are left out. */
    Map<Prefecture, Long> countByPlace();

    /** The most used tags first. */
    List<TagCount> countByTag();

    /** The newest first. */
    Page<GetArticleDTO> findAtPlace(Prefecture place, Pageable pageable);

    /** The newest first. */
    Page<GetArticleDTO> findWithTag(String tag, Pageable pageable);
}

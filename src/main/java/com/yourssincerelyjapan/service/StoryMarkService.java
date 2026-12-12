package com.yourssincerelyjapan.service;

import com.yourssincerelyjapan.model.dto.index.GetArticleDTO;
import com.yourssincerelyjapan.model.enums.StoryMarkKind;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Set;

/** "Save" and "I want to go": the stories members keep for themselves. */
public interface StoryMarkService {

    /** Puts the story on the list, or takes it off. Doing it twice changes nothing. */
    void mark(Long articleId, StoryMarkKind kind, boolean on, UserDetails principal);

    /** The lists this story is on; none for a visitor. */
    Set<StoryMarkKind> findMarks(Long articleId, UserDetails principal);

    /** How many members want to go. Who they are is never shown. */
    long countWantToGo(Long articleId);

    Page<GetArticleDTO> findStories(StoryMarkKind kind, Pageable pageable, UserDetails principal);
}

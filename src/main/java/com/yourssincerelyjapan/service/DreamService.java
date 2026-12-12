package com.yourssincerelyjapan.service;

import com.yourssincerelyjapan.model.dto.DreamDTO;
import com.yourssincerelyjapan.model.dto.DreamFormDTO;
import com.yourssincerelyjapan.repository.ArticleRepository.StoryTitle;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.List;

/** Trips members dream of. The viewer (principal) is empty for visitors. */
public interface DreamService {

    /** Everybody's dreams, the newest first. */
    Page<DreamDTO> findDreams(Pageable pageable, UserDetails principal);

    /** One member's six newest dreams, for their page. */
    List<DreamDTO> findNewestDreamsOf(Long memberId, UserDetails principal);

    DreamDTO findDream(Long id, UserDetails principal);

    Long create(DreamFormDTO form, UserDetails principal);

    /** Only its writer or an admin. Its photo goes too. */
    void delete(Long id, UserDetails principal);

    /** Shares somebody else's dream, or stops. Doing it twice changes nothing. */
    void meToo(Long id, boolean on, UserDetails principal);

    /** Only its writer. storyId: their own story about the trip, or empty. */
    void cameTrue(Long id, boolean on, Long storyId, UserDetails principal);

    List<StoryTitle> findOwnStories(UserDetails principal);
}

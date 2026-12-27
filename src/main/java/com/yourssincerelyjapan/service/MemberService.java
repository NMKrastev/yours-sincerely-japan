package com.yourssincerelyjapan.service;

import com.yourssincerelyjapan.model.dto.MemberDTO;
import com.yourssincerelyjapan.model.dto.index.GetArticleDTO;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.List;

/** Members' public pages, and following. The viewer (principal) is empty for visitors. */
public interface MemberService {

    /** Only members whose name already stands somewhere on the site have a page for others. */
    MemberDTO findMember(Long id, UserDetails principal);

    Page<GetArticleDTO> findStories(Long memberId, Pageable pageable);

    Long findOwnId(UserDetails principal);

    /** Follows a member, or stops. Doing it twice changes nothing. */
    void follow(Long id, boolean on, UserDetails principal);

    /** The members the viewer follows, by name. */
    List<MemberDTO> findFollowed(UserDetails principal);

    /** The stories of the members the viewer follows, the newest first. */
    Page<GetArticleDTO> findFollowedStories(Pageable pageable, UserDetails principal);

    /** Returns false when the text is too long. Empty text removes it. */
    boolean updateAbout(String about, UserDetails principal);

    /** Whether the member gets an email when somebody comments on their story or replies to them. */
    void updateCommentEmails(boolean on, UserDetails principal);

    /** For admins: takes away a text that goes against the house rules. */
    void clearAbout(Long id);
}

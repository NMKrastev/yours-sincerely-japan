package com.yourssincerelyjapan.service;

import com.yourssincerelyjapan.model.dto.NotificationDTO;
import com.yourssincerelyjapan.model.entity.Comment;
import com.yourssincerelyjapan.model.entity.Dream;
import com.yourssincerelyjapan.model.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;

/** What's new for a member. Nobody is told about what they did themselves. */
public interface NotificationService {

    /**
     * Tells the story's writer about a new comment, and the others in its conversation about a new reply.
     *
     * @param conversation the members who wrote in the conversation before; empty for a comment that starts one
     */
    void commented(Comment comment, Collection<User> conversation);

    void meToo(Dream dream, User by, boolean on);

    void followed(User member, User by, boolean on);

    /** The newest first. Afterwards everything counts as seen. */
    Page<NotificationDTO> readNotifications(Pageable pageable, UserDetails principal);

    /** For the menu on every page: 0 for visitors. */
    long countUnread(Authentication authentication);
}

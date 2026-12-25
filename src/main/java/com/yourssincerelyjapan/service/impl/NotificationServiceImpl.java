package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.model.dto.NotificationDTO;
import com.yourssincerelyjapan.model.entity.Comment;
import com.yourssincerelyjapan.model.entity.Dream;
import com.yourssincerelyjapan.model.entity.Notification;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.NotificationKind;
import com.yourssincerelyjapan.repository.NotificationRepository;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.service.NotificationService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class NotificationServiceImpl implements NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;

    public NotificationServiceImpl(NotificationRepository notificationRepository, UserRepository userRepository) {

        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
    }

    @Override
    @Transactional
    public void commented(Comment comment, Collection<User> conversation) {

        // One notification each, also for a writer who takes part in the conversation under their own story.
        final Set<Long> told = new HashSet<>();
        told.add(comment.getUser().getId());

        conversation.stream()
                .filter(member -> told.add(member.getId()))
                .forEach(member -> this.save(member, comment.getUser(), NotificationKind.REPLY, comment, null));

        final User writer = comment.getArticle().getUser();
        if (writer != null && told.add(writer.getId())) {
            this.save(writer, comment.getUser(), NotificationKind.COMMENT, comment, null);
        }
    }

    @Override
    @Transactional
    public void meToo(Dream dream, User by, boolean on) {

        if (on) {
            this.save(dream.getUser(), by, NotificationKind.ME_TOO, null, dream);
        } else {
            this.notificationRepository.deleteByKindAndActor_IdAndDream_Id(NotificationKind.ME_TOO, by.getId(), dream.getId());
        }
    }

    @Override
    @Transactional
    public void followed(User member, User by, boolean on) {

        if (on) {
            this.save(member, by, NotificationKind.FOLLOW, null, null);
        } else {
            this.notificationRepository.deleteByKindAndActor_IdAndUser_Id(NotificationKind.FOLLOW, by.getId(), member.getId());
        }
    }

    @Override
    @Transactional
    public Page<NotificationDTO> readNotifications(Pageable pageable, UserDetails principal) {

        final User user = this.userRepository.findByEmail(principal.getUsername()).orElseThrow();
        final Page<Notification> shown = this.notificationRepository.findVisible(principal.getUsername(), pageable);
        final Page<NotificationDTO> notifications = shown.map(NotificationServiceImpl::toDto);

        // Only what this page shows counts as read: the unread ones on later pages keep the count in the menu.
        final List<Long> ids = shown.map(Notification::getId).getContent();
        if (!ids.isEmpty()) {
            this.notificationRepository.markRead(user.getId(), ids, LocalDateTime.now());
        }

        return notifications;
    }

    /** Not in a transaction: it is on every page, and starting and ending one costs more than the one query. */
    @Override
    public long countUnread(Authentication authentication) {

        return authentication == null || authentication instanceof AnonymousAuthenticationToken ? 0
                : this.notificationRepository.countUnread(authentication.getName());
    }

    private void save(User user, User actor, NotificationKind kind, Comment comment, Dream dream) {

        this.notificationRepository.save(Notification.builder()
                .user(user)
                .actor(actor)
                .kind(kind)
                .comment(comment)
                .dream(dream)
                .createdOn(LocalDateTime.now())
                .build());
    }

    private static NotificationDTO toDto(Notification notification) {

        final NotificationKind kind = notification.getKind();
        final User actor = notification.getActor();
        final Comment comment = notification.getComment();
        final Dream dream = notification.getDream();
        final boolean named = kind != NotificationKind.FOLLOW;

        return new NotificationDTO(kind,
                named ? actor.getId() : null,
                named ? actor.getFullName() : null,
                named && actor.getProfilePicture() != null ? actor.getProfilePicture().getId() : null,
                comment == null ? null : comment.getArticle().getTitle(),
                comment != null ? comment.getCommentContent() : dream != null ? dream.getWords() : null,
                comment != null && comment.getReplyTo() != null && comment.getReplyTo().getUser() != null
                        && comment.getReplyTo().getUser().getId().equals(notification.getUser().getId()),
                comment != null ? "/comments/" + comment.getId() : dream != null ? "/dreams/" + dream.getId() : "/users/page",
                notification.getCreatedOn(),
                notification.getReadOn() == null);
    }
}

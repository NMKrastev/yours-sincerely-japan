package com.yourssincerelyjapan.model.dto;

import com.yourssincerelyjapan.model.enums.NotificationKind;

import java.time.LocalDateTime;

/**
 * Something new for a member.
 *
 * @param actorId   who did it; empty for a new follower, who is not named
 * @param title     the story it is about (COMMENT and REPLY)
 * @param words     the comment, or the dream
 * @param ownThread for REPLY: the member started the conversation, rather than joined it
 * @param link      where to see it
 * @param unread    the member hadn't seen it yet
 */
public record NotificationDTO(NotificationKind kind, Long actorId, String actor, Long actorPictureId, String title,
                              String words, boolean ownThread, String link, LocalDateTime createdOn, boolean unread) {
}

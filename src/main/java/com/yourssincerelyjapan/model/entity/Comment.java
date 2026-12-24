package com.yourssincerelyjapan.model.entity;

import java.util.Comparator;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.annotations.OnDelete;
import jakarta.persistence.*;
import jakarta.validation.constraints.Size;
import lombok.*;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "comments")
public class Comment extends BaseEntity {

    /** The order to delete comments in: a comment takes its replies with it, so those must be gone by then. */
    public static final Comparator<Comment> REPLIES_FIRST = Comparator.comparing(comment -> comment.getReplyTo() == null);

    @Column(name = "comment_content",nullable = false, columnDefinition = "LONGTEXT")
    @Size(min = 1)
    private String commentContent;

    @Column(name = "created_on")
    private LocalDateTime createdOn;

    @Column(name = "modified_on")
    private LocalDateTime modifiedOn;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "article_id")
    private Article article;

    /** The comment that started the conversation; empty for that comment itself. Replies go when it goes. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reply_to_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Comment replyTo;
}

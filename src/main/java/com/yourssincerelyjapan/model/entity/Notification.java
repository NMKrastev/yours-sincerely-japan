package com.yourssincerelyjapan.model.entity;

import com.yourssincerelyjapan.model.enums.NotificationKind;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/** Something new for a member (user) that somebody else (actor) did. It goes with what it is about. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "notifications")
public class Notification extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "actor_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User actor;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private NotificationKind kind;

    /** For COMMENT and REPLY. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "comment_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Comment comment;

    /** For ME_TOO. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dream_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Dream dream;

    @Column(name = "created_on", nullable = false)
    private LocalDateTime createdOn;

    /** Empty until the member has seen it. */
    @Column(name = "read_on")
    private LocalDateTime readOn;
}

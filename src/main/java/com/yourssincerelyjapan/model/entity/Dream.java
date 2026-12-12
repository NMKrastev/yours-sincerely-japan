package com.yourssincerelyjapan.model.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.LocalDateTime;

/** A trip a member dreams of, in a few words. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "dreams")
public class Dream extends BaseEntity {

    public static final int MAX_LENGTH = 280;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Column(nullable = false, length = MAX_LENGTH)
    private String words;

    /** Stored and served like the photos of stories. */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "picture_id")
    private ArticlePicture picture;

    /** Set once the trip has happened. */
    @Column(name = "came_true_on")
    private LocalDateTime cameTrueOn;

    /** The member's story about the trip, if they chose one. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "story_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Article story;

    @Column(name = "created_on", nullable = false)
    private LocalDateTime createdOn;
}

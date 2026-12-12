package com.yourssincerelyjapan.model.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.LocalDateTime;

/** A member who shares somebody else's dream. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "dream_me_toos", uniqueConstraints =
        @UniqueConstraint(name = "uk_dream_me_toos", columnNames = {"dream_id", "user_id"}))
public class DreamMeToo extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "dream_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Dream dream;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Column(name = "created_on", nullable = false)
    private LocalDateTime createdOn;
}

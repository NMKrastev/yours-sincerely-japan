package com.yourssincerelyjapan.model.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.LocalDate;

/** How often a story was opened on one day, and by how many different visitors. Goes with the story. */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "story_visits", uniqueConstraints =
        @UniqueConstraint(name = "uk_story_visits", columnNames = {"article_id", "visit_date"}))
public class StoryVisits extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "article_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Article article;

    @Column(name = "visit_date", nullable = false)
    private LocalDate date;

    @Column(nullable = false)
    private int opened;

    @Column(nullable = false)
    private int visitors;
}

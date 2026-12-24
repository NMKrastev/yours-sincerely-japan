package com.yourssincerelyjapan.model.entity;

import java.util.Set;
import java.util.LinkedHashSet;
import org.hibernate.type.SqlTypes;
import org.hibernate.annotations.JdbcTypeCode;
import com.yourssincerelyjapan.model.enums.Prefecture;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "articles")
public class Article extends BaseEntity {

    @Column(nullable = false)
    @Size(min = 1, max = 50)
    private String title;

    @Column(nullable = false, columnDefinition = "LONGTEXT")
    @Size(min = 20)
    private String content;

    @ManyToMany
    @JoinTable(name = "articles_categories",
            joinColumns = @JoinColumn(name = "article_id"),
            inverseJoinColumns = @JoinColumn(name = "category_id"),
            uniqueConstraints = @UniqueConstraint(columnNames = {"article_id", "category_id"}))
    @Builder.Default
    private List<Category> categories = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 20)
    private Prefecture place;

    /** In small letters, see Tags. */
    @ElementCollection
    @CollectionTable(name = "articles_tags", joinColumns = @JoinColumn(name = "article_id"))
    @Column(name = "tag", length = 30, nullable = false)
    @OrderBy
    @Builder.Default
    private Set<String> tags = new LinkedHashSet<>();

    @Column(name = "created_on")
    @NotNull
    private LocalDateTime createdOn;

    @Column(name = "modified_on")
    private LocalDateTime modifiedOn;

    @OneToMany
    @JoinTable(name = "articles__articles_pictures",
            joinColumns = @JoinColumn(name = "article_id"),
            inverseJoinColumns = @JoinColumn(name = "picture_id"))
    private List<ArticlePicture> pictures;

    @ManyToOne
    private User user;

    @OneToMany(mappedBy = "article")
    @Builder.Default
    private List<Comment> comments = new ArrayList<>();
}

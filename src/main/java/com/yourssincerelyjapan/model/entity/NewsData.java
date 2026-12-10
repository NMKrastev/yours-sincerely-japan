package com.yourssincerelyjapan.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "news_data")
public class NewsData extends BaseEntity {

    @Column(name = "fetch_article_id")
    private String fetchArticleId;

    @Column
    private String title;

    @Column(name = "news_url", length = 2048)
    private String newsUrl;

    @Column(columnDefinition = "LONGTEXT")
    private String description;

    @Column(name = "image_url", length = 2048)
    private String imageUrl;

    @Column(name = "created_on")
    private LocalDateTime createdOn;
}

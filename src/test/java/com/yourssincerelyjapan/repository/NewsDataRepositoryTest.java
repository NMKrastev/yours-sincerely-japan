package com.yourssincerelyjapan.repository;

import com.yourssincerelyjapan.model.entity.NewsData;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class NewsDataRepositoryTest {

    @Autowired
    private NewsDataRepository newsDataRepository;

    @Test
    void savesNewsWithUrlsLongerThan255Characters() {
        final String longUrl = "https://example.com/images/" + "a".repeat(1500) + ".jpg";

        final NewsData news = new NewsData();
        news.setFetchArticleId(UUID.randomUUID().toString());
        news.setTitle("Long URL news");
        news.setNewsUrl(longUrl);
        news.setImageUrl(longUrl);
        news.setCreatedOn(LocalDateTime.now());

        final NewsData saved = this.newsDataRepository.saveAndFlush(news);

        assertThat(this.newsDataRepository.findById(saved.getId()))
                .hasValueSatisfying(n -> assertThat(n.getImageUrl()).isEqualTo(longUrl));
    }
}

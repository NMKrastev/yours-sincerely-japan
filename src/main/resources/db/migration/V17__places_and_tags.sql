-- Where in Japan a story happens: a name from Prefecture.java, or nothing.
ALTER TABLE articles
    ADD COLUMN place VARCHAR(20) NULL,
    ADD INDEX ix_articles_place (place);

-- A story's tags, in small letters. Compared exactly, so two tags that differ only in an accent can't clash.
CREATE TABLE articles_tags
(
    article_id BIGINT                                                NOT NULL,
    tag        VARCHAR(30) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    PRIMARY KEY (article_id, tag),
    INDEX ix_articles_tags_tag (tag),
    CONSTRAINT fk_articles_tags_article FOREIGN KEY (article_id) REFERENCES articles (id) ON DELETE CASCADE
) ENGINE = InnoDB;

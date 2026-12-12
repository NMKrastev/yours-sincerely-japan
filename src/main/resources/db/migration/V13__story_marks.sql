-- Stories members keep for themselves: SAVED to read again, WANT_TO_GO for places on their wish list.
-- A mark goes when its story or its member goes.
CREATE TABLE story_marks
(
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    user_id    BIGINT      NOT NULL,
    article_id BIGINT      NOT NULL,
    kind       VARCHAR(20) NOT NULL,
    created_on DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_story_marks UNIQUE (user_id, article_id, kind),
    CONSTRAINT fk_story_marks_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_story_marks_article FOREIGN KEY (article_id) REFERENCES articles (id) ON DELETE CASCADE
) ENGINE = InnoDB;

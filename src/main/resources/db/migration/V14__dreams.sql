-- Trips members dream of: a few words and maybe a photo. came_true_on is set once the trip has happened,
-- and story_id may then point to the story about it.
CREATE TABLE dreams
(
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    user_id      BIGINT       NOT NULL,
    words        VARCHAR(280) NOT NULL,
    picture_id   BIGINT       NULL,
    story_id     BIGINT       NULL,
    came_true_on DATETIME(6)  NULL,
    created_on   DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_dreams_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_dreams_picture FOREIGN KEY (picture_id) REFERENCES article_pictures (id),
    CONSTRAINT fk_dreams_story FOREIGN KEY (story_id) REFERENCES articles (id) ON DELETE SET NULL
) ENGINE = InnoDB;

-- "Me too": members who share somebody's dream.
CREATE TABLE dream_me_toos
(
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    dream_id   BIGINT      NOT NULL,
    user_id    BIGINT      NOT NULL,
    created_on DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_dream_me_toos UNIQUE (dream_id, user_id),
    CONSTRAINT fk_dream_me_toos_dream FOREIGN KEY (dream_id) REFERENCES dreams (id) ON DELETE CASCADE,
    CONSTRAINT fk_dream_me_toos_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE = InnoDB;

-- Dreams can be reported like stories and comments.
ALTER TABLE reports
    ADD COLUMN dream_id BIGINT NULL AFTER comment_id,
    ADD CONSTRAINT fk_reports_dream FOREIGN KEY (dream_id) REFERENCES dreams (id) ON DELETE CASCADE;

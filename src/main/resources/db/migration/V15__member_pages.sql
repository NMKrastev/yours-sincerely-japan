-- A few words about themselves on a member's public page.
ALTER TABLE users
    ADD COLUMN about VARCHAR(300) NULL;

-- Who follows whom. Only the follower sees their list; others see how many follow a member.
CREATE TABLE follows
(
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    follower_id BIGINT      NOT NULL,
    member_id   BIGINT      NOT NULL,
    created_on  DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_follows UNIQUE (follower_id, member_id),
    CONSTRAINT fk_follows_follower FOREIGN KEY (follower_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_follows_member FOREIGN KEY (member_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE = InnoDB;

-- A reply belongs to the comment that started the conversation. Replies have no replies of their own.
-- When that comment goes, its replies go too.
ALTER TABLE comments
    ADD COLUMN reply_to_id BIGINT NULL,
    ADD CONSTRAINT fk_comments_reply_to FOREIGN KEY (reply_to_id) REFERENCES comments (id) ON DELETE CASCADE;

-- What's new for a member (user_id): what somebody else (actor_id) did. A notification goes with what it is about.
CREATE TABLE notifications
(
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    user_id    BIGINT      NOT NULL,
    actor_id   BIGINT      NOT NULL,
    kind       VARCHAR(20) NOT NULL,
    comment_id BIGINT      NULL,
    dream_id   BIGINT      NULL,
    created_on DATETIME(6) NOT NULL,
    read_on    DATETIME(6) NULL,
    PRIMARY KEY (id),
    INDEX ix_notifications_unread (user_id, read_on),
    CONSTRAINT fk_notifications_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_notifications_actor FOREIGN KEY (actor_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_notifications_comment FOREIGN KEY (comment_id) REFERENCES comments (id) ON DELETE CASCADE,
    CONSTRAINT fk_notifications_dream FOREIGN KEY (dream_id) REFERENCES dreams (id) ON DELETE CASCADE
) ENGINE = InnoDB;

-- Reports from readers about a story or a comment, kept until an admin has dealt with them.
-- Exactly one of article_id and comment_id is set. When the story or comment goes, its reports go too;
-- when the reporter's account goes, the report stays without a name. reporter_id is also empty for visitors.
CREATE TABLE reports
(
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    article_id  BIGINT       NULL,
    comment_id  BIGINT       NULL,
    reporter_id BIGINT       NULL,
    reason      VARCHAR(20)  NOT NULL,
    note        VARCHAR(500) NULL,
    created_on  DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_reports_article FOREIGN KEY (article_id) REFERENCES articles (id) ON DELETE CASCADE,
    CONSTRAINT fk_reports_comment FOREIGN KEY (comment_id) REFERENCES comments (id) ON DELETE CASCADE,
    CONSTRAINT fk_reports_reporter FOREIGN KEY (reporter_id) REFERENCES users (id) ON DELETE SET NULL
) ENGINE = InnoDB;

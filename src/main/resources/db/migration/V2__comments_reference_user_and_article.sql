-- A comment's author and article become plain columns on comments, replacing two join tables
-- whose column names were swapped (users_comments.user_id held the comment id, comment_id the user id;
-- the same for articles_comments).

ALTER TABLE comments
    ADD COLUMN user_id    BIGINT NULL,
    ADD COLUMN article_id BIGINT NULL;

UPDATE comments c
    JOIN users_comments uc ON uc.user_id = c.id
SET c.user_id = uc.comment_id;

UPDATE comments c
    JOIN articles_comments ac ON ac.article_id = c.id
SET c.article_id = ac.comment_id;

ALTER TABLE comments
    ADD CONSTRAINT fk_comments_user FOREIGN KEY (user_id) REFERENCES users (id),
    ADD CONSTRAINT fk_comments_article FOREIGN KEY (article_id) REFERENCES articles (id);

DROP TABLE users_comments;
DROP TABLE articles_comments;

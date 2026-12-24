-- A story is in a category once, and a member has a role once. Rows that are there twice go first: the numbers are
-- only for telling them apart.
ALTER TABLE articles_categories
    ADD COLUMN row_number_here BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY;
DELETE again
FROM articles_categories again
         JOIN articles_categories kept ON kept.article_id = again.article_id AND kept.category_id = again.category_id
WHERE kept.row_number_here < again.row_number_here;
ALTER TABLE articles_categories
    DROP COLUMN row_number_here,
    ADD PRIMARY KEY (article_id, category_id);

ALTER TABLE users_roles
    ADD COLUMN row_number_here BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY;
DELETE again
FROM users_roles again
         JOIN users_roles kept ON kept.user_id = again.user_id AND kept.role_id = again.role_id
WHERE kept.row_number_here < again.row_number_here;
ALTER TABLE users_roles
    DROP COLUMN row_number_here,
    ADD PRIMARY KEY (user_id, role_id);

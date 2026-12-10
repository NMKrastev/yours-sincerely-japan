-- Roles and categories the app needs (previously data.sql on every start). Existing rows are kept.

INSERT IGNORE INTO roles (name)
VALUES ('ADMIN'),
       ('USER');

INSERT IGNORE INTO categories (name, latest_created_article)
VALUES ('TRAVEL', NULL),
       ('CARS', NULL),
       ('TIPS', NULL),
       ('GUIDES', NULL),
       ('FOOD', NULL),
       ('LIFE', NULL),
       ('WORK', NULL);

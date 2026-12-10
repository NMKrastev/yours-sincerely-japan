-- The schema as Hibernate created it before migrations were introduced.
-- Existing databases are baselined at version 1 (spring.flyway.baseline-on-migrate), so this runs only on new databases.

CREATE TABLE roles (
    id   BIGINT NOT NULL AUTO_INCREMENT,
    name ENUM ('ADMIN','USER') NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_roles_name UNIQUE (name)
) ENGINE = InnoDB;

CREATE TABLE categories (
    id                     BIGINT NOT NULL AUTO_INCREMENT,
    latest_created_article DATETIME(6) NULL,
    name                   ENUM ('CARS','FOOD','GUIDES','LIFE','TIPS','TRAVEL','WORK') NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_categories_name UNIQUE (name)
) ENGINE = InnoDB;

CREATE TABLE profile_pictures (
    id         BIGINT NOT NULL AUTO_INCREMENT,
    image_data LONGTEXT NULL,
    name       VARCHAR(255) NULL,
    type       VARCHAR(255) NULL,
    PRIMARY KEY (id)
) ENGINE = InnoDB;

CREATE TABLE users (
    id                 BIGINT       NOT NULL AUTO_INCREMENT,
    created_on         DATETIME(6)  NOT NULL,
    email              VARCHAR(255) NOT NULL,
    enabled            BIT(1)       NULL,
    full_name          VARCHAR(255) NOT NULL,
    modified_on        DATETIME(6)  NULL,
    password           VARCHAR(255) NOT NULL,
    profile_picture_id BIGINT       NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT uk_users_profile_picture UNIQUE (profile_picture_id),
    CONSTRAINT fk_users_profile_picture FOREIGN KEY (profile_picture_id) REFERENCES profile_pictures (id)
) ENGINE = InnoDB;

CREATE TABLE users_roles (
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    CONSTRAINT fk_users_roles_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_users_roles_role FOREIGN KEY (role_id) REFERENCES roles (id)
) ENGINE = InnoDB;

CREATE TABLE users_account_confirmation (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    created_on DATETIME(6)  NOT NULL,
    token      VARCHAR(255) NOT NULL,
    user_id    BIGINT       NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_confirmation_token UNIQUE (token),
    CONSTRAINT uk_confirmation_user UNIQUE (user_id),
    CONSTRAINT fk_confirmation_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE = InnoDB;

CREATE TABLE articles (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    content     LONGTEXT    NOT NULL,
    created_on  DATETIME(6) NOT NULL,
    modified_on DATETIME(6) NULL,
    title       VARCHAR(50) NOT NULL,
    user_id     BIGINT      NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_articles_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE = InnoDB;

CREATE TABLE article_pictures (
    id         BIGINT NOT NULL AUTO_INCREMENT,
    image_data LONGTEXT NULL,
    name       VARCHAR(255) NULL,
    type       VARCHAR(255) NULL,
    PRIMARY KEY (id)
) ENGINE = InnoDB;

CREATE TABLE articles__articles_pictures (
    article_id BIGINT NOT NULL,
    picture_id BIGINT NOT NULL,
    CONSTRAINT uk_articles_pictures_picture UNIQUE (picture_id),
    CONSTRAINT fk_articles_pictures_article FOREIGN KEY (article_id) REFERENCES articles (id),
    CONSTRAINT fk_articles_pictures_picture FOREIGN KEY (picture_id) REFERENCES article_pictures (id)
) ENGINE = InnoDB;

CREATE TABLE articles_categories (
    article_id  BIGINT NOT NULL,
    category_id BIGINT NOT NULL,
    CONSTRAINT fk_articles_categories_article FOREIGN KEY (article_id) REFERENCES articles (id),
    CONSTRAINT fk_articles_categories_category FOREIGN KEY (category_id) REFERENCES categories (id)
) ENGINE = InnoDB;

CREATE TABLE comments (
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    comment_content LONGTEXT    NOT NULL,
    created_on      DATETIME(6) NULL,
    modified_on     DATETIME(6) NULL,
    PRIMARY KEY (id)
) ENGINE = InnoDB;

-- These two join tables have their column names swapped (fixed in V2):
-- users_comments.user_id holds the comment id and users_comments.comment_id the user id; the same for articles_comments.
CREATE TABLE users_comments (
    comment_id BIGINT NULL,
    user_id    BIGINT NOT NULL,
    PRIMARY KEY (user_id),
    CONSTRAINT fk_users_comments_user FOREIGN KEY (comment_id) REFERENCES users (id),
    CONSTRAINT fk_users_comments_comment FOREIGN KEY (user_id) REFERENCES comments (id)
) ENGINE = InnoDB;

CREATE TABLE articles_comments (
    comment_id BIGINT NULL,
    article_id BIGINT NOT NULL,
    PRIMARY KEY (article_id),
    CONSTRAINT fk_articles_comments_article FOREIGN KEY (comment_id) REFERENCES articles (id),
    CONSTRAINT fk_articles_comments_comment FOREIGN KEY (article_id) REFERENCES comments (id)
) ENGINE = InnoDB;

CREATE TABLE emails (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    created_on  DATETIME(6)  NULL,
    content     VARCHAR(255) NULL,
    email_from  VARCHAR(255) NULL,
    subject     VARCHAR(255) NULL,
    email_to    VARCHAR(255) NULL,
    received    BIT(1)       NULL,
    received_on DATETIME(6)  NULL,
    sent        BIT(1)       NULL,
    PRIMARY KEY (id)
) ENGINE = InnoDB;

CREATE TABLE news_data (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    created_on       DATETIME(6)  NULL,
    description      LONGTEXT     NULL,
    fetch_article_id VARCHAR(255) NULL,
    image_url        VARCHAR(255) NULL,
    news_url         VARCHAR(255) NULL,
    title            VARCHAR(255) NULL,
    PRIMARY KEY (id)
) ENGINE = InnoDB;

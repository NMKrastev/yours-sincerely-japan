-- How often each story was opened on a day, and by how many different visitors. Only numbers: nothing about who they were.
CREATE TABLE story_visits
(
    id         BIGINT NOT NULL AUTO_INCREMENT,
    article_id BIGINT NOT NULL,
    visit_date DATE   NOT NULL,
    opened     INT    NOT NULL,
    visitors   INT    NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_story_visits UNIQUE (article_id, visit_date),
    INDEX ix_story_visits_date (visit_date),
    CONSTRAINT fk_story_visits_article FOREIGN KEY (article_id) REFERENCES articles (id) ON DELETE CASCADE
) ENGINE = InnoDB;

-- The same for more than one page together (part, a name from VisitedPart.java): the whole site, all stories, the home page.
-- Somebody who reads three stories is one visitor here. Stays when a story is deleted.
CREATE TABLE site_visits
(
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    part       VARCHAR(20) NOT NULL,
    visit_date DATE        NOT NULL,
    opened     INT         NOT NULL,
    visitors   INT         NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_site_visits UNIQUE (part, visit_date)
) ENGINE = InnoDB;

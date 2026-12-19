-- The home page, the RSS feed and "More stories" ask for the few newest stories. With this index MySQL can read
-- only those, instead of reading and sorting all of them.
ALTER TABLE articles
    ADD INDEX ix_articles_created_on (created_on);

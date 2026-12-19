-- The home page, the RSS feed, the sitemap and "More stories" ask for the newest stories. With this index MySQL
-- reads only those, instead of reading and sorting all of them.
ALTER TABLE articles
    ADD INDEX ix_articles_created_on (created_on);

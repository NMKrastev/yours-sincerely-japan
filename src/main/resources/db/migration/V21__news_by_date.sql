-- The news page asks for the ten newest, and old news is deleted by date. With this index MySQL reads only those rows.
ALTER TABLE news_data
    ADD INDEX ix_news_data_created_on (created_on);

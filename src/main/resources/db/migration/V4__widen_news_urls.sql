-- News image and article URLs can be longer than 255 characters; one long URL made the whole news batch fail.
ALTER TABLE news_data
    MODIFY news_url  VARCHAR(2048) NULL,
    MODIFY image_url VARCHAR(2048) NULL;

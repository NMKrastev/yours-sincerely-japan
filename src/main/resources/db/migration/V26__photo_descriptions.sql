-- What a photo in a story shows, in the writer's words, for people who can't see it. Empty: the page says "<title>, photo 1".
ALTER TABLE article_pictures
    ADD COLUMN description VARCHAR(200) NULL;

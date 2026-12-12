-- Pictures move from base64 text in the database to files on disk (a Docker volume on the server).
-- stored_on_disk = 1: the files exist and are served. Older pictures are copied to disk at startup;
-- their image_data stays for now as a fallback and is removed in a later migration.
ALTER TABLE article_pictures
    ADD COLUMN stored_on_disk BIT(1) NOT NULL DEFAULT b'0';

ALTER TABLE profile_pictures
    ADD COLUMN stored_on_disk BIT(1) NOT NULL DEFAULT b'0';

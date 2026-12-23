-- Pictures are files on disk (see V9__pictures_on_disk.sql). V19 emptied these columns, and no version of the site since
-- then has read them, so the version before this one can still start without them.
ALTER TABLE article_pictures
    DROP COLUMN image_data;

ALTER TABLE profile_pictures
    DROP COLUMN image_data;

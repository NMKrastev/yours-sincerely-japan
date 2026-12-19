-- The old copies of pictures whose files are on disk (see V9__pictures_on_disk.sql). The site no longer reads
-- image_data. The empty column stays for now, so the version before this one can still start after a rollback.
UPDATE article_pictures SET image_data = NULL WHERE stored_on_disk = b'1' AND image_data IS NOT NULL;
UPDATE profile_pictures SET image_data = NULL WHERE stored_on_disk = b'1' AND image_data IS NOT NULL;

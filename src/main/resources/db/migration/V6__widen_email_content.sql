-- Stored emails were cut at 255 characters: longer contact messages and the plain-text
-- version of the site's own emails could not be saved.
ALTER TABLE emails
    MODIFY content VARCHAR(5000) NULL;

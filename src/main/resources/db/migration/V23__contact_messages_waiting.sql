-- A contact message is saved before it is emailed to the site's inbox. While it waits here, it is tried again.
ALTER TABLE emails
    ADD COLUMN waiting BIT(1) NOT NULL DEFAULT 0;

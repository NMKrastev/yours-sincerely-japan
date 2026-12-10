-- The home page now orders categories by their newest article directly, so the stored copy of that date is gone.
ALTER TABLE categories
    DROP COLUMN latest_created_article;

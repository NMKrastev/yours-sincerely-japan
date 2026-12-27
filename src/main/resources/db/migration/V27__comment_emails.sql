-- Whether a member wants an email when somebody comments on their story or replies to them.
ALTER TABLE users
    ADD COLUMN comment_emails BIT(1) NOT NULL DEFAULT b'1';

-- An email change waits here until the link sent to the new address is clicked.
ALTER TABLE users
    ADD COLUMN pending_email              VARCHAR(255) NULL,
    ADD COLUMN pending_email_token        VARCHAR(64)  NULL,
    ADD COLUMN pending_email_requested_on DATETIME(6)  NULL,
    ADD CONSTRAINT uk_users_pending_email_token UNIQUE (pending_email_token);

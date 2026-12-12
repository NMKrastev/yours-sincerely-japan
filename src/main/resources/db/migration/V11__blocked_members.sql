-- A blocked member can't sign in until an admin unblocks them. This is separate from "enabled", which means the
-- email address is confirmed and which a password reset switches back on.
-- posts_hidden = 1: their stories and comments are shown to admins only.
ALTER TABLE users
    ADD COLUMN blocked_on     DATETIME(6) NULL,
    ADD COLUMN blocked_reason VARCHAR(20) NULL,
    ADD COLUMN posts_hidden   BIT(1)      NOT NULL DEFAULT b'0';

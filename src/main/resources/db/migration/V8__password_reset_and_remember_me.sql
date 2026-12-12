-- Forgot password: the SHA-256 hash of the secret in the emailed link (never the secret itself), valid for an hour.
ALTER TABLE users
    ADD COLUMN password_reset_token_hash   VARCHAR(64) NULL,
    ADD COLUMN password_reset_requested_on DATETIME(6) NULL,
    ADD CONSTRAINT uk_users_password_reset_token_hash UNIQUE (password_reset_token_hash);

-- "Keep me signed in": one row per browser that chose it (Spring Security's persistent remember-me tokens).
CREATE TABLE persistent_logins
(
    series    VARCHAR(64)  NOT NULL PRIMARY KEY,
    username  VARCHAR(255) NOT NULL,
    token     VARCHAR(64)  NOT NULL,
    last_used DATETIME(6)  NOT NULL,
    INDEX idx_persistent_logins_username (username)
);

-- Only the hash of a sign-up code is stored now (SecretTokens.hash). The links already sent keep working.
UPDATE users_account_confirmation
SET token = SHA2(token, 256)
-- A code is 36 characters, a hash 64: running this twice changes nothing more.
WHERE CHAR_LENGTH(token) <> 64;

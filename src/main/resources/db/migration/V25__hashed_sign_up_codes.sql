-- Only the hash of a sign-up code is stored now (SecretTokens.hash). The links already sent keep working.
UPDATE users_account_confirmation
SET token = SHA2(token, 256);

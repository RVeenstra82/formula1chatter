-- Email registration and sign-in: schema changes for an existing database.
--
-- RUN THIS BEFORE DEPLOYING the matching backend build, against every
-- PostgreSQL database that already holds data (production on Neon, and your
-- local `docker compose` database if you use the `postgres` profile).
--
-- Why by hand: the app runs Hibernate with ddl-auto=update, which only ever
-- ADDS things. It will not drop the NOT NULL on users.facebook_id, and adding
-- a NOT NULL column without a default to a table that already has rows fails
-- outright. The H2 dev profile starts empty every run and needs nothing.
--
-- The script is idempotent: running it twice is harmless.

BEGIN;

-- 1. Accounts that registered with an email address have no Facebook id.
ALTER TABLE users ALTER COLUMN facebook_id DROP NOT NULL;

-- 2. Password columns. pending_password_hash holds a password that has been
--    chosen but not yet proven; it is promoted to password_hash when the user
--    follows the verification link.
ALTER TABLE users ADD COLUMN IF NOT EXISTS password_hash VARCHAR(255);
ALTER TABLE users ADD COLUMN IF NOT EXISTS pending_password_hash VARCHAR(255);

-- 3. Verification state. Existing rows all came from Facebook, which only
--    releases addresses it has verified itself, so they start out true.
ALTER TABLE users ADD COLUMN IF NOT EXISTS email_verified BOOLEAN NOT NULL DEFAULT FALSE;
UPDATE users SET email_verified = TRUE WHERE facebook_id IS NOT NULL;

-- 4. AVG art. 7(1): consent has to be demonstrable, which means recording when
--    it was given. NULL for the accounts that predate the privacy checkbox.
ALTER TABLE users ADD COLUMN IF NOT EXISTS consent_given_at TIMESTAMP;
ALTER TABLE users ADD COLUMN IF NOT EXISTS created_at TIMESTAMP;

-- 5. The email address is now a login identifier and the key a Facebook
--    account is linked on, so it has to be unique. The old index was not.
--
--    If this fails, two rows share an address. Find them first and merge or
--    remove one by hand -- do not drop the constraint:
--      SELECT lower(email), count(*) FROM users GROUP BY 1 HAVING count(*) > 1;
DROP INDEX IF EXISTS idx_users_email;
CREATE UNIQUE INDEX IF NOT EXISTS idx_users_email ON users (email);

-- 6. One-time links for verification and password reset. Only the SHA-256 hash
--    of each token is stored, so a copy of this table cannot be replayed.
CREATE TABLE IF NOT EXISTS auth_tokens (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT       NOT NULL REFERENCES users (id),
    type        VARCHAR(32)  NOT NULL,
    token_hash  VARCHAR(64)  NOT NULL,
    expires_at  TIMESTAMP    NOT NULL,
    used_at     TIMESTAMP,
    created_at  TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_auth_tokens_token_hash ON auth_tokens (token_hash);
CREATE INDEX IF NOT EXISTS idx_auth_tokens_user_id ON auth_tokens (user_id);

COMMIT;

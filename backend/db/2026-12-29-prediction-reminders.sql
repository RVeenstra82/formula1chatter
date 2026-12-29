-- Prediction deadline reminders: schema changes for an existing database.
--
-- RUN THIS BEFORE DEPLOYING the matching backend build, against every
-- PostgreSQL database that already holds data (production on Neon, and your
-- local `docker compose` database if you use the `postgres` profile).
--
-- Why by hand: the app runs Hibernate with ddl-auto=update, which only ever
-- ADDS things. Adding a NOT NULL column without a default to a table that
-- already has rows fails outright, and users.race_reminder_emails is NOT NULL.
-- The H2 dev profile starts empty every run and needs nothing.
--
-- The script is idempotent: running it twice is harmless.

BEGIN;

-- 1. The opt-out switch. Existing accounts start subscribed: a reminder is a
--    service message about something the account holder signed up to do, and
--    every mail carries a one-click way out.
ALTER TABLE users
    ADD COLUMN IF NOT EXISTS race_reminder_emails BOOLEAN NOT NULL DEFAULT TRUE;

-- 2. One row per reminder actually sent, so the quarter-hourly sweep cannot
--    mail the same person twice for the same deadline. target_id is the race
--    id ('2026-1') or the sprint race id ('2026-1-sprint').
CREATE TABLE IF NOT EXISTS sent_reminders (
    id        BIGSERIAL    PRIMARY KEY,
    user_id   BIGINT       NOT NULL REFERENCES users (id),
    target_id VARCHAR(64)  NOT NULL,
    sent_at   TIMESTAMP    NOT NULL
);

-- 3. The uniqueness is the whole point of the table: without it a crash
--    between the INSERT and the send would let a duplicate through.
CREATE UNIQUE INDEX IF NOT EXISTS idx_sent_reminders_user_target
    ON sent_reminders (user_id, target_id);

COMMIT;

-- Afterwards, check that the switch is on for everyone:
--   SELECT race_reminder_emails, count(*) FROM users GROUP BY 1;

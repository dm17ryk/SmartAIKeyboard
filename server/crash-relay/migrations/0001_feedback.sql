-- Feedback from the app's form (#278). Apply once, after schema.sql, with:
--   npx wrangler d1 execute crash-relay --remote --file migrations/0001_feedback.sql
-- Safe to run again: it only creates what is missing.
-- Times are ms since the epoch (UTC). No client address is kept anywhere.

-- One row per message, kept FEEDBACK_DAYS (90) days; the scheduled() cleanup deletes older ones.
-- The message itself (payload) is dropped as soon as its issue is in the private repo; the row
-- stays for the per-install and daily limits until the cleanup.
CREATE TABLE IF NOT EXISTS feedback (
  id           TEXT PRIMARY KEY,             -- the app's messageId: a random UUID per message, the same on every retry
  install_id   TEXT NOT NULL,                -- the form's random id: the per-install limit's key, never posted
  received     INTEGER NOT NULL,
  kind         TEXT NOT NULL,                -- bug, feature, idea or question
  payload      TEXT,                         -- the validated message as JSON, without the install id; NULL once filed
  issue_number INTEGER,                      -- the issue in the private repo; NULL until it is created
  issue_claim  INTEGER                       -- when a request started filing it; stops duplicates
);

-- The limits count the last 24 hours, in all and per install; the cleanup reads by time too.
CREATE INDEX IF NOT EXISTS feedback_received ON feedback (received);
CREATE INDEX IF NOT EXISTS feedback_install ON feedback (install_id, received);

-- The message ids the relay has stored, so a retry of one (the phone never got the 202) is answered
-- 202 again without a second row, issue or place in the limits. Only the id and the time: the marks
-- outlive the rows (FEEDBACK_SEEN_DAYS, 365) because a phone may keep a message for a long time.
CREATE TABLE IF NOT EXISTS feedback_seen (
  id       TEXT PRIMARY KEY,                 -- the messageId
  received INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS feedback_seen_received ON feedback_seen (received);

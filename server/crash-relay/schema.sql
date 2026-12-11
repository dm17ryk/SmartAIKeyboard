-- D1 schema of the crash relay (#248). Apply with:
--   npx wrangler d1 execute crash-relay --remote --file schema.sql
-- Safe to run again: it only creates what is missing.
-- Times are ms since the epoch (UTC), like the app's crash times. No client address is kept anywhere.

-- One row per crash signature (kind + exception + top app frames, see src/signature.js).
CREATE TABLE IF NOT EXISTS signatures (
  signature    TEXT PRIMARY KEY,           -- SHA-256 hex
  first_seen   INTEGER NOT NULL,
  last_seen    INTEGER NOT NULL,
  count        INTEGER NOT NULL DEFAULT 1, -- reports received, also those already cleaned up
  versions     TEXT NOT NULL DEFAULT '[]', -- JSON array of the app versions it was seen in (at most 20)
  pending_versions TEXT NOT NULL DEFAULT '[]', -- versions whose "new version" comment is not posted yet
  issue_number INTEGER,                    -- the GitHub issue; NULL until it is created
  issue_opened INTEGER,                    -- when the issue was created: counts against the day's cap
  issue_claim  INTEGER                     -- when a request started creating the issue; stops duplicates
                                           -- and holds one of the day's issue slots until it ends
);

-- The daily issue cap counts recent openings and live claims; these keep it to a few rows read.
CREATE INDEX IF NOT EXISTS signatures_issue_opened ON signatures (issue_opened);
CREATE INDEX IF NOT EXISTS signatures_issue_claim ON signatures (issue_claim);

-- One row per report, kept REPORT_DAYS (90) days; the scheduled() cleanup deletes older ones.
CREATE TABLE IF NOT EXISTS reports (
  id          TEXT PRIMARY KEY,            -- random UUID, also the dump's file name
  signature   TEXT NOT NULL,
  received    INTEGER NOT NULL,
  app_version TEXT NOT NULL,
  device      TEXT NOT NULL,               -- "maker model, Android x"
  payload     TEXT NOT NULL                -- the validated report as JSON (with the dump, if any)
);

CREATE INDEX IF NOT EXISTS reports_received ON reports (received);
CREATE INDEX IF NOT EXISTS reports_signature ON reports (signature);

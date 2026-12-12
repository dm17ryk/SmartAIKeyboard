-- Debug logs from friends without a GitHub account (#336). Apply once, after 0001, with:
--   npx wrangler d1 execute crash-relay --remote --file migrations/0002_logs.sql
-- Safe to run again: it only creates what is missing.
-- The log files themselves are in R2 (binding LOGS), never in D1. These rows only count uploads for
-- the daily limits; the scheduled() cleanup deletes them after LOG_ROW_DAYS (2) days.

-- One row per stored file. Its key is the file's R2 key, so a retry of a file already stored is the
-- same row: stored again, counted once (only with as many bytes; another size is refused).
CREATE TABLE IF NOT EXISTS log_uploads (
  key          TEXT PRIMARY KEY,             -- logs/<level>/<installId>/<day>/<file>
  install_id   TEXT NOT NULL,                -- the app's random install id: the per-install limit's key
  ip_key       TEXT NOT NULL,                -- a hash of the address with that day's salt (log_salts); never the address
  received_day TEXT NOT NULL,                -- the UTC day it arrived, yyyy-mm-dd: the limits count per UTC day
  received     INTEGER NOT NULL,             -- ms since the epoch
  bytes        INTEGER NOT NULL              -- the gzipped file's size
);

CREATE INDEX IF NOT EXISTS log_uploads_install ON log_uploads (install_id, received_day);
CREATE INDEX IF NOT EXISTS log_uploads_ip ON log_uploads (ip_key, received_day);
CREATE INDEX IF NOT EXISTS log_uploads_day ON log_uploads (received_day);

-- A random salt per UTC day for the per-address limit. The cleanup deletes a day's salt the day after,
-- and from then on that day's ip_key values cannot be matched to any address, not even by us.
CREATE TABLE IF NOT EXISTS log_salts (
  day  TEXT PRIMARY KEY,                     -- yyyy-mm-dd, UTC
  salt TEXT NOT NULL                         -- 32 random hex digits
);

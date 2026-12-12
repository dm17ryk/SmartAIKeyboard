// The D1 queries of debug logs (#336). The tables are in migrations/0002_logs.sql. The files are in
// R2; D1 only counts them for the daily limits. No client address is kept: only a hash of it with a
// salt that exists for one day.

import { LOG_LIMITS } from './logs.js';

/**
 * The salt of UTC [day], made the first time it is asked for. Two requests at once get the same one:
 * the insert keeps the first.
 */
export async function daySalt(db, day) {
  const fresh = [...crypto.getRandomValues(new Uint8Array(16))].map((b) => b.toString(16).padStart(2, '0')).join('');
  await db.prepare('INSERT OR IGNORE INTO log_salts (day, salt) VALUES (?, ?)').bind(day, fresh).run();
  return db.prepare('SELECT salt FROM log_salts WHERE day = ?').bind(day).first('salt');
}

/** The per-address key of [ip] on the day of [salt]: 32 hex digits of SHA-256(salt|ip). */
export async function ipKeyOf(salt, ip) {
  const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(`${salt}|${ip}`));
  return [...new Uint8Array(digest)].slice(0, 16).map((b) => b.toString(16).padStart(2, '0')).join('');
}

/**
 * Counts one stored file unless it is counted already or a daily limit is reached, in one statement,
 * so two requests at once cannot both take the last place. [key] is the file's R2 key: a retry of a
 * file already counted, with as many bytes, is a duplicate, stored again but counted once. The same
 * key with another size is a conflict, never stored: a small file replaced by a large one would
 * otherwise pass the byte caps.
 * @param {D1Database} db
 * @param {{key: string, installId: string, ipKey: string, day: string, received: number, bytes: number}} entry
 * @returns {Promise<{saved: true, duplicate?: true} | {saved: false, conflict: true} | {saved: false, limit: 'install' | 'ip' | 'global'}>}
 */
export async function saveLogUpload(db, { key, installId, ipKey, day, received, bytes }) {
  const L = LOG_LIMITS;
  const inserted = await db
    .prepare(
      `INSERT OR IGNORE INTO log_uploads (key, install_id, ip_key, received_day, received, bytes)
       SELECT ?, ?, ?, ?, ?, ?
       WHERE NOT EXISTS (SELECT 1 FROM log_uploads WHERE key = ?)
         AND (SELECT count(*) FROM log_uploads WHERE install_id = ? AND received_day = ?) < ?
         AND (SELECT coalesce(sum(bytes), 0) FROM log_uploads WHERE install_id = ? AND received_day = ?) + ? <= ?
         AND (SELECT count(*) FROM log_uploads WHERE ip_key = ? AND received_day = ?) < ?
         AND (SELECT coalesce(sum(bytes), 0) FROM log_uploads WHERE received_day = ?) + ? <= ?`,
    )
    .bind(
      key, installId, ipKey, day, received, bytes,
      key,
      installId, day, L.maxFilesPerInstallPerDay,
      installId, day, bytes, L.maxBytesPerInstallPerDay,
      ipKey, day, L.maxFilesPerIpPerDay,
      day, bytes, L.maxBytesPerDay,
    )
    .run();
  if (inserted.meta.changes === 1) return { saved: true };
  const known = await db.prepare('SELECT bytes FROM log_uploads WHERE key = ?').bind(key).first();
  if (known) return known.bytes === bytes ? { saved: true, duplicate: true } : { saved: false, conflict: true };
  const mine = await db
    .prepare('SELECT count(*) AS n, coalesce(sum(bytes), 0) AS total FROM log_uploads WHERE install_id = ? AND received_day = ?')
    .bind(installId, day)
    .first();
  if (mine.n >= L.maxFilesPerInstallPerDay || mine.total + bytes > L.maxBytesPerInstallPerDay) return { saved: false, limit: 'install' };
  const address = await db.prepare('SELECT count(*) AS n FROM log_uploads WHERE ip_key = ? AND received_day = ?').bind(ipKey, day).first();
  if (address.n >= L.maxFilesPerIpPerDay) return { saved: false, limit: 'ip' };
  return { saved: false, limit: 'global' };
}

/** Forgets file [key] again: its R2 write failed, so it must not use up a place. */
export async function dropLogUpload(db, key) {
  await db.prepare('DELETE FROM log_uploads WHERE key = ?').bind(key).run();
}

/** Deletes the rows of files received before [before] (ms); returns how many. */
export async function deleteLogRowsBefore(db, before) {
  const deleted = await db.prepare('DELETE FROM log_uploads WHERE received < ?').bind(before).run();
  return deleted.meta.changes;
}

/** The R2 list cursor where the last cleanup run stopped, or null to start from the first key. */
export async function cleanupCursor(db) {
  return db.prepare('SELECT cursor FROM log_cleanup WHERE id = 1').first('cursor');
}

/** Keeps [cursor] for the next cleanup run; null (the end of the list) starts it from the first key. */
export async function saveCleanupCursor(db, cursor) {
  if (cursor == null) {
    await db.prepare('DELETE FROM log_cleanup WHERE id = 1').run();
  } else {
    await db.prepare('INSERT INTO log_cleanup (id, cursor) VALUES (1, ?) ON CONFLICT (id) DO UPDATE SET cursor = excluded.cursor').bind(cursor).run();
  }
}

/** Deletes the salts of days before [day] (yyyy-mm-dd): their hashes then match no address. */
export async function deleteSaltsBefore(db, day) {
  const deleted = await db.prepare('DELETE FROM log_salts WHERE day < ?').bind(day).run();
  return deleted.meta.changes;
}

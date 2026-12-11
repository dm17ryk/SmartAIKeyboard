// The relay's D1 queries (#248). Tables are in schema.sql. Nothing here holds a client address.

import { deviceLine } from './validate.js';

/** A claim on creating a missing issue lapses after this long (the Worker may have stopped mid-call). */
export const CLAIM_TIMEOUT_MS = 10 * 60 * 1000;
/** App versions listed per signature; later versions are neither listed nor commented on. */
export const MAX_VERSIONS = 20;
/** Reports of one signature that keep their dump; later dumps add little and fill D1 and the repo. */
export const MAX_DUMPS_PER_SIGNATURE = 10;

/**
 * Stores one report and counts it under its signature, in one transaction.
 * - isNew: the first report of this signature.
 * - newVersion: a known signature seen in an app version it was not seen in before; true for one
 *   report only, even when several arrive together.
 * - issueNumber: the signature's GitHub issue, or null while there is none.
 * - count: the signature's reports so far.
 * - dumpKept: the report has a dump and it was kept (one of the first MAX_DUMPS_PER_SIGNATURE).
 * @param {D1Database} db
 * @param {{id: string, signature: string, received: number, report: import('./validate.js').CrashReport}} entry
 * @returns {Promise<{isNew: boolean, newVersion: boolean, issueNumber: number | null, count: number, dumpKept: boolean}>}
 */
export async function saveReport(db, { id, signature, received, report }) {
  const [, versionAdded, , dumpDropped] = await db.batch([
    db
      .prepare(
        `INSERT INTO signatures (signature, first_seen, last_seen, count, versions)
         VALUES (?, ?, ?, 1, json_array(?))
         ON CONFLICT (signature) DO UPDATE SET last_seen = max(last_seen, excluded.last_seen), count = count + 1`,
      )
      .bind(signature, received, received, report.appVersion),
    // Adds the version only when it is not listed yet (and the list is not full): the one request
    // that adds it comments.
    db
      .prepare(
        `UPDATE signatures SET versions = json_insert(versions, '$[#]', ?)
         WHERE signature = ? AND json_array_length(versions) < ?
           AND NOT EXISTS (SELECT 1 FROM json_each(signatures.versions) WHERE json_each.value = ?)`,
      )
      .bind(report.appVersion, signature, MAX_VERSIONS, report.appVersion),
    db
      .prepare('INSERT INTO reports (id, signature, received, app_version, device, payload) VALUES (?, ?, ?, ?, ?, ?)')
      .bind(id, signature, received, report.appVersion, deviceLine(report), JSON.stringify(report)),
    db
      .prepare(
        `UPDATE reports SET payload = json_remove(payload, '$.dump')
         WHERE id = ? AND json_type(payload, '$.dump') IS NOT NULL
           AND (SELECT count FROM signatures WHERE signature = ?) > ?`,
      )
      .bind(id, signature, MAX_DUMPS_PER_SIGNATURE),
  ]);
  const row = await db.prepare('SELECT count, issue_number FROM signatures WHERE signature = ?').bind(signature).first();
  return {
    isNew: row.count === 1,
    newVersion: versionAdded.meta.changes === 1,
    issueNumber: row.issue_number ?? null,
    count: row.count,
    dumpKept: report.dump !== undefined && dumpDropped.meta.changes === 0,
  };
}

/** Drops the dump from report [id] in D1, once it is safe in the private repo. */
export async function dropStoredDump(db, id) {
  await db.prepare(`UPDATE reports SET payload = json_remove(payload, '$.dump') WHERE id = ?`).bind(id).run();
}

/** Issues of signatures first seen at or after [since] (ms): for the daily cap on new issues. */
export async function issuesOpenedSince(db, since) {
  return db.prepare('SELECT count(*) AS n FROM signatures WHERE issue_number IS NOT NULL AND first_seen >= ?').bind(since).first('n');
}

/**
 * Takes the right to create the missing issue of [signature] at [now]. False when the issue exists
 * or another request holds a claim younger than CLAIM_TIMEOUT_MS: only one issue per signature.
 */
export async function claimIssue(db, signature, now) {
  const claimed = await db
    .prepare(
      `UPDATE signatures SET issue_claim = ?
       WHERE signature = ? AND issue_number IS NULL AND (issue_claim IS NULL OR issue_claim < ?)`,
    )
    .bind(now, signature, now - CLAIM_TIMEOUT_MS)
    .run();
  return claimed.meta.changes === 1;
}

/** Keeps the created issue's [number] and ends the claim. */
export async function setIssue(db, signature, number) {
  await db.prepare('UPDATE signatures SET issue_number = ?, issue_claim = NULL WHERE signature = ?').bind(number, signature).run();
}

/** Ends a claim whose issue could not be created, so the next report tries again. */
export async function releaseIssueClaim(db, signature) {
  await db.prepare('UPDATE signatures SET issue_claim = NULL WHERE signature = ? AND issue_number IS NULL').bind(signature).run();
}

/** Deletes the reports received before [before] (ms); returns how many. Signatures stay. */
export async function deleteReportsBefore(db, before) {
  const deleted = await db.prepare('DELETE FROM reports WHERE received < ?').bind(before).run();
  return deleted.meta.changes;
}

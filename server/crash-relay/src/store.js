// The relay's D1 queries (#248). Tables are in schema.sql. Nothing here holds a client address.

import { deviceLine } from './validate.js';

/** A claim on creating a missing issue lapses after this long (the Worker may have stopped mid-call). */
export const CLAIM_TIMEOUT_MS = 10 * 60 * 1000;

/**
 * Stores one report and counts it under its signature.
 * - isNew: the first report of this signature.
 * - newVersion: a known signature seen in an app version it was not seen in before; true for one
 *   report only, even when several arrive together.
 * - issueNumber: the signature's GitHub issue, or null while there is none.
 * @param {D1Database} db
 * @param {{id: string, signature: string, received: number, report: import('./validate.js').CrashReport}} entry
 * @returns {Promise<{isNew: boolean, newVersion: boolean, issueNumber: number | null}>}
 */
export async function saveReport(db, { id, signature, received, report }) {
  const inserted = await db
    .prepare(
      `INSERT INTO signatures (signature, first_seen, last_seen, count, versions)
       VALUES (?, ?, ?, 1, json_array(?))
       ON CONFLICT (signature) DO NOTHING`,
    )
    .bind(signature, received, received, report.appVersion)
    .run();
  const isNew = inserted.meta.changes === 1;
  let newVersion = false;
  if (!isNew) {
    await db
      .prepare('UPDATE signatures SET last_seen = max(last_seen, ?), count = count + 1 WHERE signature = ?')
      .bind(received, signature)
      .run();
    // Adds the version only when it is not listed yet; the one request that adds it comments.
    const added = await db
      .prepare(
        `UPDATE signatures SET versions = json_insert(versions, '$[#]', ?)
         WHERE signature = ? AND NOT EXISTS (SELECT 1 FROM json_each(signatures.versions) WHERE json_each.value = ?)`,
      )
      .bind(report.appVersion, signature, report.appVersion)
      .run();
    newVersion = added.meta.changes === 1;
  }
  await db
    .prepare('INSERT INTO reports (id, signature, received, app_version, device, payload) VALUES (?, ?, ?, ?, ?, ?)')
    .bind(id, signature, received, report.appVersion, deviceLine(report), JSON.stringify(report))
    .run();
  const issueNumber = await db.prepare('SELECT issue_number FROM signatures WHERE signature = ?').bind(signature).first('issue_number');
  return { isNew, newVersion, issueNumber: issueNumber ?? null };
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

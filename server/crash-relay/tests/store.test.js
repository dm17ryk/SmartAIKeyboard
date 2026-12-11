import { test } from 'node:test';
import assert from 'node:assert/strict';
import {
  saveReport, claimIssue, setIssue, releaseIssueClaim, deleteReportsBefore, dropStoredDump, issuesOpenedSince,
  CLAIM_TIMEOUT_MS, MAX_VERSIONS, MAX_DUMPS_PER_SIGNATURE,
} from '../src/store.js';
import { fakeD1 } from './fakes.js';
import { NOW, javaReport } from './samples.js';

const SIG = 'cd'.repeat(32);

const save = (db, { id = crypto.randomUUID(), received = NOW, report = javaReport(), signature = SIG } = {}) =>
  saveReport(db, { id, signature, received, report });

test('the first report of a signature is new and has no issue', async () => {
  const db = fakeD1();
  assert.deepEqual(await save(db), { isNew: true, newVersion: false, issueNumber: null, count: 1, dumpKept: false });
  const [row] = db.query('SELECT * FROM signatures');
  assert.equal(row.count, 1);
  assert.equal(row.first_seen, NOW);
  assert.equal(row.last_seen, NOW);
  assert.deepEqual(JSON.parse(row.versions), ['1.4.0 (build 10400)']);
});

test('a repeat counts and moves last_seen, not first_seen', async () => {
  const db = fakeD1();
  await save(db);
  assert.deepEqual(await save(db, { received: NOW + 1000 }), { isNew: false, newVersion: false, issueNumber: null, count: 2, dumpKept: false });
  const [row] = db.query('SELECT * FROM signatures');
  assert.equal(row.count, 2);
  assert.equal(row.first_seen, NOW);
  assert.equal(row.last_seen, NOW + 1000);
});

test('a new app version is reported once and added to the versions', async () => {
  const db = fakeD1();
  await save(db);
  const next = javaReport({ appVersion: '1.5.0 (build 10500)' });
  assert.equal((await save(db, { report: next })).newVersion, true);
  assert.equal((await save(db, { report: next })).newVersion, false);
  const [row] = db.query('SELECT versions FROM signatures');
  assert.deepEqual(JSON.parse(row.versions), ['1.4.0 (build 10400)', '1.5.0 (build 10500)']);
});

test('the versions list stops growing at its cap, and no more versions count as new', async () => {
  const db = fakeD1();
  for (let i = 0; i < MAX_VERSIONS + 3; i++) await save(db, { report: javaReport({ appVersion: `0.${i}` }) });
  assert.equal(JSON.parse(db.query('SELECT versions FROM signatures')[0].versions).length, MAX_VERSIONS);
  assert.equal((await save(db, { report: javaReport({ appVersion: '9.9' }) })).newVersion, false);
});

test('each report is stored with its payload, without the client address', async () => {
  const db = fakeD1();
  await save(db, { id: 'r-1', report: javaReport({ dump: 'State' }) });
  const [row] = db.query('SELECT * FROM reports');
  assert.equal(row.id, 'r-1');
  assert.equal(row.signature, SIG);
  assert.equal(row.received, NOW);
  assert.equal(row.app_version, '1.4.0 (build 10400)');
  assert.equal(row.device, 'samsung SM-S938B, Android 16 (API 36)');
  const payload = JSON.parse(row.payload);
  assert.equal(payload.dump, 'State');
  assert.equal(payload.installId, 'a1b2c3d4e5f6a7b8');
  assert.deepEqual(Object.keys(row).sort(), ['app_version', 'device', 'id', 'payload', 'received', 'signature']);
});

test('dumps are kept only for the first reports of a signature', async () => {
  const db = fakeD1();
  for (let i = 1; i <= MAX_DUMPS_PER_SIGNATURE + 1; i++) await save(db, { id: `r-${i}`, report: javaReport({ dump: 'State' }) });
  const payload = (id) => JSON.parse(db.query('SELECT payload FROM reports WHERE id = ?', id)[0].payload);
  assert.equal(payload(`r-${MAX_DUMPS_PER_SIGNATURE}`).dump, 'State');
  assert.equal('dump' in payload(`r-${MAX_DUMPS_PER_SIGNATURE + 1}`), false);
  assert.equal((await save(db, { report: javaReport({ dump: 'State' }) })).dumpKept, false);
});

test('a dump can be dropped from a stored report once it is safe elsewhere', async () => {
  const db = fakeD1();
  await save(db, { id: 'r-1', report: javaReport({ dump: 'State' }) });
  await dropStoredDump(db, 'r-1');
  const payload = JSON.parse(db.query('SELECT payload FROM reports')[0].payload);
  assert.equal('dump' in payload, false);
  assert.equal(payload.kind, 'java');
});

test('a failed report insert changes no counts (one transaction)', async () => {
  const db = fakeD1();
  await save(db, { id: 'same' });
  await assert.rejects(save(db, { id: 'same', report: javaReport({ appVersion: '2.0' }) }));
  const [row] = db.query('SELECT count, versions FROM signatures');
  assert.equal(row.count, 1);
  assert.deepEqual(JSON.parse(row.versions), ['1.4.0 (build 10400)']);
});

test('the issue number comes back once it is set', async () => {
  const db = fakeD1();
  await save(db);
  assert.equal(await claimIssue(db, SIG, NOW), true);
  await setIssue(db, SIG, 321);
  assert.equal((await save(db)).issueNumber, 321);
});

test('only one claim on a missing issue at a time', async () => {
  const db = fakeD1();
  await save(db);
  assert.equal(await claimIssue(db, SIG, NOW), true);
  assert.equal(await claimIssue(db, SIG, NOW + 1), false);
});

test('a released claim can be taken again', async () => {
  const db = fakeD1();
  await save(db);
  await claimIssue(db, SIG, NOW);
  await releaseIssueClaim(db, SIG);
  assert.equal(await claimIssue(db, SIG, NOW + 1), true);
});

test('a stale claim (the Worker died mid-call) can be taken again', async () => {
  const db = fakeD1();
  await save(db);
  await claimIssue(db, SIG, NOW);
  assert.equal(await claimIssue(db, SIG, NOW + CLAIM_TIMEOUT_MS + 1), true);
});

test('no claim once the issue exists', async () => {
  const db = fakeD1();
  await save(db);
  await claimIssue(db, SIG, NOW);
  await setIssue(db, SIG, 5);
  assert.equal(await claimIssue(db, SIG, NOW + CLAIM_TIMEOUT_MS + 1), false);
});

test('issues opened since a time are counted by their signature first seen', async () => {
  const db = fakeD1();
  const other = 'ef'.repeat(32);
  await save(db, { received: NOW - 10 });
  await save(db, { signature: other, received: NOW });
  await save(db, { signature: 'aa'.repeat(32), received: NOW });
  await setIssue(db, SIG, 1);
  await setIssue(db, other, 2);
  assert.equal(await issuesOpenedSince(db, NOW - 100), 2);
  assert.equal(await issuesOpenedSince(db, NOW - 5), 1);
});

test('old reports are deleted, newer ones and the signatures stay', async () => {
  const db = fakeD1();
  await save(db, { id: 'old', received: NOW - 1 });
  await save(db, { id: 'new', received: NOW });
  assert.equal(await deleteReportsBefore(db, NOW), 1);
  assert.deepEqual(db.query('SELECT id FROM reports').map((r) => r.id), ['new']);
  assert.equal(db.query('SELECT count FROM signatures')[0].count, 2);
});

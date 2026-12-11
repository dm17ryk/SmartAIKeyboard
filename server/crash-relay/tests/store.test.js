import { test } from 'node:test';
import assert from 'node:assert/strict';
import { saveReport, claimIssue, setIssue, releaseIssueClaim, deleteReportsBefore, CLAIM_TIMEOUT_MS } from '../src/store.js';
import { fakeD1 } from './fakes.js';
import { NOW, javaReport } from './samples.js';

const SIG = 'cd'.repeat(32);

const save = (db, { id = crypto.randomUUID(), received = NOW, report = javaReport() } = {}) =>
  saveReport(db, { id, signature: SIG, received, report });

test('the first report of a signature is new and has no issue', async () => {
  const db = fakeD1();
  assert.deepEqual(await save(db), { isNew: true, newVersion: false, issueNumber: null });
  const [row] = db.query('SELECT * FROM signatures');
  assert.equal(row.count, 1);
  assert.equal(row.first_seen, NOW);
  assert.equal(row.last_seen, NOW);
  assert.deepEqual(JSON.parse(row.versions), ['1.4.0 (build 10400)']);
});

test('a repeat counts and moves last_seen, not first_seen', async () => {
  const db = fakeD1();
  await save(db);
  assert.deepEqual(await save(db, { received: NOW + 1000 }), { isNew: false, newVersion: false, issueNumber: null });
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

test('old reports are deleted, newer ones and the signatures stay', async () => {
  const db = fakeD1();
  await save(db, { id: 'old', received: NOW - 1 });
  await save(db, { id: 'new', received: NOW });
  assert.equal(await deleteReportsBefore(db, NOW), 1);
  assert.deepEqual(db.query('SELECT id FROM reports').map((r) => r.id), ['new']);
  assert.equal(db.query('SELECT count FROM signatures')[0].count, 2);
});

import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { validateReport, LIMITS } from '../src/validate.js';
import { NOW, javaReport, nativeReport } from './samples.js';

const rejects = (input, reasonPart) => {
  const result = validateReport(input, NOW);
  assert.equal(result.ok, false, `expected a rejection for ${JSON.stringify(input).slice(0, 120)}`);
  assert.match(result.reason, reasonPart);
};

test('a valid Java report passes with its fields', () => {
  const result = validateReport(javaReport(), NOW);
  assert.equal(result.ok, true);
  assert.equal(result.report.kind, 'java');
  assert.equal(result.report.appVersion, '1.4.0 (build 10400)');
  assert.equal(result.report.installId, 'a1b2c3d4e5f6a7b8');
});

test('a valid native report passes with its signal', () => {
  const result = validateReport(nativeReport(), NOW);
  assert.equal(result.ok, true);
  assert.equal(result.report.signal, 11);
});

test('unknown fields are dropped', () => {
  const result = validateReport(javaReport({ ip: '203.0.113.9', message: 'typed text', extra: { a: 1 } }), NOW);
  assert.equal(result.ok, true);
  assert.equal('ip' in result.report, false);
  assert.equal('message' in result.report, false);
  assert.equal('extra' in result.report, false);
});

test('optional fields may be left out', () => {
  const report = javaReport();
  delete report.installId;
  const result = validateReport(report, NOW);
  assert.equal(result.ok, true);
  assert.equal('installId' in result.report, false);
  assert.equal('dump' in result.report, false);
  assert.equal('signal' in result.report, false);
});

test('the body must be a JSON object', () => {
  rejects(null, /object/);
  rejects([javaReport()], /object/);
  rejects('crash', /object/);
});

test('only schema 1 is accepted', () => {
  rejects(javaReport({ schema: 2 }), /schema/);
  rejects(javaReport({ schema: '1' }), /schema/);
  const report = javaReport();
  delete report.schema;
  rejects(report, /schema/);
});

test('kind is java or native', () => {
  rejects(javaReport({ kind: 'anr' }), /kind/);
  rejects(javaReport({ kind: 'JAVA' }), /kind/);
});

test('time is a plausible epoch time in ms', () => {
  rejects(javaReport({ time: 'yesterday' }), /time/);
  rejects(javaReport({ time: 1.5 }), /time/);
  rejects(javaReport({ time: Date.UTC(2019, 0, 1) }), /time/);
  rejects(javaReport({ time: NOW + 2 * 24 * 3600_000 }), /time/);
});

test('text fields are required, one line and capped', () => {
  for (const field of ['appVersion', 'maker', 'model', 'android', 'process']) {
    const missing = javaReport();
    delete missing[field];
    rejects(missing, new RegExp(field));
    rejects(javaReport({ [field]: '' }), new RegExp(field));
    rejects(javaReport({ [field]: 42 }), new RegExp(field));
    rejects(javaReport({ [field]: 'two\nlines' }), new RegExp(field));
    rejects(javaReport({ [field]: 'x'.repeat(LIMITS.maxFieldChars + 1) }), new RegExp(field));
  }
});

test('the stack is capped in lines, line length and size', () => {
  rejects(javaReport({ stack: '' }), /stack/);
  rejects(javaReport({ stack: 7 }), /stack/);
  const manyLines = ['java.lang.Error', ...Array(LIMITS.maxStackLines).fill('    at a.B.c(B.kt:1)')].join('\n');
  rejects(javaReport({ stack: manyLines }), /stack/);
  const longLine = 'java.lang.Error\n    at a.B.' + 'c'.repeat(LIMITS.maxStackLineChars) + '(B.kt:1)';
  rejects(javaReport({ stack: longLine }), /stack/);
});

test('the stack may not hold control characters other than line breaks', () => {
  rejects(javaReport({ stack: 'java.lang.Error\u0000' }), /stack/);
});

test('text that reorders or hides characters (bidi controls, zero-width) is refused', () => {
  rejects(javaReport({ stack: 'java.lang.Error‮' }), /stack/);
  rejects(javaReport({ model: 'Pixel​9' }), /model/);
  rejects(javaReport({ maker: '⁦samsung' }), /maker/);
});

test('the dump is optional, a string and hard-capped', () => {
  assert.equal(validateReport(javaReport({ dump: 'State\nbattery: 80%' }), NOW).ok, true);
  rejects(javaReport({ dump: 12 }), /dump/);
  rejects(javaReport({ dump: 'x'.repeat(LIMITS.maxDumpChars + 1) }), /dump/);
});

test('the dump cap fits a whole dump from the phone (two 64K parts and the state)', () => {
  assert.ok(LIMITS.maxDumpChars >= 2 * 64 * 1024 + 4 * 1024);
  assert.ok(LIMITS.maxBodyBytes > LIMITS.maxDumpChars + LIMITS.maxStackChars);
});

test('installId is a random token of safe characters', () => {
  rejects(javaReport({ installId: 'short' }), /installId/);
  rejects(javaReport({ installId: 'has spaces in it ok' }), /installId/);
  rejects(javaReport({ installId: 'x'.repeat(65) }), /installId/);
  rejects(javaReport({ installId: 5 }), /installId/);
});

test('the README test crash (examples/test-crash.json) is a valid report', () => {
  const example = JSON.parse(readFileSync(new URL('../examples/test-crash.json', import.meta.url), 'utf8'));
  const result = validateReport(example, NOW);
  assert.equal(result.ok, true, result.reason);
});

test('signal is a small positive integer', () => {
  rejects(nativeReport({ signal: 0 }), /signal/);
  rejects(nativeReport({ signal: 99 }), /signal/);
  rejects(nativeReport({ signal: '11' }), /signal/);
});

import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { FEEDBACK_KINDS, FEEDBACK_LIMITS, feedbackBody, feedbackLabels, feedbackTitle, validateFeedback } from '../src/feedback.js';
import { NOW, feedbackMessage } from './samples.js';

const reasonOf = (input) => {
  const checked = validateFeedback(input);
  assert.equal(checked.ok, false, 'expected a refusal');
  return checked.reason;
};

test('a valid message of each kind passes with all its fields', () => {
  for (const kind of FEEDBACK_KINDS) {
    const checked = validateFeedback(feedbackMessage({ kind }));
    assert.equal(checked.ok, true, kind);
    assert.deepEqual(Object.keys(checked.feedback).sort(), ['contact', 'device', 'installId', 'kind', 'messageId', 'schema', 'text', 'title']);
    assert.equal(checked.feedback.kind, kind);
  }
});

test('contact and device are optional', () => {
  const message = feedbackMessage();
  delete message.contact;
  delete message.device;
  const checked = validateFeedback(message);
  assert.equal(checked.ok, true);
  assert.deepEqual(Object.keys(checked.feedback).sort(), ['installId', 'kind', 'messageId', 'schema', 'text', 'title']);
});

test('the message id is a required UUID, kept in lower case', () => {
  assert.match(reasonOf(feedbackMessage({ messageId: undefined })), /messageId/);
  assert.match(reasonOf(feedbackMessage({ messageId: 'not-a-uuid' })), /messageId/);
  assert.match(reasonOf(feedbackMessage({ messageId: 42 })), /messageId/);
  assert.match(reasonOf(feedbackMessage({ messageId: '0f8fad5b-d9cb-469f-a165-70867728950e ' })), /messageId/);
  const checked = validateFeedback(feedbackMessage({ messageId: '0F8FAD5B-D9CB-469F-A165-70867728950E' }));
  assert.equal(checked.feedback.messageId, '0f8fad5b-d9cb-469f-a165-70867728950e');
});

test('an unknown kind is refused', () => {
  assert.match(reasonOf(feedbackMessage({ kind: 'crash' })), /kind/);
  assert.match(reasonOf(feedbackMessage({ kind: undefined })), /kind/);
});

test('extra fields are refused, not dropped', () => {
  assert.match(reasonOf(feedbackMessage({ logs: 'debug events' })), /unknown field "logs"/);
  assert.match(reasonOf(feedbackMessage({ email: 'a@b.c' })), /unknown field "email"/);
});

test('the device block holds only the build, the model and the Android version', () => {
  const device = { build: '1.4.0', model: 'samsung SM-S938B', android: '16 (API 36)' };
  assert.match(reasonOf(feedbackMessage({ device: { ...device, serial: 'R5CX' } })), /unknown device field "serial"/);
  assert.match(reasonOf(feedbackMessage({ device: { build: '1.4.0', model: 'x' } })), /device\.android/);
  assert.match(reasonOf(feedbackMessage({ device: 'samsung' })), /device must be an object/);
  assert.match(reasonOf(feedbackMessage({ device: [] })), /device must be an object/);
});

test('the schema must be 1 and the body an object', () => {
  assert.match(reasonOf(feedbackMessage({ schema: 2 })), /schema/);
  assert.match(reasonOf([feedbackMessage()]), /object/);
  assert.match(reasonOf(null), /object/);
});

test('title, text and contact have length caps', () => {
  assert.equal(validateFeedback(feedbackMessage({ title: 't'.repeat(FEEDBACK_LIMITS.maxTitleChars) })).ok, true);
  assert.match(reasonOf(feedbackMessage({ title: 't'.repeat(FEEDBACK_LIMITS.maxTitleChars + 1) })), /title is longer/);
  assert.equal(validateFeedback(feedbackMessage({ text: 'x'.repeat(FEEDBACK_LIMITS.maxTextChars) })).ok, true);
  assert.match(reasonOf(feedbackMessage({ text: 'x'.repeat(FEEDBACK_LIMITS.maxTextChars + 1) })), /text is longer/);
  assert.match(reasonOf(feedbackMessage({ contact: 'c'.repeat(FEEDBACK_LIMITS.maxContactChars + 1) })), /contact is longer/);
  const long = 'd'.repeat(FEEDBACK_LIMITS.maxDeviceFieldChars + 1);
  assert.match(reasonOf(feedbackMessage({ device: { build: long, model: 'm', android: 'a' } })), /device\.build is longer/);
});

test('empty title, text or contact are refused', () => {
  assert.match(reasonOf(feedbackMessage({ title: '  ' })), /title/);
  assert.match(reasonOf(feedbackMessage({ text: '\n\n' })), /text/);
  assert.match(reasonOf(feedbackMessage({ contact: '' })), /contact/);
});

test('one-line fields refuse line breaks; the text keeps them', () => {
  assert.match(reasonOf(feedbackMessage({ title: 'two\nlines' })), /title must be one line/);
  assert.match(reasonOf(feedbackMessage({ contact: 'a\tb' })), /contact must be one line/);
  const checked = validateFeedback(feedbackMessage({ text: 'one\r\ntwo\n\tthree' }));
  assert.equal(checked.feedback.text, 'one\ntwo\n\tthree');
});

test('reordering characters are refused; joiners and direction marks of real scripts pass', () => {
  assert.match(reasonOf(feedbackMessage({ text: 'abc‮dcb' })), /reordering/);
  assert.match(reasonOf(feedbackMessage({ title: '﻿hi' })), /reordering/);
  assert.match(reasonOf(feedbackMessage({ text: 'lone \ud800 half' })), /reordering/);
  // Persian with a zero-width non-joiner, Hebrew with a right-to-left mark, an emoji with a joiner.
  const text = 'می‌خواهم\nשלום‏ 123\n👩‍💻';
  assert.equal(validateFeedback(feedbackMessage({ text, title: 'שלום עולם' })).feedback.text, text);
});

test('the install id is required and safe', () => {
  assert.match(reasonOf(feedbackMessage({ installId: undefined })), /installId/);
  assert.match(reasonOf(feedbackMessage({ installId: 'short' })), /installId/);
  assert.match(reasonOf(feedbackMessage({ installId: '../../etc/passwd' })), /installId/);
});

test('the README test message (examples/test-feedback.json) is a valid message', () => {
  const input = JSON.parse(readFileSync(new URL('../examples/test-feedback.json', import.meta.url), 'utf8'));
  assert.equal(validateFeedback(input).ok, true);
});

test('labels are feedback and feedback: <kind>', () => {
  for (const kind of FEEDBACK_KINDS) assert.deepEqual(feedbackLabels({ kind }), ['feedback', `feedback: ${kind}`]);
});

test('the title names the kind and is cut to fit a list', () => {
  assert.equal(feedbackTitle({ kind: 'feature', title: 'Swipe typing' }), 'Feature request: Swipe typing');
  assert.equal(feedbackTitle({ kind: 'question', title: 'q'.repeat(300) }).length, 200);
});

test('the body shows the contact and the phone only when given, and never the install id', () => {
  const { feedback } = validateFeedback(feedbackMessage());
  const full = feedbackBody(feedback, NOW);
  assert.match(full, /\*\*Contact:\*\* `someone@example\.com`/);
  assert.match(full, /\*\*App version:\*\* `1\.4\.0 \(build 10400\)`/);
  assert.match(full, /\*\*Phone:\*\* `samsung SM-S938B`/);
  assert.match(full, /\*\*Android:\*\* `16 \(API 36\)`/);
  assert.match(full, /2026-12-10 12:00 UTC/);
  assert.doesNotMatch(full, /f1e2d3c4/);
  const bare = { ...feedback };
  delete bare.contact;
  delete bare.device;
  const short = feedbackBody(bare, NOW);
  assert.doesNotMatch(short, /Contact|App version|Phone|Android/);
});

test('the text reads as written: no pings, links or headings from Markdown', () => {
  const text = '# not a heading\n@dm17ryk see [this](https://example.com) <b>bold</b>\n    indented\n\nlast';
  const body = feedbackBody({ kind: 'idea', title: '@team *ideas*', text }, NOW);
  assert.match(body, /\*\*\\@team \\\*ideas\\\*\*\*/);
  assert.match(body, /^> \\# not a heading$/m);
  assert.match(body, /^> \\@dm17ryk see \\\[this\\\]\\\(https\\:\\\/\\\/example\\\.com\\\) \\<b\\>bold\\<\\\/b\\>$/m);
  assert.match(body, /^>  {4}indented$/m);
  assert.match(body, /^>$/m);
  assert.match(body, /^> last$/m);
});

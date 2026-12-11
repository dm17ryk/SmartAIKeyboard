// Feedback from the app's form (#278): the check of one message (schema 1) and the private issue's
// texts. Pure logic: no I/O. A message goes only to the private repo, never to the public one.

/**
 * A feedback message after validation: only the known fields, in their checked form.
 * @typedef {object} Feedback
 * @property {1} schema
 * @property {'bug' | 'feature' | 'idea' | 'question'} kind
 * @property {string} title     One line.
 * @property {string} text      Lines joined by "\n".
 * @property {string} [contact] One line: a GitHub name or an email, only when the user gave one.
 * @property {{build: string, model: string, android: string}} [device] Only when the user added it.
 * @property {string} installId Random per install (not the debug install id): the rate-limit key only.
 * @property {string} messageId A random UUID the app makes once per message, at Send, and sends again on
 *   every retry: the relay stores and files a message once per messageId (lower case).
 */

export const FEEDBACK_SCHEMA = 1;

/** Hard caps. The app cuts every field to these before it shows the preview, so it is never refused for size. */
export const FEEDBACK_LIMITS = Object.freeze({
  maxBodyBytes: 32 * 1024,
  maxTitleChars: 120,
  maxTextChars: 5000,
  maxContactChars: 100,
  maxDeviceFieldChars: 100,
});

export const FEEDBACK_KINDS = Object.freeze(['bug', 'feature', 'idea', 'question']);

/** The only fields a message may have; any other field refuses it (the app sends nothing else). */
const FIELDS = new Set(['schema', 'messageId', 'kind', 'title', 'text', 'contact', 'device', 'installId']);
/** The device block: these three, all of them, and nothing else. */
const DEVICE_FIELDS = Object.freeze(['build', 'model', 'android']);
const INSTALL_ID = /^[A-Za-z0-9_-]{8,64}$/;
/** A UUID in its usual text form (java.util.UUID.toString, crypto.randomUUID). */
const MESSAGE_ID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
/** Control characters; one-line fields may not hold any, the text keeps \n and \t. */
const CONTROL = /[\u0000-\u001f\u007f]/;
const CONTROL_BUT_LINES = /[\u0000-\u0008\u000b-\u001f\u007f]/;
/**
 * Bidi embeddings, overrides and isolates, and the BOM: they reorder or hide text on screen. Zero-width
 * joiners and the left-to-right and right-to-left marks stay allowed: Persian, Hindi, Hebrew and
 * emoji need them. The app takes these out before the preview.
 */
const REORDERING = /[‪-‮⁦-⁩﻿]/;
/** Half of a surrogate pair on its own: not text. */
const LONE_SURROGATE = /\p{Cs}/u;

class Invalid extends Error {}

/**
 * Checks [input] (parsed JSON) against feedback schema 1. Unlike crash reports, a message with an
 * unknown field is refused, not trimmed: the form sends exactly these fields.
 * @returns {{ok: true, feedback: Feedback} | {ok: false, reason: string}}
 */
export function validateFeedback(input) {
  try {
    return { ok: true, feedback: checked(input) };
  } catch (e) {
    if (e instanceof Invalid) return { ok: false, reason: e.message };
    throw e;
  }
}

function checked(input) {
  if (input === null || typeof input !== 'object' || Array.isArray(input)) throw new Invalid('body must be a JSON object');
  const unknown = Object.keys(input).find((key) => !FIELDS.has(key));
  if (unknown !== undefined) throw new Invalid(`unknown field "${cut(unknown)}"`);
  if (input.schema !== FEEDBACK_SCHEMA) throw new Invalid(`schema must be ${FEEDBACK_SCHEMA}`);
  if (!FEEDBACK_KINDS.includes(input.kind)) throw new Invalid(`kind must be one of ${FEEDBACK_KINDS.join(', ')}`);
  /** @type {Feedback} */
  const feedback = {
    schema: FEEDBACK_SCHEMA,
    kind: input.kind,
    title: line('title', input.title, FEEDBACK_LIMITS.maxTitleChars),
    text: text(input.text),
  };
  if (input.contact !== undefined) feedback.contact = line('contact', input.contact, FEEDBACK_LIMITS.maxContactChars);
  if (input.device !== undefined) feedback.device = device(input.device);
  feedback.installId = installId(input.installId);
  feedback.messageId = messageId(input.messageId);
  return feedback;
}

/**
 * Required: a message without one could not be told from its own retry. The form is not released
 * yet, so no client sends a message without it.
 */
function messageId(value) {
  if (typeof value !== 'string' || !MESSAGE_ID.test(value)) throw new Invalid('messageId must be a UUID');
  return value.toLowerCase();
}

/** A one-line text field, not empty. */
function line(name, value, max) {
  if (typeof value !== 'string' || value.trim() === '') throw new Invalid(`${name} must be a non-empty string`);
  if (value.length > max) throw new Invalid(`${name} is longer than ${max} characters`);
  if (CONTROL.test(value) || REORDERING.test(value) || LONE_SURROGATE.test(value)) {
    throw new Invalid(`${name} must be one line without control or reordering characters`);
  }
  return value.trim();
}

function text(value) {
  if (typeof value !== 'string' || value.trim() === '') throw new Invalid('text must be a non-empty string');
  const lines = value.replaceAll('\r\n', '\n');
  if (lines.length > FEEDBACK_LIMITS.maxTextChars) throw new Invalid(`text is longer than ${FEEDBACK_LIMITS.maxTextChars} characters`);
  if (CONTROL_BUT_LINES.test(lines) || REORDERING.test(lines) || LONE_SURROGATE.test(lines)) {
    throw new Invalid('text holds control or reordering characters');
  }
  return lines.trim();
}

function device(value) {
  if (value === null || typeof value !== 'object' || Array.isArray(value)) throw new Invalid('device must be an object');
  const unknown = Object.keys(value).find((key) => !DEVICE_FIELDS.includes(key));
  if (unknown !== undefined) throw new Invalid(`unknown device field "${cut(unknown)}"`);
  return Object.fromEntries(DEVICE_FIELDS.map((key) => [key, line(`device.${key}`, value[key], FEEDBACK_LIMITS.maxDeviceFieldChars)]));
}

function installId(value) {
  if (typeof value !== 'string' || !INSTALL_ID.test(value)) throw new Invalid('installId must be 8 to 64 of A-Z a-z 0-9 _ -');
  return value;
}

/** A field name from the request, short and plain, for the error reason. */
function cut(name) {
  return name.slice(0, 40).replace(/[^\w.-]/g, '_');
}

// --- The private issue ---

/** GitHub's title limit is 256; shorter reads better in lists. */
const MAX_TITLE = 200;
const KIND_NAMES = Object.freeze({ bug: 'Bug', feature: 'Feature request', idea: 'Idea', question: 'Question' });

/** The labels of a feedback issue: `feedback` and `feedback: <kind>`. */
export function feedbackLabels(feedback) {
  return ['feedback', `feedback: ${feedback.kind}`];
}

/** "Bug: The space bar stops working", cut to fit a list. */
export function feedbackTitle(feedback) {
  const title = `${KIND_NAMES[feedback.kind]}: ${feedback.title}`;
  return title.length <= MAX_TITLE ? title : `${title.slice(0, MAX_TITLE - 3)}...`;
}

/**
 * The hidden last line of a feedback issue: the message id and nothing else. A try whose answer from
 * GitHub was lost finds the issue it made by this line instead of filing a second one. Only the
 * body's last line is matched: the contact and phone fields (inline code) may hold the same text, but
 * never at the end, and the title and text have their punctuation escaped ([literal]).
 * @param {string} id the message id (a lower-case UUID).
 */
export function feedbackMarker(id) {
  return `<!-- feedback-id: ${id} -->`;
}

/**
 * The private issue's body: where it came from, the kind and when, the contact and the phone only
 * when the user gave them, then the text exactly as written, then the hidden [feedbackMarker] of
 * message [id]. Never the install id.
 * @param {Feedback} feedback
 * @param {number} received ms since the epoch.
 * @param {string} [id] the message id.
 */
export function feedbackBody(feedback, received, id) {
  const device = feedback.device;
  return [
    'Sent from the app\'s feedback form through the crash relay, without a GitHub account. This repository is ' +
      'private: nothing here is public. To make it public, move it to the public repo by hand, without the contact.',
    '',
    `- **Kind:** ${KIND_NAMES[feedback.kind]}`,
    `- **Received:** ${utc(received)}`,
    ...(feedback.contact !== undefined ? [`- **Contact:** ${code(feedback.contact)}`] : []),
    ...(device !== undefined
      ? [`- **App version:** ${code(device.build)}`, `- **Phone:** ${code(device.model)}`, `- **Android:** ${code(device.android)}`]
      : []),
    '',
    `**${literal(feedback.title)}**`,
    '',
    quoted(feedback.text),
    '',
    ...(id !== undefined ? [feedbackMarker(id), ''] : []),
  ].join('\n');
}

/** Inline code: GitHub does not ping @names inside it. Backticks would end it, so they become quotes. */
function code(value) {
  return `\`${String(value).replaceAll('`', "'")}\``;
}

/**
 * [text] so that Markdown shows it as written: every ASCII punctuation mark is escaped (no links,
 * headings, @ pings or HTML), and leading spaces, which Markdown would read as code, become no-break
 * spaces that look the same.
 */
function literal(text) {
  return text
    .replace(/[!-/:-@[-`{-~]/g, (c) => `\\${c}`)
    .replace(/^[ \t]+/gm, (lead) => ' '.repeat(lead.replaceAll('\t', '    ').length));
}

/** The text as a quote, each line shown as written. */
function quoted(text) {
  return literal(text).split('\n').map((l) => (l === '' ? '>' : `> ${l}`)).join('\n');
}

/** "2026-12-10 11:59 UTC". */
function utc(ms) {
  return `${new Date(ms).toISOString().slice(0, 16).replace('T', ' ')} UTC`;
}

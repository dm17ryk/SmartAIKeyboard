// Checks one crash report against schema 1 (#248). Pure logic: no I/O.

/**
 * A crash report after validation: only the known fields, in their checked form.
 * @typedef {object} CrashReport
 * @property {1} schema
 * @property {'java' | 'native'} kind
 * @property {number} time        When it happened, ms since the epoch.
 * @property {string} appVersion  e.g. "1.2.3 (build 10203)".
 * @property {string} maker       e.g. "samsung".
 * @property {string} model       e.g. "SM-S938B".
 * @property {string} android     e.g. "16 (API 36)".
 * @property {string} process     "app" or "llm".
 * @property {string} stack       Class names and frames only, lines joined by "\n" (CrashReport.traceOf).
 * @property {number} [signal]    For native crashes: the signal number.
 * @property {string} [dump]      The crash dump (#241). Goes only to the private repo.
 * @property {string} [installId] Random per install: the rate-limit key, stored as given.
 */

export const SCHEMA_VERSION = 1;

/**
 * Hard caps. The dump cap fits the phone's whole dump (CrashDump.kt: two parts of 64K characters
 * each, plus the state lines); the body cap fits the largest dump and stack with JSON escaping.
 */
export const LIMITS = Object.freeze({
  maxBodyBytes: 512 * 1024,
  maxDumpChars: 144 * 1024,
  maxStackChars: 64 * 1024,
  /** 8 exceptions with 60 frames each and their heading lines (CrashReport.MAX_CAUSES, MAX_FRAMES). */
  maxStackLines: 600,
  maxStackLineChars: 1000,
  maxFieldChars: 100,
});

const KINDS = new Set(['java', 'native']);
/** No report from before 2020 or more than a day ahead (the phone's clock may be off). */
const MIN_TIME = Date.UTC(2020, 0, 1);
const MAX_CLOCK_AHEAD_MS = 24 * 3600 * 1000;
const MAX_SIGNAL = 64;
const INSTALL_ID = /^[A-Za-z0-9_-]{8,64}$/;
/** Control characters; line fields may not hold any, multi-line fields keep \n and \t. */
const CONTROL = /[\u0000-\u001f\u007f]/;
const CONTROL_BUT_LINES = /[\u0000-\u0008\u000b-\u001f\u007f]/;
/**
 * Characters that hide text or reorder it on screen (zero-width, bidi controls): a public issue
 * must read as it is. The dump may hold them (typed Hebrew or Arabic); it is never public.
 */
const INVISIBLE = /[​-‏‪-‮⁦-⁩﻿]/;

class Invalid extends Error {}

/**
 * Checks [input] (parsed JSON) against schema 1 at time [now]. Unknown fields are dropped.
 * @returns {{ok: true, report: CrashReport} | {ok: false, reason: string}}
 */
export function validateReport(input, now) {
  try {
    return { ok: true, report: checked(input, now) };
  } catch (e) {
    if (e instanceof Invalid) return { ok: false, reason: e.message };
    throw e;
  }
}

function checked(input, now) {
  if (input === null || typeof input !== 'object' || Array.isArray(input)) throw new Invalid('body must be a JSON object');
  if (input.schema !== SCHEMA_VERSION) throw new Invalid(`schema must be ${SCHEMA_VERSION}`);
  if (!KINDS.has(input.kind)) throw new Invalid('kind must be "java" or "native"');
  /** @type {CrashReport} */
  const report = {
    schema: SCHEMA_VERSION,
    kind: input.kind,
    time: time(input.time, now),
    appVersion: line('appVersion', input.appVersion),
    maker: line('maker', input.maker),
    model: line('model', input.model),
    android: line('android', input.android),
    process: line('process', input.process),
    stack: stack(input.stack),
  };
  if (input.signal !== undefined) report.signal = signal(input.signal);
  if (input.dump !== undefined) report.dump = dump(input.dump);
  if (input.installId !== undefined) report.installId = installId(input.installId);
  return report;
}

/** "samsung SM-S938B, Android 16 (API 36)", as the app writes the phone line. */
export function deviceLine(report) {
  return `${report.maker} ${report.model}, Android ${report.android}`;
}

function time(value, now) {
  if (!Number.isSafeInteger(value) || value < MIN_TIME || value > now + MAX_CLOCK_AHEAD_MS) {
    throw new Invalid('time must be ms since the epoch, not in the future');
  }
  return value;
}

/** A required one-line text field. */
function line(name, value) {
  if (typeof value !== 'string' || value.trim() === '') throw new Invalid(`${name} must be a non-empty string`);
  if (value.length > LIMITS.maxFieldChars) throw new Invalid(`${name} is longer than ${LIMITS.maxFieldChars} characters`);
  if (CONTROL.test(value) || INVISIBLE.test(value)) throw new Invalid(`${name} must be one line without control or invisible characters`);
  return value.trim();
}

function stack(value) {
  if (typeof value !== 'string' || value.trim() === '') throw new Invalid('stack must be a non-empty string');
  if (value.length > LIMITS.maxStackChars) throw new Invalid(`stack is longer than ${LIMITS.maxStackChars} characters`);
  if (CONTROL_BUT_LINES.test(value.replaceAll('\r\n', '\n')) || INVISIBLE.test(value)) throw new Invalid('stack holds control or invisible characters');
  const lines = value.replaceAll('\r\n', '\n').split('\n');
  if (lines.length > LIMITS.maxStackLines) throw new Invalid(`stack has more than ${LIMITS.maxStackLines} lines`);
  if (lines.some((l) => l.length > LIMITS.maxStackLineChars)) throw new Invalid(`a stack line is longer than ${LIMITS.maxStackLineChars} characters`);
  return lines.join('\n');
}

function signal(value) {
  if (!Number.isInteger(value) || value < 1 || value > MAX_SIGNAL) throw new Invalid(`signal must be an integer from 1 to ${MAX_SIGNAL}`);
  return value;
}

function dump(value) {
  if (typeof value !== 'string') throw new Invalid('dump must be a string');
  if (value.length > LIMITS.maxDumpChars) throw new Invalid(`dump is longer than ${LIMITS.maxDumpChars} characters`);
  return value;
}

function installId(value) {
  if (typeof value !== 'string' || !INSTALL_ID.test(value)) throw new Invalid('installId must be 8 to 64 of A-Z a-z 0-9 _ -');
  return value;
}

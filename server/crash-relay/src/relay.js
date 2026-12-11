// The crash relay's request flow (#248): check, rate-limit, store, answer 202, then GitHub in
// waitUntil. The report is stored before any GitHub call, so a GitHub failure loses nothing; a
// missing issue is created again on the signature's next report.

import { error, json, mediaType, readBodyCapped } from './http.js';
import { LIMITS, validateReport } from './validate.js';
import { signatureOf } from './signature.js';
import {
  MAX_NEW_ISSUES_PER_DAY, claimIssue, deleteReportsBefore, dropStoredDump, releaseIssueClaim, restorePendingVersions, saveReport,
  setIssue, takePendingVersions,
} from './store.js';
import { ISSUE_LABELS, dumpFile, dumpPath, issueBody, issueTitle, versionComment } from './github.js';
import { githubClient } from './github-api.js';

export const CRASH_PATH = '/v1/crash';
/** Reports are kept this many days; signatures stay. */
export const REPORT_DAYS = 90;
export { MAX_NEW_ISSUES_PER_DAY };
const DAY_MS = 24 * 3600 * 1000;
/** Rate-limit key for reports without an install id. */
const ANON_KEY = 'anon';
const GLOBAL_KEY = 'global';
/** Seconds a refused phone should wait before it tries again. */
const RETRY_AFTER = { 'retry-after': '60' };
const DEFAULT_ISSUE_REPO = 'dm17ryk/SmartAIKeyboard';
const DEFAULT_DUMP_REPO = 'dm17ryk/SmartAIKeyboard-debug';

/**
 * The Worker's handlers. The parts that reach outside (GitHub's fetch, the clock, report ids, the
 * log) are passed in, so tests run them on fakes.
 * @param {{fetch: typeof fetch, now?: () => number, newId?: () => string, log?: Pick<Console, 'warn' | 'info'>}} deps
 */
export function createRelay({ fetch, now = Date.now, newId = () => crypto.randomUUID(), log = console }) {
  const deps = { fetch, now, newId, log };
  return {
    fetch: (request, env, ctx) => handle(request, env, ctx, deps),
    /** The cron trigger: deletes reports older than REPORT_DAYS. */
    async scheduled(controller, env, ctx) {
      ctx.waitUntil(
        deleteReportsBefore(env.DB, now() - REPORT_DAYS * DAY_MS).then((count) => log.info(`crash-relay: deleted ${count} old reports`)),
      );
    },
  };
}

/** Any unexpected failure answers 500; its message goes to the log only. */
async function handle(request, env, ctx, deps) {
  try {
    return await handleCrash(request, env, ctx, deps);
  } catch (e) {
    deps.log.warn(`crash-relay: request failed: ${e?.message ?? e}`);
    return error(500, 'internal error, try later', RETRY_AFTER);
  }
}

/**
 * Checks before limits: only well-formed reports use up the rate limits, so junk requests cannot
 * block real reports.
 */
async function handleCrash(request, env, ctx, deps) {
  if (new URL(request.url).pathname !== CRASH_PATH) return error(404, 'not found');
  if (request.method !== 'POST') return error(405, 'use POST', { allow: 'POST' });
  if (mediaType(request) !== 'application/json') return error(415, 'content type must be application/json');

  const body = await readBodyCapped(request, LIMITS.maxBodyBytes);
  if (body.tooLarge) return error(413, `body is larger than ${LIMITS.maxBodyBytes} bytes`);
  if (body.text === null) return error(400, 'body is not UTF-8');
  let input;
  try {
    input = JSON.parse(body.text);
  } catch {
    return error(400, 'body is not valid JSON');
  }
  const checked = validateReport(input, deps.now());
  if (!checked.ok) return error(400, checked.reason);
  const report = checked.report;
  if (!(await allowed(env.INSTALL_LIMITER, report.installId ?? ANON_KEY))) return error(429, 'too many reports from this install, try later', RETRY_AFTER);
  if (!(await allowed(env.GLOBAL_LIMITER, GLOBAL_KEY))) return error(429, 'too many reports, try later', RETRY_AFTER);

  const signature = await signatureOf(report);
  const job = { report, signature, id: deps.newId(), received: deps.now() };
  try {
    job.saved = await saveReport(env.DB, job);
  } catch (e) {
    deps.log.warn(`crash-relay: storing a report failed: ${e.message}`);
    return error(503, 'storage unavailable, try later', RETRY_AFTER);
  }
  ctx.waitUntil(followUp(env, deps, job));
  return json(202, { signature, issue: job.saved.issueNumber });
}

/** True when [limiter] lets [key] through; a missing binding (local runs) lets everything through. */
async function allowed(limiter, key) {
  if (!limiter) return true;
  const { success } = await limiter.limit({ key });
  return success;
}

/**
 * The GitHub work after the answer: the issue (or its comment) and the dump, each on its own.
 * Issues use the secret GITHUB_TOKEN; dumps use DUMP_TOKEN when it is set (a token for the private
 * repo only), else GITHUB_TOKEN. Without a token that part is skipped; the report stays in D1.
 */
async function followUp(env, deps, job) {
  const results = await Promise.allSettled([issueWork(env, deps, job), dumpWork(env, deps, job)]);
  for (const result of results) {
    if (result.status === 'rejected') deps.log.warn(`crash-relay: ${job.signature.slice(0, 12)}: ${result.reason?.message ?? result.reason}`);
  }
}

/**
 * Creates the signature's issue when it has none (one request only, at most MAX_NEW_ISSUES_PER_DAY
 * in 24 hours), or comments on new versions.
 */
async function issueWork(env, deps, job) {
  if (!env.GITHUB_TOKEN) throw new Error('GITHUB_TOKEN is not set; the report is kept in D1 only');
  const github = githubClient({ fetch: deps.fetch, token: env.GITHUB_TOKEN });
  const { report, signature, saved } = job;
  const repo = env.ISSUE_REPO || DEFAULT_ISSUE_REPO;
  if (saved.issueNumber !== null) {
    await commentNewVersions(env, github, repo, job);
    return;
  }
  if (!(await claimIssue(env.DB, signature, deps.now()))) {
    deps.log.info(`crash-relay: ${signature.slice(0, 12)}: no issue now (another request is creating it, or the day's ${MAX_NEW_ISSUES_PER_DAY} are used); a later report retries`);
    return;
  }
  let number;
  try {
    const body = issueBody(report, signature, job.received, saved.versions);
    number = await github.createIssue(repo, { title: issueTitle(report), body, labels: [...ISSUE_LABELS] });
  } catch (e) {
    await releaseIssueClaim(env.DB, signature).catch(() => {});
    throw e;
  }
  // The issue exists now: if this fails, the claim lapses after CLAIM_TIMEOUT_MS instead of at once.
  await setIssue(env.DB, signature, number, deps.now(), saved.versions);
}

/**
 * Posts one comment naming the versions still waiting for one, if this request gets them. When
 * GitHub refuses it, they wait again, so a later report of the signature retries.
 */
async function commentNewVersions(env, github, repo, job) {
  const versions = await takePendingVersions(env.DB, job.signature);
  if (versions.length === 0) return;
  try {
    await github.addComment(repo, job.saved.issueNumber, versionComment(versions, job.report));
  } catch (e) {
    await restorePendingVersions(env.DB, job.signature, versions).catch(() => {});
    throw e;
  }
}

/**
 * Puts the dump in the private repo, if the phone sent one and it was kept (the first dumps of a
 * signature), then drops it from D1. A failed upload leaves it in D1.
 */
async function dumpWork(env, deps, job) {
  if (!job.saved.dumpKept) return;
  const token = env.DUMP_TOKEN || env.GITHUB_TOKEN;
  if (!token) throw new Error('no DUMP_TOKEN or GITHUB_TOKEN; the dump is kept in D1 only');
  const github = githubClient({ fetch: deps.fetch, token });
  const repo = env.DUMP_REPO || DEFAULT_DUMP_REPO;
  const text = dumpFile(job.report, job.signature, job.id, job.received);
  await github.putFile(repo, dumpPath(job.signature, job.id), text, `crash relay: dump ${job.id} (${job.signature.slice(0, 12)})`);
  await dropStoredDump(env.DB, job.id);
}

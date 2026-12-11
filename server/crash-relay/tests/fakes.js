// Test doubles for the Worker's bindings (#248): D1, the rate limiters, the waitUntil context and
// GitHub's API. No dependencies: the D1 fake runs the real schema.sql on Node's built-in SQLite.

import { DatabaseSync } from 'node:sqlite';
import { readFileSync, readdirSync } from 'node:fs';

const SCHEMA = new URL('../schema.sql', import.meta.url);
const MIGRATIONS = new URL('../migrations/', import.meta.url);

/** schema.sql, then each migration in name order (0001_..., 0002_...), as they are applied for real. */
function allSql() {
  const migrations = readdirSync(MIGRATIONS).filter((name) => name.endsWith('.sql')).sort();
  return [readFileSync(SCHEMA, 'utf8'), ...migrations.map((name) => readFileSync(new URL(name, MIGRATIONS), 'utf8'))];
}

/** Runs a bound statement synchronously, for batch. */
const RUN = Symbol('run');

/**
 * An in-memory D1 database with schema.sql and the migrations applied. Implements the part of the
 * D1 API the Worker uses: prepare, bind, first, all, run and batch (one transaction), with D1's
 * result shapes.
 */
export function fakeD1() {
  const sqlite = new DatabaseSync(':memory:');
  for (const sql of allSql()) sqlite.exec(sql);
  const runResult = (sql, params) => {
    const { changes, lastInsertRowid } = sqlite.prepare(sql).run(...params);
    return { success: true, results: [], meta: { changes: Number(changes), last_row_id: Number(lastInsertRowid) } };
  };
  const statement = (sql, params) => ({
    [RUN]: () => runResult(sql, params),
    bind: (...args) => statement(sql, args),
    async first(column) {
      const row = sqlite.prepare(sql).get(...params);
      if (row === undefined) return null;
      const plain = { ...row };
      return column === undefined ? plain : plain[column];
    },
    async all() {
      const results = sqlite.prepare(sql).all(...params).map((row) => ({ ...row }));
      return { success: true, results, meta: {} };
    },
    async run() {
      return runResult(sql, params);
    },
  });
  return {
    prepare: (sql) => statement(sql, []),
    async batch(statements) {
      sqlite.exec('BEGIN');
      try {
        const results = statements.map((s) => s[RUN]());
        sqlite.exec('COMMIT');
        return results;
      } catch (e) {
        sqlite.exec('ROLLBACK');
        throw e;
      }
    },
    /** Direct SQL for checks in tests. */
    query: (sql, ...params) => sqlite.prepare(sql).all(...params).map((row) => ({ ...row })),
  };
}

/** A D1 database that fails every call, like an outage. */
export function brokenD1() {
  const fail = async () => { throw new Error('D1 is down'); };
  const statement = { bind: () => statement, first: fail, all: fail, run: fail };
  return { prepare: () => statement, batch: fail };
}

/** A rate limiter that lets [allowed] calls through per key, then refuses. Records each key. */
export function fakeLimiter(allowed = Infinity) {
  const counts = new Map();
  return {
    keys: [],
    async limit({ key }) {
      this.keys.push(key);
      const count = (counts.get(key) ?? 0) + 1;
      counts.set(key, count);
      return { success: count <= allowed };
    },
  };
}

/** The `ctx` of a fetch: keeps the waitUntil promises so a test can wait for them. */
export function fakeContext() {
  const pending = [];
  return {
    waitUntil: (promise) => { pending.push(promise); },
    settle: () => Promise.all(pending),
  };
}

/**
 * GitHub's REST API, for the calls the relay makes: create an issue, comment on one, put a file.
 * [failing] names the calls that answer 500 ("issue", "comment", "file"). Records every request.
 */
export function fakeGithub({ failing = [], firstIssue = 300 } = {}) {
  const calls = [];
  let nextIssue = firstIssue;
  const fail = new Set(failing);
  const held = new Set();
  let openGate = () => {};
  let gate = Promise.resolve();
  const answer = (status, body) => new Response(JSON.stringify(body), { status, headers: { 'content-type': 'application/json' } });
  async function fetch(input, init = {}) {
    const url = new URL(typeof input === 'string' ? input : input.url);
    const body = init.body ? JSON.parse(init.body) : null;
    const call = { method: init.method ?? 'GET', path: url.pathname, headers: new Headers(init.headers), body };
    calls.push(call);
    const kind = callKind(call);
    if (kind === null) return answer(404, { message: 'Not Found' });
    if (held.has(kind)) await gate;
    if (fail.has(kind)) return answer(500, { message: 'Server Error' });
    if (kind === 'issue') return answer(201, { number: nextIssue++ });
    return answer(201, {});
  }
  return {
    fetch,
    calls,
    /** The recorded calls of one kind: "issue", "comment" or "file". */
    of: (kind) => calls.filter((call) => callKind(call) === kind),
    /** Lets calls of [kind] succeed from now on. */
    heal: (kind) => fail.delete(kind),
    /** Makes calls of [kind] wait until release(): for races between requests. */
    hold(kind) {
      held.add(kind);
      gate = new Promise((resolve) => { openGate = resolve; });
    },
    /** Lets the held calls go on. */
    release() {
      held.clear();
      openGate();
    },
  };
}

function callKind({ method, path }) {
  if (method === 'POST' && /^\/repos\/[^/]+\/[^/]+\/issues$/.test(path)) return 'issue';
  if (method === 'POST' && /^\/repos\/[^/]+\/[^/]+\/issues\/\d+\/comments$/.test(path)) return 'comment';
  if (method === 'PUT' && /^\/repos\/[^/]+\/[^/]+\/contents\/.+$/.test(path)) return 'file';
  return null;
}

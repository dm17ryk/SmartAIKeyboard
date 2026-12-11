# Crash relay

A small Cloudflare Worker that lets Typegrain report a crash without a GitHub account (#248). The
app sends the crash to the Worker; the Worker stores it, groups it with earlier reports of the same
bug, and opens or updates a GitHub issue. It runs on Cloudflare's free plan (no card): Workers and a
D1 database, no R2 (#103).

## What it does

- **`POST /v1/crash`** takes one crash report as JSON (schema 1, below), checks it and stores it in D1.
- **Signature:** reports of the same bug share a signature: a SHA-256 of the kind, the exception
  class and the top 5 app frames (`com.github.dm17ryk.smartaikeyboard`), without line numbers and
  with lambda and `$1` numbers removed. For native crashes: the signal and the top 5 frames,
  without addresses, offsets and build ids, and with the library's file name only (the install
  folder has random parts).
- **GitHub:**
  - The first report of a signature opens an issue in `dm17ryk/SmartAIKeyboard`, labelled
    `type: bug` and `area: release`. It holds the device line, the app version and the stack.
  - A known signature in a new app version adds one comment to its issue. If GitHub refuses the
    comment, the version waits in D1 and the next report of that signature posts it.
  - The dump, if the phone sent one, goes to the private `dm17ryk/SmartAIKeyboard-debug` repo as
    `crashes/relay/<signature>/<report id>.txt`.
- **Order:** the report is stored first, then the Worker answers, then it calls GitHub in the
  background. If GitHub fails, nothing is lost: the report stays in D1, and a missing issue is
  created on the next report of that signature.
- **Caps against flooding** (the endpoint is open to anyone):
  - at most 20 new issues in any 24 hours, counted by when each issue is opened (issues being
    created hold a slot); a signature over the cap gets its issue from a later report;
  - at most 20 app versions listed (and commented on) per signature;
  - only the first 10 reports of a signature keep their dump.
- **Cleanup:** once a dump is in the private repo, it is dropped from D1. A daily cron trigger
  deletes reports older than 90 days. Signatures (counts, versions, issue numbers) stay.

## Privacy

- **No IP address.** The Worker never reads `CF-Connecting-IP` or any other address header, stores
  none and logs none. Workers Logs are off in `wrangler.toml`, so the requests' details are not
  kept in the Worker's logs at Cloudflare either.
- **No dump in public.** The issue holds the stack (class names and frames, no exception messages,
  as the app builds it) and the device line. The dump can hold debug events, so it goes only to the
  private debug repo. Dumps stay there until they are deleted by hand; the 90-day cleanup covers
  D1 only.
- **Public text is plain.** Issue titles keep only the characters of class, method and library
  names; other values sit in code spans (no `@` pings), and text with hidden or reordering
  characters (zero-width, bidi controls) is refused.
- **Install id:** random, made on the phone, not derived from the device. It is only a rate-limit
  key and is stored with the report as given. It is never posted on GitHub.
- **Unknown fields are dropped** before anything is stored.

## The request

`POST /v1/crash` with `Content-Type: application/json`:

| Field | Type | Notes |
|---|---|---|
| `schema` | number | `1` |
| `kind` | string | `"java"` or `"native"` |
| `time` | number | when it crashed, ms since the epoch |
| `appVersion` | string | e.g. `"1.2.3 (build 10203)"` |
| `maker`, `model` | string | e.g. `"samsung"`, `"SM-S938B"` |
| `android` | string | e.g. `"16 (API 36)"` |
| `process` | string | `"app"` or `"llm"` |
| `stack` | string | class names and frames only, lines joined by `\n` (`CrashReport.traceOf`); no zero-width or bidi control characters |
| `signal` | number | optional, native crashes: the signal (read from the stack when missing) |
| `dump` | string | optional, the crash dump (#241) |
| `installId` | string | optional, 8 to 64 of `A-Z a-z 0-9 _ -` |

Caps: the body 512 KB; the stack 64K characters, 600 lines, 1000 characters a line; text fields 100
characters on one line; the dump 144K characters (the phone's dump is at most two 64K parts and the
state lines).

Answers:

| Status | When |
|---|---|
| `202` `{"signature": "...", "issue": 123}` | stored; `issue` is `null` until the issue exists (the first report of a signature) |
| `400` `{"error": "..."}` | not JSON, or a field is missing or wrong (the reason says which) |
| `404` | another path |
| `405` | another method than POST |
| `413` | the body is larger than 512 KB (by `Content-Length` or by what arrives) |
| `415` | the content type is not `application/json` |
| `429` | too many reports: 5 a minute per install id, 10 a minute in all (counted only for valid reports); `Retry-After: 60` |
| `500` | an unexpected error; try again later |
| `503` | D1 is unavailable; try again later |

## Setup (Dmitry, once)

You need Node.js (any recent version). `npx wrangler` downloads Wrangler, Cloudflare's tool, on
first use; nothing is installed in the repo. Run the commands in this folder
(`server/crash-relay`).

1. **Cloudflare account.** Sign up for free at <https://dash.cloudflare.com/sign-up> with an email
   and a password. The free plan needs no card.
2. **Log in Wrangler.** It opens the browser to allow access:

   ```
   npx wrangler login
   ```

3. **Create the database:**

   ```
   npx wrangler d1 create crash-relay
   ```

   It prints a `database_id`. Paste it into `wrangler.toml` in place of `PASTE-THE-DATABASE-ID-HERE`
   and commit that change (the id is not a secret).
4. **Create the tables:**

   ```
   npx wrangler d1 execute crash-relay --remote --file schema.sql
   ```

5. **GitHub tokens.** In GitHub: Settings, Developer settings, Personal access tokens, Fine-grained
   tokens, Generate new token. A fine-grained token has the same permissions on every repo it is
   given, so two tokens keep the public repo's code out of reach:
   - **Issues token:** repository access "Only select repositories": `SmartAIKeyboard`;
     permissions: **Issues: Read and write**.
   - **Dump token:** repository access: `SmartAIKeyboard-debug`; permissions:
     **Contents: Read and write**.

   One token with both permissions on both repos works too (put it in `GITHUB_TOKEN` only), but
   it can then also write code to the public repo.
6. **Store the tokens as Worker secrets.** Each command asks for the value; it is never in a file:

   ```
   npx wrangler secret put GITHUB_TOKEN
   npx wrangler secret put DUMP_TOKEN
   ```

7. **Deploy:**

   ```
   npx wrangler deploy
   ```

   It prints the Worker's address, e.g. `https://crash-relay.<your-subdomain>.workers.dev`.
8. **Test it** with the sample crash in `examples/test-crash.json` (Windows has `curl.exe`):

   ```
   curl.exe -i -X POST https://crash-relay.<your-subdomain>.workers.dev/v1/crash -H "content-type: application/json" --data-binary "@examples/test-crash.json"
   ```

   The answer is `202` with a signature and `"issue": null`. Within a few seconds a new issue
   "Crash: IllegalStateException in RelayTest.check" appears in SmartAIKeyboard and the dump in
   SmartAIKeyboard-debug under `crashes/relay/`. Send it again: the answer now has the issue
   number. Close the test issue afterwards. If no issue appears, `npx wrangler tail` shows the
   Worker's log lines while you send it again (no addresses in them).

To change the Worker later, edit the code and run `npx wrangler deploy` again. A change to
`schema.sql` must keep `CREATE TABLE IF NOT EXISTS` and is applied with step 4.

## Tests

No install needed: Node's own test runner, with fakes for D1 (Node's built-in SQLite running
`schema.sql`), the rate limiters and GitHub. From the repo root:

```
node --test server/crash-relay
```

CI runs them on every pull request.

## Files

- `src/index.js`: the Worker's entry; `src/relay.js`: the request flow and the cron cleanup.
- `src/validate.js`: schema 1 and its caps; `src/signature.js`: signatures.
- `src/store.js`: the D1 queries; `schema.sql`: the tables.
- `src/github.js`: issue, comment and dump texts; `src/github-api.js`: the GitHub calls.
- `src/http.js`: answers and the capped body read.

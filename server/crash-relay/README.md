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
  - The first report of a signature opens an issue in `TypeGrain-SW/SmartAIKeyboard`, labelled
    `type: bug` and `area: release`. It holds the device line, the app version and the stack.
  - A known signature in a new app version adds one comment to its issue. If GitHub refuses the
    comment, the version waits in D1 and the next report of that signature posts it.
  - The dump, if the phone sent one, goes to the private `TypeGrain-SW/SmartAIKeyboard-debug` repo as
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

## Feedback (#278)

- **`POST /v1/feedback`** takes one message from the app's feedback form (schema 1, below): a bug,
  a feature request, an idea or a question, from someone without a GitHub account.
- **Private only.** Each message becomes an issue in the **private** repo (`FEEDBACK_REPO`,
  `TypeGrain-SW/SmartAIKeyboard-debug`), labelled `feedback` and `feedback: <kind>`. Nothing goes to
  the public repo by itself; the Worker refuses to file feedback when `FEEDBACK_REPO` names the
  public `ISSUE_REPO`. Good items are moved to the public repo by hand, without the contact.
- **Order:** checks, then the limits and the store in one D1 statement, then the answer `202`,
  then the issue in the background. If GitHub fails (or no token is set), the message waits in D1
  and the daily cron trigger files it (the oldest 20 a run). Once the issue exists, the message is
  dropped from D1; its row (kind, time, the form's id) stays for the limits.
- **One issue per message, even when GitHub's answer is lost.** Each issue ends with a hidden line
  `<!-- feedback-id: <message id> -->`. A message sent to GitHub before (`issue_tried`) whose issue
  number is not stored is looked up by that line among the private repo's issues since it arrived
  before it is filed again; if GitHub cannot be asked, it waits. An issue made whose number could
  not be stored is tried 3 times, then found by its line once the claim (10 minutes) lapses.
- **Limits** (in D1, counted over the last 24 hours, valid messages only):
  - 5 messages per install (the form's own random id, not Debug mode's install id);
  - 100 messages from everyone together.
- **Cleanup:** the daily cron trigger deletes feedback rows older than 90 days, filed or not. The
  private issues stay until they are deleted by hand.
- **Body text:** the issue shows the text as written: every Markdown character is escaped, so no
  `@` ping, link or heading comes from a message. The contact and the phone details appear only
  when the user added them. The form's id is never posted; the message id only on the hidden line.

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

## The feedback request

`POST /v1/feedback` with `Content-Type: application/json`. Unlike a crash report, a message with
any other field is refused (`400 invalid`):

| Field | Type | Notes |
|---|---|---|
| `schema` | number | `1` |
| `messageId` | string | a UUID the app makes once per message, at Send, and sends again on every retry. Required: a body without one is refused (`400 invalid`); the form is not released yet, so no client sends one without it |
| `kind` | string | `"bug"`, `"feature"`, `"idea"` or `"question"` |
| `title` | string | one line, at most 120 characters |
| `text` | string | lines joined by `\n`, at most 5000 characters |
| `contact` | string | optional: a GitHub name or an email, one line, at most 100 characters |
| `device` | object | optional: exactly `build`, `model` and `android`, one line each, at most 100 characters |
| `installId` | string | the form's random id, 8 to 64 of `A-Z a-z 0-9 _ -`: the per-install limit's key only |

No control characters (the text keeps `\n` and `\t`), no bidi embeddings, overrides or isolates,
no BOM. Zero-width joiners and direction marks are fine (Persian, Hebrew, emoji need them). The body
is at most 32 KB.

Answers: `202 {"id": "<messageId>"}` when stored. A retry of a message the relay already has (the
phone never got the first answer) gets the same `202` and changes nothing: no second row, no second
issue, no place in the limits. The message id is the row's id, and the row is kept 90 days from its
arrival. The app deletes a message it could not send within 30 days of the first try, so every
retry arrives while the row is still there. Every error is
`{"error": "...", "code": "..."}`; the
app shows its own message for the code:

| Status | `code` | When |
|---|---|---|
| `400` | `invalid` | a field is missing, wrong, too long, or unknown (the reason says which) |
| `400`, `405`, `415` | `bad_request` | not JSON, not UTF-8, another method than POST, or not `application/json` |
| `413` | `too_large` | the body is larger than 32 KB |
| `429` | `install_limit` | 5 messages from this install in the last 24 hours; `Retry-After` says when a place frees |
| `429` | `daily_cap` | 100 messages from everyone in the last 24 hours; `Retry-After` as above |
| `500` | `internal` | an unexpected error; try again later |
| `503` | `unavailable` | D1 is unavailable; try again later |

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

### Adding the feedback form (#278), once

1. **The feedback table:**

   ```
   npx wrangler d1 execute crash-relay --remote --file migrations/0001_feedback.sql
   ```

2. **A token for the private issues.** Either give the dump token (step 5) **Issues: Read and
   write** on `SmartAIKeyboard-debug` as well, or make a third fine-grained token with only that
   permission on only that repo and store it:

   ```
   npx wrangler secret put FEEDBACK_TOKEN
   ```

   The Worker uses `FEEDBACK_TOKEN`, else `DUMP_TOKEN`, else `GITHUB_TOKEN`.
3. **Labels (optional).** GitHub creates `feedback` and `feedback: bug` (`feature`, `idea`,
   `question`) in `SmartAIKeyboard-debug` with the first issue; create them first to pick colors.
4. **Deploy** (`npx wrangler deploy`) and send `examples/test-feedback.json`:

   ```
   curl.exe -i -X POST https://crash-relay.<your-subdomain>.workers.dev/v1/feedback -H "content-type: application/json" --data-binary "@examples/test-feedback.json"
   ```

   The answer is `202` with the file's `messageId`; a private issue "Question: Relay test" appears
   in `SmartAIKeyboard-debug`. Close it afterwards. Sending the file again answers `202` and files
   nothing: it is the same message. To test again, change its `messageId` (any other UUID).

Later migrations go in `migrations/` with the next number; each is applied once, the same way.

## Tests

No install needed: Node's own test runner, with fakes for D1 (Node's built-in SQLite running
`schema.sql` and the migrations), the rate limiters and GitHub. From the repo root:

```
node --test server/crash-relay
```

CI runs them on every pull request.

## Files

- `src/index.js`: the Worker's entry; `src/relay.js`: the request flows and the cron trigger.
- `src/validate.js`: schema 1 and its caps; `src/signature.js`: signatures.
- `src/store.js`: the D1 queries; `schema.sql`: the tables; `migrations/`: later tables.
- `src/feedback.js`: the feedback check and its issue texts; `src/feedback-store.js`: its D1 queries.
- `src/github.js`: issue, comment and dump texts; `src/github-api.js`: the GitHub calls.
- `src/http.js`: answers and the capped body read.

## License

Part of Typegrain, under the repository's [PolyForm Noncommercial License 1.0.0](../../LICENSE).
Commercial use needs a license from the author: see [COMMERCIAL.md](../../COMMERCIAL.md).

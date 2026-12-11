title: Debug logs for testers: consent, an install id, delete and share the logs
issue: 231
pr: 234
merged: 2026-12-11T08:19:07Z
events: settings_debug
---
Turning on Debug mode first asks for consent and says what the logs hold; each install gets a random id.
The logs are capped at 10 MB, can be deleted at any time, and Share logs sends them through any app.

Test:
- Open Settings > Debug and turn Debug mode on: the consent screen explains what is logged.
- Type a little, then tap Share logs and send them to yourself.
- Tap Delete logs: the logs are gone and the size shows 0.

Watch for:
- Anything typed in a password or private field must never be in the logs.

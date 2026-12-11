title: Bolder autocorrect, saved user dictionary, debug mode with logs and updates
pr: 16
merged: 2026-12-08T10:38:32Z
events: settings_debug
tested: 2026-12-08
---
Autocorrect fixes more simple typos and a missing last letter; learned words survive a restart.
Settings > Debug turns on debug logs and in-app development updates.

Test:
- Type a few words with one wrong letter and press Space.
- Restart the phone and check learned words are still known.
- Open Settings > Debug and check for an update.

Watch for:
- Correct rare words changed by autocorrect.

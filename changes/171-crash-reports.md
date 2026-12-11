title: Crash reports kept on the phone and offered for GitHub
issue: 171
pr: 174
merged: 2026-12-10T19:36:32Z
---
If Typegrain stops unexpectedly, Settings shows a card next time with Report on GitHub, Copy and Dismiss.
Nothing is sent by itself; a report holds code frames only, no typed text.

Test:
- Open Settings > Help & feedback and check the Offer to report crashes switch.
- If a crash card shows, tap Copy and read it: no words or messages inside.

Watch for:
- A crash card that keeps coming back after Dismiss.

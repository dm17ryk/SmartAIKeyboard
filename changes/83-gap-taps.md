title: Taps in the gaps between keys press the nearest key
issue: 83
pr: 87
merged: 2026-12-09T01:24:50Z
events: gap
tested: 2026-12-09
---
A tap that lands in the margin between two keys now presses the nearest key instead of doing nothing.

Test:
- Type fast in a chat for a minute and watch for lost letters.
- Tap carefully between two keys: the nearer key types.

Watch for:
- The wrong neighbour key typed.

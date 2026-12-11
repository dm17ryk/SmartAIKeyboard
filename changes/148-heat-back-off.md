title: The on-device model slows down or pauses when the phone gets hot
issue: 148
pr: 157
merged: 2026-12-10T19:32:50Z
tested: 2026-12-10
---
When the phone warms up, the AI model runs with fewer threads; when it is hot, no new run starts and the panel says "The phone is hot. Try again in a minute."

Test:
- Run several Fix & style or AI translations in a row.
- If the phone gets hot, check the message and that a running answer stops cleanly.

Watch for:
- Runs that stay blocked after the phone has cooled down.

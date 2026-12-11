title: A word before an apostrophe waits for the rest before it is corrected
issue: 107
pr: 111
merged: 2026-12-09T15:04:27Z
events: contraction
---
"o'clock" typed correctly no longer becomes "i'clock": the word before an apostrophe is corrected only after the rest is typed.
Short contraction endings ("o'm" to "i'm") are still fixed.

Test:
- Type "o'clock" and "y'all" followed by Space: they stay.
- Type "o'm" then Space: it becomes "i'm".

Watch for:
- Contractions no longer corrected.

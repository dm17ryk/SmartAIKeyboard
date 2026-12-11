title: A clear one-key typo is fixed even when a more common word is close
issue: 247
pr: 252
merged: 2026-12-11T10:50:45Z
---
A typo one key away from a word was kept when a more common word that needs two slips scored close to it; the word one slip away now wins.

Test:
- Start a message with `Каома` and press Space: it becomes `Карма`.

Watch for:
- A correctly typed rare word being changed after this update.

title: Autocorrect: е/ё spellings and long words no longer block a correction
issue: 193, 194
pr: 196
merged: 2026-12-10T21:02:53Z
tested: 2026-12-10
---
A word with an е/ё twin (все/всё) no longer blocks a correction as a close rival.
Long words with two or three typos are corrected when the fix is clear.

Test:
- In Russian, type a typo of "все" such as "вче" and press Space.
- Type a long Russian word with two typos, such as "Пользоапль".

Watch for:
- A long word replaced by a different long word.

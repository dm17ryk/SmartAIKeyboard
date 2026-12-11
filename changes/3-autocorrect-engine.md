title: Offline autocorrect with sentence context
pr: 3
merged: 2026-12-07T20:33:23Z
events: merge, undo
tested: 2026-12-08
---
An offline autocorrect engine fixes typos using key distances and the word before, and joins words split by a stray space.
Backspace right after a correction brings back what was typed.

Test:
- Type a sentence with typos in English, Russian and Hebrew.
- Type a word with a stray space inside it, such as "he llo".
- Press Backspace right after a correction.

Watch for:
- A correct word replaced by another word.

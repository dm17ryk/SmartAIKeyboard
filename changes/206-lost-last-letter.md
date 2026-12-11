title: Autocorrect: a word wins over the same word with a lost last letter
issue: 206
pr: 213
merged: 2026-12-11T00:20:42Z
tested: 2026-12-11
---
A typo one key away from a word is corrected again, even when a longer form of that word scores about the same.
The debug log's word event now says why a word was kept.

Test:
- In a chat, type "a fsr" and press Space: it becomes "a far".
- Type short Russian words with one wrong letter and press Space.

Watch for:
- A correct word replaced by a longer form of itself.
- Typos that are still left as typed.

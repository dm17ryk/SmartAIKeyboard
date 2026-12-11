title: A word typed across a language switch is committed in one alphabet
issue: 245
pr: 249
merged: 2026-12-11T10:28:23Z
---
Letters typed on another layout no longer leave a word with look-alike letters from two alphabets (Latin and Cyrillic); the word is put in the alphabet most of its letters use, then checked as usual.

Test:
- Type `sh`, switch to Russian, type `оо`, switch back, type `t` and Space: the result is the Latin `shoot`.
- Type `SMS-ку`: it stays as typed.

Watch for:
- A word that really mixes alphabets being changed.

title: A word edited after a correction is corrected again; undo learns only a kept word
issue: 188
pr: 192
merged: 2026-12-10T19:56:36Z
events: pick_up, undo_kept
tested: 2026-12-10
---
After an undo or a Backspace into a finished word, the whole word is picked up again, so suggestions and Space correction work on it.
An undone correction is learned only if you keep the word.

Test:
- Type a typo, let it be corrected, press Backspace to undo, then fix a letter and press Space.
- Backspace into a finished word, change a letter and press Space.
- Check Learned words: undone typos must not be there.

Watch for:
- Contractions with an apostrophe that break.
- Letters doubled or lost when the word is picked up.

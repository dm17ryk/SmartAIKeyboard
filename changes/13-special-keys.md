title: Nicer special keys, action-aware Enter, space cursor control, word delete, auto-caps
pr: 13
merged: 2026-12-08T00:02:12Z
---
New Shift, Backspace and Enter icons; Enter shows the field's action (send, search, go).
Hold space and slide to move the cursor, slide left on Backspace to delete words, and sentences start with a capital.

Test:
- Open a search field and check the Enter icon.
- Hold space and slide to move the cursor.
- Slide left from Backspace to delete two words.

Watch for:
- A quick swipe on space that moves the cursor instead of changing language.

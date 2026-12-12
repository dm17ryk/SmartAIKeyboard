title: No Shift key on Hebrew letters, which have no capitals
issue: 272, 297
---
Hebrew (and any layout whose letters have no capital form) no longer shows a Shift key: its bottom letter row lines up with the rows above, and Delete stays at the right.

Test:
- Switch to Hebrew: the bottom letter row starts with ז, has no Shift, and Delete sits at the right edge.
- Long-press a Hebrew key (ס, ב): its symbols still pop up.
- Switch to English or Russian: Shift is there and capitals work as before.
- In English turn on Caps Lock, switch to Hebrew and tap Delete: it deletes the letter before the cursor.

Watch for:
- Shift + Delete (delete forward) is not available on the Hebrew page, which has no Shift.
- Hebrew autocorrect of slips on the bottom row (ז ס ב ... ץ), whose keys moved.

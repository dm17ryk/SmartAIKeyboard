title: Shift + Delete deletes forward; the Delete slide highlights the words it will delete
issue: 38
pr: 224
merged: 2026-12-11T07:11:56Z
---
With Shift turned on by you (not the automatic capital), Delete removes the character after the cursor.
Holding Delete and sliding left now selects the words it will delete, one more per step.

Test:
- Put the cursor in the middle of a word, tap Shift, then Delete: the letter after the cursor goes and Shift turns off.
- Double-tap Shift (Caps Lock) and hold Delete: it keeps deleting forward.
- Hold Delete and slide left: words light up one by one; slide back to Delete or up off the keys to cancel.

Watch for:
- Delete after ". " eating the next character (the automatic capital must not delete forward).
- An emoji cut in half.

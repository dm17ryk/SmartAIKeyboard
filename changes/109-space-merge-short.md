title: Autocorrect: a word is not glued to the broken word after it
issue: 109
events: merge
---
When a space breaks the word after a short word, only the broken word is joined back: "No o e" becomes "No one", not "Noone".

Test:
- Type "No o e" and press Space: it becomes "No one".
- Type "при в ет" and press Space: it still becomes "привет".

Watch for:
- A short word joined with the word after it into one word.
- A word split by a stray space that is no longer joined back.

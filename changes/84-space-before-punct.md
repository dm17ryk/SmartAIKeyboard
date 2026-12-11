title: The space before . , ! ? is removed whoever typed it
issue: 84
pr: 92
merged: 2026-12-09T02:06:54Z
events: punct_glue
tested: 2026-12-09
---
"word ." becomes "word." also after a picked suggestion, a number, a retyped space or a field restart.

Test:
- Type "100% ," and check the space goes.
- Pick a suggestion, then type a period.
- Type a word, Backspace the space, type Space and a comma.

Watch for:
- A space removed in a URL, email or password field.

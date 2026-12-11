title: Fix & style main button (Translate, Fix, Rewrite), Fix errors and Punctuation
issue: 137
pr: 141
merged: 2026-12-10T08:42:19Z
events: tool_style
tested: 2026-12-10
---
Chips in the Fix & style panel only select; one main button runs the choice and reads Translate, Fix or Rewrite (Stop while it writes).
Two new tasks come first: Fix errors and Punctuation.

Test:
- Type a sentence with mistakes, open Fix & style, pick Fix errors and tap Fix.
- Try Punctuation on text with missing commas.
- After an answer, pick another style: it runs at once.

Watch for:
- Punctuation changing words.

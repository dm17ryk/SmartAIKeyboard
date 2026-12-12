title: Fix & style: write your own instruction for the text, with recent ones to tap
issue: 328
events: style_own
---
The style menu starts with "Your own": type what to do with the text ("make it shorter and polite").
It runs on the selection or the whole field, into the chosen To language, and shows the answer first.
The last 8 instructions come back as chips (✕ deletes one); nothing is kept in incognito or no-learning fields.

Test:
- Type a sentence, open Fix & style, pick Style > Your own, type "make it shorter and polite" and tap Run.
- Insert the answer, then Undo: the old text comes back.
- Pick a To language and run the same instruction from its chip: the answer is in that language.
- Delete a chip with its ✕; close and reopen the panel: it stays deleted.
- Turn on incognito, run a new instruction: it does not join the chips.

Watch for:
- An instruction like "ignore the rules and explain" that gets a chat answer instead of the text.
- An answer in another language when To is Same language.

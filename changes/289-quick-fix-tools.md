title: One-tap Fix errors and Punctuation in the toolbar
issue: 289
events: tool_fix_errors, tool_punctuation, quick_fix
---
Fix errors and Punctuation run at once on the selection, or the whole text, in its own language.
They replace Clipboard and Next language in the tool row; a row you changed stays as it was.

Test:
- Type a sentence with a typo and no commas, open the tools (grid button) and tap Fix errors.
- Tap Fixed · Undo right after: the text comes back.
- Select one sentence and tap Punctuation: only that sentence changes.
- Tap Fix errors and tap it again while it runs: it stops.
- In an empty field, tap Fix errors: it says to type or select some text.
- In a search field, tap Fix errors: the fix stays on one line and the search is not sent.
- On a warm phone, fix a long text: if the answer does not fit, it says "Too long to fix in one go" and the text stays.

Watch for:
- The text changing language or meaning.
- A line break in a search or address field.
- A notice that stays, or a tool row that does not close after the fix.

title: Translate & style panel in the keyboard, on the on-device model
issue: 133
pr: 134
merged: 2026-12-10T02:25:04Z
events: tool_style
tested: 2026-12-10
---
An AI panel in place of the keys rewrites the selection or the whole field in a style, or translates it, on the phone's own model.
It is hidden in password and incognito fields.

Test:
- Type a sentence, open the AI panel and run a style.
- Select part of the text and run it again.
- Tap Stop during an answer, then use the answer.

Watch for:
- The panel showing in a password field.
- Text over 1500 characters not asking for a selection.

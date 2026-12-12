title: Code blocks keep the tools: only real passwords hide the AI tools
issue: 303
---
A field that only asks for no learning or no suggestions (Telegram's code block, a secret chat, an incognito tab) keeps every tool, the AI ones too: they all run on the phone (Dmitry's decision on #303). Nothing is learned there, and no suggestions show, as before.
Real password fields keep today's behaviour: no AI tools, no learning.

Test:
- In Telegram's expanded editor, put the cursor in a Code block and tap the grid: Fix & style, Translate, Fix errors and Punctuation are on the row, and More shows every tool.
- In the code block, use Fix errors, Translate, Draw me and Picture to art, then the clipboard and Edit text.
- Type in the code block: no suggestions, no autocorrect.
- In a password field (a login page), tap the grid: only X, More and Hide; More has no AI tools.

Watch for:
- A word typed in a code block showing up later as a suggestion.

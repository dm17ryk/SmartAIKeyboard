title: Fix & style: drop-down menus for language and style; every slang can be picked
issue: 207, 208
pr: 211
merged: 2026-12-10T23:58:33Z
events: tool_style
---
The Fix & style panel has two drop-down buttons, the answer language and the style, instead of rows of chips.
Any slang can be picked on any text; Hebrew gets a Yiddish-flavoured style.

Test:
- Open Fix & style, tap the style button and scroll the grouped menu.
- Search the language menu, pick a language and run a style.
- Pick Cockney on Russian text: it should translate into Cockney English.
- Press Back while a menu is open: only the menu closes.

Watch for:
- Menus that do not close or that cover the answer for good.
- Menus that look wrong in Hebrew (right to left).

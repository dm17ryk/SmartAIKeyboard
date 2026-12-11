title: Translate panel with From and To, swap, Type, Copy and Use
issue: 149
pr: 165
merged: 2026-12-10T20:09:49Z
events: translate, tool_translate
tested: 2026-12-10
---
A Translate tool opens a panel with From and To languages, a swap button, Detect, recent pairs, Copy and Use.

Test:
- Type a sentence, open the tools and tap Translate.
- Set From to Detect, pick a To language and translate; then tap Swap.
- Use Type to write text in the panel, then Copy and Use.

Watch for:
- A wrong detected language.
- Use replacing more or less text than shown.

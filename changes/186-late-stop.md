title: A late Stop no longer ends the next AI request at once
issue: 186
events: tool_style, tool_translate, tool_fix_errors
---
Tapping Stop just as an AI answer finished could make the next Style, Translate or Fix errors come back empty.

Test:
- Start a Style rewrite and tap Stop right as it finishes, then run Style again: it gives a full answer.

Watch for:
- An AI tool that returns nothing straight after a Stop.

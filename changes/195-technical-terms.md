title: Technical terms are known; Latin words inside Russian or Hebrew text are kept
issue: 195
pr: 203
merged: 2026-12-10T22:12:19Z
tested: 2026-12-11
---
Terms like gpt, sql, json and apk are known words (and become GPT, SQL, JSON).
A Latin word typed inside Russian or Hebrew text is replaced only when the fix is clear; otherwise it is only offered.

Test:
- Type "gpt" and "json" then Space: they become GPT and JSON.
- In Russian text, type an English term such as "regex" or "lte": it must stay.
- In Russian text, type an English typo such as "becuase": it is still fixed.

Watch for:
- Terms or names in mixed text changed by autocorrect.

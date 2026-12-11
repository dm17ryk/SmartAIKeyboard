title: Fix & style answers use the real slang of the text's language
issue: 135
pr: 136
merged: 2026-12-10T02:35:44Z
events: tool_style
tested: 2026-12-10
---
The style panel's AI prompt has new rules and three worked examples, so answers keep the meaning and use the slang of the text's own language.

Test:
- Run Gen Z on a Russian sentence and on a Hebrew one.
- Run Formal on a casual English sentence.

Watch for:
- English slang in a Russian or Hebrew answer.
- Answers that add facts or change the person or tense.

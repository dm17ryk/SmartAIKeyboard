title: Common misspellings are corrected and never suggested
issue: 205
pr: 209
merged: 2026-12-11T00:08:06Z
---
Frequent misspellings that sat in the word lists (like "alot", "untill", "вообщем") are now corrected and never offered in the strip.
Slang written on purpose and accepted variants are left alone.

Test:
- Type "alot", "untill" and "definately", each followed by Space.
- Type "вообщем" and "сдесь" in Russian.
- Type a casual form such as "gonna" or "щас": it must stay.

Watch for:
- A real word or a name that is changed.
- A misspelling still shown in the suggestion strip.

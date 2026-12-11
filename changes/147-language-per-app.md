title: The keyboard opens in the language last used in each app
issue: 147
pr: 153
merged: 2026-12-10T10:39:44Z
---
Each app remembers its keyboard language, so one chat can open in Hebrew and another in English.
Settings > Typing > Language chooses Each app's own, Last used or Always one.

Test:
- Switch to Hebrew in one app and to English in another, then go back to each.
- Try Last used and Always one in Settings > Typing > Language.

Watch for:
- A wrong language when an app opens.

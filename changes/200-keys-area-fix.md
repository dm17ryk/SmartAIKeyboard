title: The keys area always shows the keys or the open panel
issue: 200
pr: 202
merged: 2026-12-10T22:10:03Z
events: tool_translate
tested: 2026-12-10
---
With the Translate panel open, tapping the message field could leave an empty dark area under the toolbar.
Now the keys or the open panel always show.

Test:
- In Telegram, open the Translate panel and tap the message field a few times.
- Run a few translations, leave the chat and open it again.

Watch for:
- An empty area where the keys or the panel should be.

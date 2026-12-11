title: Clipboard history panel with pin, delete and Clear
issue: 22
pr: 156
merged: 2026-12-10T17:47:07Z
events: clip_history_paste, tool_clipboard
---
A Clipboard tool shows recent copies as cards: tap to paste, pin to keep, delete, or Clear the rest.
Unpinned copies expire after 1 hour by default; password copies are never kept.

Test:
- Copy three texts, open the Clipboard tool and tap a card to paste it.
- Pin one, then tap Clear: only the pinned card stays.
- Copy a password from a password manager: it must not appear.

Watch for:
- A deleted card that comes back.
- Sensitive copies shown in the list.

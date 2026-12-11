title: The last copied text waits in the toolbar; one tap pastes it
issue: 23
pr: 93
events: clip_paste
tested: 2026-12-09
---
While nothing is typed, the toolbar shows the last copied text for an hour; one tap pastes it.
Copies from password managers show dots instead of the text.

Test:
- Copy a text in another app, open a chat and tap the chip in the toolbar.
- Copy a password from a password manager and check the chip shows dots.

Watch for:
- An old copy still offered after an hour.

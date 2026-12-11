title: Tools button with every tool, pinnable toolbar, no emoji button by default
issue: 24, 80
pr: 142
merged: 2026-12-10T09:19:49Z
---
The toolbar has a tools button (grid) that opens every tool as a tile; touch and hold a tile to pin it to the bar (up to 4).
A globe tool switches to the next language.

Test:
- Tap the grid and use a tool from the panel.
- Touch and hold a tile to pin it, then unpin it.
- Restart the phone and check the pinned tools stay.

Watch for:
- AI tools shown in password fields.

title: Tools hide behind the grid button; suggestions keep the grid
issue: 160
pr: 164
merged: 2026-12-10T19:06:31Z
---
The pinned tool icons now show only after the grid button is tapped.
While typing, the suggestion strip keeps the grid button at its right edge.

Test:
- With nothing typed, tap the grid: the pinned tools and More show; tap X to close.
- Type a word, tap the grid, use a tool: the suggestions come back.

Watch for:
- The tool row not closing after a tool is used.
- Suggestions missing after the grid was used.

title: Tools panel: every tool fits, more columns on wide screens
issue: 267
events: tool_settings, tool_incognito, tool_draw_me, tool_picture_art
---
The tools panel picks its columns from the screen's width and fits its rows above ABC, so the last row is no longer hidden.
Turned phones and tablets get 6 or 11 columns; in a short window or with a large font the tiles scroll.

Test:
- Open the tools (grid, then More) with the phone upright: 4 columns, all 3 rows whole above ABC.
- Turn the phone: 6 columns in 2 rows.
- With a large font, or in split screen, scroll the tiles: the last one can be reached and tapped.
- With the phone in Hebrew, the first tile is at the right.

Watch for:
- A tile cut off at the bottom that does not scroll into view.
- Labels broken in the middle of a word.

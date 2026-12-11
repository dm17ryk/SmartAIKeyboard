title: Draw me: a word becomes an emoji drawn as ASCII art
issue: 217
pr: 221
merged: 2026-12-11T06:47:12Z
events: draw_me, tool_draw_me
---
Type a word like "rose" and tap Draw me: the keyboard picks an emoji and draws it with characters.
Works for English, Russian and Hebrew requests, such as "нарисуй кота" or "צייר כלב".

Test:
- Type "draw me a cat", open the tools (grid button) and tap Draw me.
- Try a Russian and a Hebrew word, and a typed emoji.
- Change the mode and the width, then tap Insert: the request is replaced by the art.
- Type a made-up word and check the "No picture" message.

Watch for:
- The wrong emoji for a common word.
- A bright emoji (a sun) that comes out blank.
- Insert removing text that was not the request.

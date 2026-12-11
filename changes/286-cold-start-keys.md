title: The keys show on the first keyboard after the app starts
issue: 286
---
The first keyboard after the keyboard app started could show only its toolbar above an empty dark area.
The keys now always show, and debug mode logs why if the area is ever empty.

Test:
- Force stop Typegrain (Settings > Apps), then open a chat in Telegram and tap the message field.
- Repeat a few times, also with the entrance animation off and on.

Watch for:
- An empty dark area under the toolbar until a key or the tools button is touched.
- keys_empty or entrance_stall lines in a debug log.

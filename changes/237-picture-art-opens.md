title: Picture to art opens in apps that start their text field twice
issue: 237
pr: 240
merged: 2026-12-11T08:15:27Z
events: picture_art, tool_picture_art
---
In some apps the photo picker of Picture to art closed at once or never opened; it now opens every time.

Test:
- In Telegram, open the tools (grid button) and tap Picture to art: pick a photo and insert the art.
- Do the same in another chat app.

Watch for:
- The picker closing by itself, or the keyboard losing the field after the photo is picked.

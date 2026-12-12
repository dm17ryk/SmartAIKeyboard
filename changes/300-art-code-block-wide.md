title: Picture art and Draw me: code block on in Telegram, widths up to 256 columns
issue: 300
events: picture_art, draw_me
---
In Telegram the art goes in as a code block by default (still switchable per app). The width slider reaches 256 columns: every column up to 40, bigger steps above. The status line counts the characters and warns when the art is too long or its lines may wrap.

Test:
- In Telegram, open Picture to art: Code block is on and the width is 24. Insert and send: the art arrives as a code block.
- Insert the art as a code block, then tap the field's expand button and send from the expanded editor: the art arrives as a Code block whose lines stay whole.
- Slide the width: every column up to 40, then steps of 4, 8 and 16 up to 256.
- At a wide width in Telegram, read the status line: it says to send from the expanded editor, or that the art is over 4096 characters.
- Switch Code block off in Telegram, close and open the panel again: it stays off.
- In another chat app, Code block starts off; at a width over 60 the status line says the lines may wrap.

Watch for:
- A code block sent from Telegram's own field whose lines wrap (expected there; the expanded editor keeps them whole).
- The art sent as several messages, or the fences showing as text.
- A slow or stuck preview at 256 columns.

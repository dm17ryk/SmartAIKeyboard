title: ASCII-art banners: typed text drawn in big FIGlet letters
issue: 217
pr: 218
merged: 2026-12-11T01:11:15Z
---
The Translate To menu has six ASCII art encoders (Standard, Small, Big, Slant, Block, Shadow).
They draw the text in big letters made of characters, offline and at once.

Test:
- Type "hello world", open Translate and pick ASCII art: Standard in the To menu.
- Try each of the six fonts and tap Use.
- Try a Russian word: it is drawn in Latin letters.
- Try a long sentence: it wraps into several banners.

Watch for:
- Letters that overlap or look broken.
- Banners wider than a phone chat bubble.

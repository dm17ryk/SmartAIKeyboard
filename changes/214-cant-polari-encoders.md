title: Thieves' cant and Polari slangs; ASCII, Binary, Hex and Base64 encoders
issue: 214, 215
pr: 216
merged: 2026-12-11T00:35:35Z
---
Fix & style has two more English slangs, Thieves' cant and Polari.
The Translate To menu has four exact encoders: ASCII codes, Binary, Hex and Base64.

Test:
- Type a short English sentence, open Fix & style and pick Slangs > English > Thieves' cant, then Polari.
- Try one of them on Russian text: it should answer in English slang.
- In Translate, pick ASCII codes, Binary, Hex and Base64 in the To menu for "Hi!".

Watch for:
- Encoder output that does not match (for "Hi!" Base64 is SGkh).
- Rude or mocking slang answers.

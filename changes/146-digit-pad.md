title: Number, phone and date fields open a digit pad
issue: 146
pr: 152
merged: 2026-12-10T10:29:46Z
---
A field that asks for digits opens a digit pad: number, phone (with * # +) or date and time.
ABC goes to the letters and 123 comes back to the pad.

Test:
- Tap a phone number field in the dialer or contacts.
- Tap a number field (a PIN or an amount) and a date field.
- Tap ABC, then 123 to return.

Watch for:
- A text field that opens the digit pad.
- A keyboard that changes height on the pad.

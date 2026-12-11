title: Long-press popup grid chosen by sliding, accents and digit alternates
issue: 67
pr: 19
merged: 2026-12-08T14:43:07Z
---
Long press opens a grid of options chosen by sliding in any direction; Latin letters offer accents and digits offer superscripts and fractions.
Capitals no longer touch the corner hint.

Test:
- Long-press "e" and slide to pick an accented form, with Shift on and off.
- Long-press "5" and pick a fraction.

Watch for:
- The grid picking a different option than the one under the finger.

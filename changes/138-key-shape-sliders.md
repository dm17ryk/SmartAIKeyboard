title: Key shape sliders: corner rounding, 3D height and key width
issue: 138
pr: 143
merged: 2026-12-10T09:20:13Z
events: settings_keys
---
Keys & look has sliders for corner rounding, 3D height and key width, with a reset to the shape's own look.

Test:
- Open Settings > Keys & look and move the three sliders.
- Pick another shape: the sliders start from its values.
- Pick Typewriter keys: the two shape sliders hide with a note.

Watch for:
- Keys that overlap or leave taps unregistered at narrow width.

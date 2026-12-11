title: Reflections between keys and a color for the pressed key
issue: 48
pr: 170
merged: 2026-12-10T20:24:40Z
events: settings_lights
---
Lit keys (Enter, a lit Shift, RGB effects) cast a soft color onto the keys next to them.
A pressed key can light up in a chosen color, and Shift can stay lit.

Test:
- Open Settings > Lights > Reflections and pressed key and move the strength slider.
- Turn on Color the pressed key and try a swatch, the theme accent and the app color.
- Turn on Keep Shift lit and press Shift.

Watch for:
- Letters that become hard to read.
- Typing that feels slower with reflections on.

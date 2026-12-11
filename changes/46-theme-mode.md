title: Light, dark, system and AMOLED mode for the keyboard
issue: 46
pr: 230
merged: 2026-12-11T07:23:14Z
events: settings_themes
---
Settings > Themes has a Mode: System follows the phone's dark mode, Light and Dark pick a side, AMOLED uses pure black.
Paired themes (Paper and Graphite, Snow and Ink, ...) and Material You switch sides; other themes keep their colors.

Test:
- Choose Graphite, then switch Mode between Light, Dark and System: Graphite and Paper swap.
- With System, switch the phone's dark mode while the keyboard is open: the keys follow.
- AMOLED with a dark theme: black background, darker keys.

Watch for:
- Your look changing right after the update, before you touched Mode.
- Legends that are hard to read in AMOLED.

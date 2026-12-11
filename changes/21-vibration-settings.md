title: Vibration settings for the space bar, cursor and delete ticks
issue: 21
pr: 75
merged: 2026-12-09T00:29:00Z
events: settings_vibration
---
Settings has an own strength for the space bar, and switches for the tick while moving the cursor and while deleting.

Test:
- Open Settings > Sound & vibration, turn on the space bar's own strength and set it to 0%.
- Hold the space bar and slide with the cursor tick on, then off.
- Hold Delete with the delete tick on, then off.

Watch for:
- The space bar vibrating at 0%.

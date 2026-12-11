title: About: build info, What's new and a test guide that reminds what to try
issue: 223
events: settings_test_guide, settings_whats_new
---
About shows when and where the build was made (CI or a local PC), its commit, and when and from where it was installed.
What's new lists every change by day; the test guide shows what to try, untried first, and reminds after a day.

Test:
- Open Settings > About: check the build time, CI or local, commit, install time and source (adb, APK file, updater).
- Open What's new: changes are grouped by day, newest first; those from this update are marked New.
- Open the test guide, then use a listed tool (e.g. Draw me) in another app and come back: it moves to tried.
- Switch on Done for a change without events, leave and come back: it stays done.
- The About row on the home list shows how many changes are still to test.

Watch for:
- A feature used in a password or private field must not count as tried.
- Wrong dates on the changes (all on the same day would mean the build had no git history).

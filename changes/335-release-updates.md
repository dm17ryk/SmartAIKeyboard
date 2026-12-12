title: Release builds find new versions on GitHub, check them and install them
issue: 335
events: update_check, update_install
---
A release build looks for a newer version on this project's GitHub Releases once a day, with no account or token. A new one shows a notification and a card in Settings > About; one tap downloads it, checks its SHA-256 and installs it over the old one.

Test:
- On a release build, open Settings > About and tap Check for updates: it says Up to date, or shows the new version with its notes.
- With a newer release published, tap Download and install: Android installs it, and settings, dictionaries and models are still there after.
- On a release (not beta) build, turn on Beta versions and check again: a newer pre-release is offered too.
- With a beta offered, turn Beta versions off with the phone offline: the beta's card goes at once and cannot be installed.
- Tap Check for updates or Download and install and turn the phone while it runs: About still says Checking or Downloading, then shows the result.
- Leave the phone a day with the keyboard in use: a notification says when a new version is out, and opens About.

Watch for:
- An update offered that is not newer than the installed version, or a beta offered with Beta versions off on a release build.
- A download that fails its checksum: it must say so and install nothing.

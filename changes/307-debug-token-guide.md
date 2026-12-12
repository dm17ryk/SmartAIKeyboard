title: Debug page explains Debug mode, and a guide with pictures to make a GitHub token
issue: 307
events: settings_debug, settings_token_guide
---
The Debug page says what Debug mode records and never records, where the logs go, who reads them and how to stop.
A guide opened from it shows with pictures how to make a GitHub token for the debug repository only, and save it.
Uploads and updates keep working when the debug repository moves to another owner.

Test:
- Open Settings > Debug: read what Debug mode records and where it goes.
- Tap How to get a token and read the guide, in light and dark mode.
- Tap Open the token page: GitHub's new token form opens with the name, owner, expiry and Contents filled in.
- Save a token and tap Check for update: it says Up to date or Installing build.

Watch for:
- A picture cut off or hard to read, or a guide step that does not match GitHub's page.

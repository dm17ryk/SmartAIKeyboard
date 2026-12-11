title: Search the Translate language lists; download any language pack in Settings
issue: 198, 199
pr: 201
merged: 2026-12-10T22:06:49Z
events: translate_download
---
The Translate From and To menus have a search field that finds languages by their own or English name.
Settings > On-device AI > Translation language packs lists every language, with Download and Delete.

Test:
- In Translate, open the To menu, tap Search and type "catala" or "иврит".
- Open Settings > On-device AI > Translation language packs and download one pack.
- Turn on Download only on Wi-Fi and check the note on a pack.

Watch for:
- Typing in the search going into the app's field.
- A pack that never finishes downloading.

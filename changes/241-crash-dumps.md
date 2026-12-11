title: Crash reports: Report fills the form, and each crash carries a dump
issue: 241
pr: 242
merged: 2026-12-11T10:46:31Z
events: settings_help
---
Report on the crash card opens the GitHub form already filled in. The report also carries a dump: the last debug events, the app's own last log lines, and the stack of a native crash.
Nothing is kept from password or private fields or while incognito is on, and the dump never goes into the form link.

Test:
- After a crash, open Settings > Help & feedback and tap Report on the crash card: the form opens filled in.
- Check that the shared dump holds no text you typed.

Watch for:
- A crash card that does not appear after a crash, or a form that opens empty.

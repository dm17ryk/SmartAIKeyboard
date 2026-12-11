title: Crash reports without a GitHub account, through the crash relay
issue: 248
events: settings_help
---
In a build with the crash relay, Report on the crash card sends the crash to the developer after a one-time consent, and the card then shows "Reported as #N".
Send crash reports automatically (off by default) sends each new crash once at the next start. Open on GitHub stays; freezes still go through GitHub only.

Test:
- After a crash, open Settings > Help & feedback, tap Report on the crash card and read the consent dialog before you tap Send.
- Check that the card then shows "Reported as #N" (tap it to open the issue) or "Sent".
- Turn on Send crash reports automatically, make a test crash, start the keyboard again, and check that the card shows it as reported.

Watch for:
- A crash sent twice, or a card that keeps offering Report after a report went through.
- A build without the relay that shows any relay button or switch.

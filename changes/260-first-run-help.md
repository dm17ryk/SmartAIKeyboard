title: First run: "Help make Typegrain better", with pictures of how crash reports work
issue: 260
events: settings_help_us
---
On a fresh install, once the keyboard is turned on and chosen, Settings shows one step: why crash reports help, three pictures of how they work, what is sent and what never is, and how to send feedback on GitHub.
Turn it on opens the crash card and points out the "Send crash reports automatically" switch; it still asks before anything is sent. Help & feedback can open the step again.

Test:
- Install fresh (uninstall first), open Typegrain, turn the keyboard on and choose it: the step opens once by itself.
- Tap Turn it on: Help & feedback opens with the switch ringed and in view; tap the switch and check that the consent dialog comes first.
- Open the step again from Help & feedback; try it in dark mode, with the phone on its side, and with the phone's language set to Russian or Hebrew.
- With TalkBack on, check that each picture is described and that Turn it on moves the focus to the switch.

Watch for:
- The step opening again after an update, or for someone who already used the keyboard.
- A ring that pulses while animations are turned off in the system settings.
- A build without the crash relay that shows the crash part or Turn it on.

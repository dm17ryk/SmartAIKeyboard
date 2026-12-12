title: The clipboard chip keeps the copied text away from accessibility services
issue: 187
events: clip_paste
---
With TalkBack the clipboard chip says "Paste the newest copy" and the copy's length, never its text.
Other apps' accessibility services no longer read the copy from the chip; on Android 14 and later only accessibility tools see it.

Test:
- Copy some text, open the keyboard and check the chip still shows the start of the copy.
- Turn on TalkBack and touch the chip: it says "Paste the newest copy" with the number of characters, not the text.
- Double-tap the chip with TalkBack on: the copy is pasted.
- Copy a password from a password manager: TalkBack says "Paste the newest copy, hidden".

Watch for:
- A chip that TalkBack skips or cannot tap.

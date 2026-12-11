title: Incognito: nothing typed is learned, logged or kept while it is on
issue: 36
pr: 222
merged: 2026-12-11T07:32:32Z
events: tool_incognito
---
The Incognito tool (and a switch in Settings > Typing) stops learning, the clipboard history, recent emoji and per-app memory.
A field where incognito was on is never read whole or logged, even after it is switched off.

Test:
- Pin or open Incognito from the tools; its button lights up.
- Type a made-up word with incognito on: it is not suggested later.
- Copy text in incognito: it does not appear in the clipboard history after switching off.

Watch for:
- The button not showing whether incognito is on.
- Words typed in incognito turning up in suggestions.

title: Autocorrect puts hyphens back: ктото becomes кто-то
issue: 177
pr: 182
merged: 2026-12-10T17:17:34Z
events: dash_join
---
A word typed without its hyphen ("ктото", "изза", "НьюЙорк") becomes the hyphenated word.
Parts split by a space ("кто то") or joined by a dash are joined with a hyphen.

Test:
- Type "ктото", "изза" and "поруски", each followed by Space.
- Type "кто то" then Space.
- Type "wifi": "wi-fi" is offered but not forced.

Watch for:
- "так же" turned into "так-же".
- Hyphens added to normal words.

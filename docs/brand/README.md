# Typegrain brand kit

The name, logo and icons of the app. The launcher icon in `app/src/main/res` is built from the same mark.

The mark is a key cluster: two light keys stacked on the left, the space bar under them, and a big
Enter key with a step at the bottom (ISO shape) on the right. The Enter carries a big "Tg" on its
upper face and a small return arrow in its lower stem, drawn as paths, so no font is needed.

`tools/make_launcher_icon.py` draws the launcher SVGs, the mark and the app's adaptive-icon vectors
from one set of shapes; with `--png` it also renders the legacy launcher PNGs, the Play icon and the
avatar (it needs Pillow and Chrome or Edge). Change the icon there, not by hand. The app's foreground
draws the cluster scaled by 0.775 around the centre, so it stays inside the 66 dp safe zone of the
adaptive-icon masks; the SVGs here show it at full size.

| File | Use |
|---|---|
| `logos/typegrain-logo-light-surface.svg` | Logo with the word mark, for light backgrounds (still the earlier mark) |
| `logos/typegrain-logo-dark-surface.svg` | Logo with the word mark, for dark backgrounds (still the earlier mark) |
| `logos/typegrain-mark.svg` | The mark alone, for light backgrounds |
| `logos/launcher-square.svg`, `logos/launcher-round.svg` | Launcher icon shapes |
| `logos/typegrain-avatar-512.png` | Avatar for profiles and chats |
| `logos/google-play-icon-512.png` | Google Play store icon, 512 × 512 |
| `social/typegrain-social-preview.png` | Repository social preview, 1280 × 640 |
| `social/typegrain-social-preview.svg` | Source of the social preview |
| `ui-icons/*.svg` | Small icons for settings pages: autocorrect, backlight, dictionary, emoji, haptics, keycaps, language, themes |

**Colors**

- Background: a gradient from `#10191A` (top left) to `#0A1013` (bottom right)
- Keys: face `#F1F4EB`, side `#B4BCB3`
- Enter (Sky): face `#38BDF8`, side `#0369A1`, legend `#062033`
- Mark on light backgrounds: keys face `#2F3E41`, side `#172124`, with the same Sky Enter

The launcher icon has a monochrome layer, so Android 13 and later can tint it as a themed icon.
In that layer, "Tg" and the arrow are cut out of the Enter key.

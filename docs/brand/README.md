# Typegrain brand kit

The name, logo and icons of the app.

The mark is a key cluster: two light keys stacked on the left, the space bar under them, and a big
Enter key with a step at the bottom (ISO shape) on the right. The Enter carries "Tg" on its upper
face and a return arrow in its lower stem.

## The app icon

The colour app icon is Dmitry's raster artwork, not a vector drawing.

- `logos/typegrain-icon-master.png` is the 1254 × 1254 master of the Sky tone. Don't redraw it.
- `icons/` is Dmitry's finished icon set, exactly as delivered, in seven Enter tones: `sky`, `mint`,
  `ember`, `cobalt`, `sage`, `brick` and `material-you`. Each tone has `android/`, `ios/`, `macos/`
  and `windows/` folders; `icons/README.md` says how to use each one. The other tones are for the
  icon that follows the keyboard's Enter colour (#183, part 2) and for the iOS and desktop apps.
- The app uses Sky: `app/src/main/res` holds the files of `icons/sky/android/app/src/main/res`.
  The adaptive foreground (`drawable-nodpi/ic_launcher_art.png`) and the themed-icon mask
  (`drawable-nodpi/ic_launcher_mask.png`) in the app are scaled by 412/432 around the centre, so
  every pixel stays inside the 66 dp safe circle of the adaptive-icon masks (the delivered files
  reach 34.2 dp from the centre; the safe radius is 33 dp). The other files are unchanged.
- `logos/google-play-icon-512.png` is the Sky Play icon from the set.

## Vector companions

`tools/make_launcher_icon.py` draws flat vector versions of the cluster, with shapes and colours
measured from the master, and crops the avatar from the master. It never writes the app's icon
resources, the Play icon or the icon set.

| File | Use |
|---|---|
| `logos/typegrain-icon-master.png` | Raster master of the colour icon (Sky) |
| `icons/<tone>/` | Dmitry's icon set per tone: Android, iOS, macOS and Windows |
| `logos/google-play-icon-512.png` | Google Play store icon, 512 × 512 (Sky, from the set) |
| `logos/typegrain-avatar-512.png` | Avatar for profiles and chats, cropped from the master |
| `logos/launcher-square.svg`, `logos/launcher-round.svg` | Flat vector companions of the launcher icon |
| `logos/typegrain-mark.svg` | The flat mark alone, for light backgrounds |
| `logos/typegrain-logo-light-surface.svg` | Logo with the word mark, for light backgrounds (still the earlier mark) |
| `logos/typegrain-logo-dark-surface.svg` | Logo with the word mark, for dark backgrounds (still the earlier mark) |
| `social/typegrain-social-preview.png` | Repository social preview, 1280 × 640 |
| `social/typegrain-social-preview.svg` | Source of the social preview |
| `ui-icons/*.svg` | Small icons for settings pages: autocorrect, backlight, dictionary, emoji, haptics, keycaps, language, themes |

**Colours of the flat companions** (measured from the master)

- Background: a radial gradient from `#16242C` (centre) to `#0C151C` (corners); the app's adaptive
  background is `#132229`
- Keys: face `#E2E2D8`, side `#7D8681`
- Enter (Sky): face `#23CAFC`, side `#0163A3`, legend `#0D1920`
- Mark on light backgrounds: keys face `#2F3E41`, side `#172124`, with the same Sky Enter

The launcher icon has a monochrome layer (the mask), so Android 13 and later can tint it as a themed
icon. In that layer, "Tg" and the arrow are cut out of the Enter key.

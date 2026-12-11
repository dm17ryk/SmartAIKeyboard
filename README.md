<p align="center">
  <img src="docs/brand/social/typegrain-social-preview.png" width="100%" alt="Typegrain: autocorrect that learns on your phone">
</p>

# Typegrain
> An Android keyboard that corrects and learns on the phone.

[![CI](https://github.com/dm17ryk/SmartAIKeyboard/actions/workflows/ci.yml/badge.svg)](https://github.com/dm17ryk/SmartAIKeyboard/actions/workflows/ci.yml)
![Platform](https://img.shields.io/badge/platform-Android%207%2B-brightgreen)
![Offline](https://img.shields.io/badge/typing-100%25%20offline-success)
[![License](https://img.shields.io/badge/license-Apache%202.0-blue)](LICENSE)

<p align="center">
  <img src="docs/images/keyboard-2.png" width="30%" alt="English with suggestions, light Paper theme">
  <img src="docs/images/keyboard-3.png" width="30%" alt="Russian, a typo fixed to Привет, RGB theme">
  <img src="docs/images/keyboard-1.png" width="30%" alt="Hebrew, dark Graphite theme">
</p>

Typing, autocorrect and learning all run **on the phone**: no cloud service of ours and no account. What you type stays on the device unless you turn on the opt-in Debug mode for testers.
The app is free and open source ([Apache 2.0](LICENSE)), and it is headed for Google Play.

**[Wiki](https://github.com/dm17ryk/SmartAIKeyboard/wiki)** · **[Roadmap](https://github.com/dm17ryk/SmartAIKeyboard/milestones)** · **[Project board](https://github.com/users/dm17ryk/projects/6)** · **[Report a bug](https://github.com/dm17ryk/SmartAIKeyboard/issues/new/choose)** · **[Brand kit](docs/brand)**

## Features

**Typing**
- Autocorrect with four levels: Off, Gentle, Normal and Strong. English, Russian and Hebrew are the first languages; more are on the way.
- Corrections use the previous word as context. An accidental space inside a word is joined back.
- **Backspace** right after a correction restores what you typed, and the keyboard remembers that word.
- Suggestions above the keys. Swipe the space bar to change the language.
- Auto caps, double-space period, and hold-space-and-slide to move the cursor.
- Password, e-mail and URL fields are never corrected.

**Learning on the phone**
- Learns your words, your edits after a correction, and where on each key you tap.
- Saved words per language, with remove and **Forget everything learned**.
- Nothing is learned in password or incognito fields.
- An **Incognito** switch, in the tools panel or Settings > Typing: while it is on, nothing you type is learned or remembered in any field, and new copies stay out of the clipboard history.

**Translate**
- A Translate panel: From and To pickers with flags, a swap button, Detect for the text's language, and your recent pairs first. A search field finds a language by its own name, its English name or its code. It keeps the last pair.
- It translates the selection or the field's text. **Type** lets you type a new text on the keys without touching the field. **Copy** copies the answer; **Use** puts it in place of exactly the text it came from, and says so if that text has changed.
- Google ML Kit translates on the phone once its language pack (about 30 MB per language) is downloaded. Nothing is downloaded until you tap Download, and Wi-Fi only is on by default. Settings > On-device AI lists every language, to download or delete its pack.
- Languages ML Kit does not cover (Yiddish, Armenian, Latin and more), or any pair when you pick **AI**, use the optional on-device AI model.
- For fun, To also offers fan and constructed languages on the AI model, marked "for fun, may be inexact", and exact encoders that need no model and work offline: runes, Morse code, Braille, leet and upside-down text. The **Fix & style** panel picks the answer language and the style from two drop-down menus; its style menu adds playful styles and slangs (Феня, Одесский говор, Cockney, Israeli army slang and more), and picking a slang makes the answer come in that slang's language.

**Keys**
- Long-press grids with accents and symbols, the same layout in every language.
- An emoji panel with recent emoji, and a toolbar above the keys.
- One-handed mode: narrower keys at the left or right edge, from the tools panel or Settings.
- A clipboard history: copied texts as cards to paste with a tap, pin the ones to keep, and Clear the rest. Unpinned copies go after 15 minutes, 1 hour or 6 hours.
- An editing panel: arrows, Home and End, Select, Select all, Copy, Cut, Paste, Undo and Redo.
- Vibration you can tune, with an optional second tick on release, like a mechanical switch.

**Look**
- 73 themes in 13 collections, plus Material You.
- Realistic mechanical keycaps in 15 shapes (SA, DSA, XDA, MT3, OEM, KAT and more), keyboard cases and accent modifier keys.
- 13 backlight effects, from Breathing and Wave to Ripple and Fire.
- Settings split into pages; the look and feel pages keep the live keyboard pinned below.

<p align="center">
  <img src="docs/images/long-press.png" width="23%" alt="The long-press grid with accented letters">
  <img src="docs/images/themes.png" width="23%" alt="The themes page with the live keyboard">
  <img src="docs/images/keys-look.png" width="23%" alt="Key shapes on the Keys and look page">
  <img src="docs/images/settings.png" width="23%" alt="The settings home page">
</p>

## Install
1. Download the APK from [Releases](https://github.com/dm17ryk/SmartAIKeyboard/releases) or build it yourself (see below). The Google Play release is [planned](https://github.com/dm17ryk/SmartAIKeyboard/milestones).
2. Enable it in **Settings > System > Keyboard > On-screen keyboard > Manage keyboards**.
3. Pick **Typegrain** with the keyboard icon in the navigation bar.

More detail is on the wiki page [Install and enable](https://github.com/dm17ryk/SmartAIKeyboard/wiki/Install-and-enable).

## Privacy
There is no account, no analytics of our own and no ads. What the keyboard learns is kept in the app's private storage, and **Forget everything learned** erases it. The clipboard history is kept there too and is read only while the keyboard is on screen; copies marked as sensitive, such as passwords from a password manager, are never kept, and turning the history off erases it. Learned words, the clipboard history and debug data are also left out of Android's device backup and phone-to-phone transfer (backups made by builds before this change may still hold them until the next backup replaces them).

**Translation (Google ML Kit).** The Translate panel's Fast engine is Google ML Kit's on-device translation. **ML Kit does not start with the app: it starts only when you first open the Translate panel, or tap Download for a language pack in Settings**, so until then it sends nothing and downloads nothing. (After that, it also starts when Settings > On-device AI lists the language packs.) ML Kit's [Terms & Privacy](https://developers.google.com/ml-kit/terms) say that input text is processed on the device and that "ML Kit does not send that data and the resultant outputs to Google servers".
- Each language needs a pack of about 30 MB from Google. The app downloads one only when you tap **Download**, in the panel or in Settings > On-device AI, by default only on Wi-Fi. That Settings page lists every language with Download or Delete.
- Detect uses ML Kit's language identification, whose model is built into the app: nothing is downloaded for it.
- Once it runs, ML Kit "may contact Google servers from time to time in order to receive things like bug fixes, updated models and hardware accelerator compatibility information", and sends Google "metrics about the performance and utilization of the APIs" (same page).
- Google's [data disclosure page](https://developers.google.com/ml-kit/android-data-disclosure) lists what that covers for Translate and Language ID: the configured source and target languages and the identified languages; device information (manufacturer, model, OS version and build, ML hardware accelerators); and event types such as model downloads. Translate also uses Firebase remote config and Firebase installations for remote configuration diagnostics. Google says the data is encrypted in transit and not passed to third parties.
- Google's pages do not say whether these metrics can be turned off once ML Kit runs. To keep Translate from starting ML Kit at all, do not open the panel.

**Other network use.** The optional on-device AI model is downloaded from Hugging Face only when you tap Download in Settings > On-device AI; styles and translations on it run on the phone. The opt-in **Debug mode** for testers is off by default. With a tester's GitHub token saved, it uploads typing logs, including keys, where on each key it was touched and for how long, and field text. The check for dev builds runs whenever a token is saved, even with Debug mode off; delete the token to stop it.
See [Privacy](https://github.com/dm17ryk/SmartAIKeyboard/wiki/Privacy).

## Build

You need JDK 17 and the Android SDK (in `local.properties` or `ANDROID_HOME`):

```sh
./gradlew :app:testDebugUnitTest   # unit tests, including the autocorrection quality gates
./gradlew :app:assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
```

### CI

GitHub Actions ([`ci.yml`](.github/workflows/ci.yml)) runs the unit tests and builds the debug APK
for every pull request and every push to `master`. The APK and the test reports are attached to
each run as artifacts. Dependabot keeps the actions and Gradle dependencies up to date.

### Releases

Push a version tag to publish a signed APK on the
[Releases](https://github.com/dm17ryk/SmartAIKeyboard/releases) page ([`release.yml`](.github/workflows/release.yml)):

```sh
git tag v0.2.0 && git push origin v0.2.0      # v0.2.0-beta.1 makes a pre-release
```

The tag sets `versionName` (`0.2.0`) and `versionCode` (`major*10000 + minor*100 + patch`).
Release notes are generated from the merged pull requests.

Signing uses these repository secrets:

| Secret | Value |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | the release keystore (`.jks`), base64-encoded |
| `ANDROID_KEYSTORE_PASSWORD` | keystore password |
| `ANDROID_KEY_ALIAS` | key alias |
| `ANDROID_KEY_PASSWORD` | key password |

Keep a backup of the keystore outside GitHub: Android installs an update only if it is signed
with the same key.

## Contributing
Every change starts with an [issue](https://github.com/dm17ryk/SmartAIKeyboard/issues/new/choose) that has labels and a milestone. Pull requests say `Closes #N`, pass CI and a code review, and are squash-merged.
The details are on the wiki page [Building and contributing](https://github.com/dm17ryk/SmartAIKeyboard/wiki/Contributing).
Ideas from other keyboards are welcome, but their code, assets and texts are not: everything here is written from scratch.

[`docs/feature-inventory.md`](docs/feature-inventory.md) compares the features of popular keyboards with this one and feeds the roadmap.

## Legal
Drafts for the Google Play release, to be reviewed by a lawyer before release:
- [Privacy Policy](docs/legal/privacy-policy.md)
- [Terms of Use](docs/legal/terms-of-use.md)
- [Google Play Data safety answers](docs/legal/data-safety.md), built from the [data inventory](docs/legal/data-inventory.md) of every network call and every piece of stored data

## License
The code is licensed under the [Apache License 2.0](LICENSE).

- **Data and libraries in the app** keep their own licenses, which are listed in [`NOTICE`](NOTICE) and shown in **Settings > Open source**:
  - word lists: CC BY-SA 4.0;
  - word pairs from Tatoeba: CC BY 2.0 FR;
  - emoji data: Unicode License;
  - FIGlet fonts: BSD-3-Clause;
  - libraries: Apache License 2.0, MIT (llama.cpp) and Google's terms (ML Kit, Play services).

  The page is built from the `NOTICE` files in `app/src/main/assets` (one credit block per data set or
  library); a unit test fails when an asset file or a Gradle dependency has no credit.
- **The Typegrain name and logo** are not covered by the code license. A fork must use its own name and icon.

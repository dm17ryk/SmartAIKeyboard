# Typegrain data inventory

> **Draft, to be reviewed by a lawyer before release.**

This is the ground truth for the [privacy policy](privacy-policy.md), the [terms of use](terms-of-use.md) and the [Data safety answers](data-safety.md). Each of those texts may say only what this inventory shows the code doing. When the code changes, update this file first, then the texts.

- **Built from:** `origin/master` at `2137516` (2026-12-10), plus the feature branches that are planned for the Google Play release:

  | Branch | Head | Feature |
  |---|---|---|
  | `feat/clipboard-history` | `158040a` | Clipboard history (#22, #156) |
  | `feat/thermal-backoff` | `29be2ca` | The AI model pauses when the phone is hot |
  | `feat/translate-panel` | `2f39ca9` | Translate panel with Google ML Kit (#149, #165) |
  | `feat/fonts-backgrounds` | `3cff02c` | Key legend fonts from Google Fonts (#162, #166) |
  | `feat/backgrounds` | `e83a28d` | Keyboard backgrounds and the user's own photo (#173); it includes the fonts branch |
  | `feat/key-sounds` | `72385cf` | Key sounds made in code (#20) |
  | `feat/crash-reports` | `404ae66` | Crashes are kept on the phone and can be reported on GitHub (#171) |

- **Paths:** `…/` stands for `app/src/main/java/com/github/dm17ryk/smartaikeyboard/`. A reference without a branch name is on `master`. A reference such as `[translate] …/translate/MlKitStart.kt:16` is on that branch. Line numbers are the ones at the heads above.
- **Re-check before release.** Branches can change before they merge. Build the release, then check this table again against that build, including its merged manifest (libraries can add permissions).

## 1. Everything that uses the network

| # | What | When, and who starts it | Sent to | What is sent | Code |
|---|---|---|---|---|---|
| N1 | **AI model download** (Gemma 4 E4B, Q4_0 GGUF, 4.8 GB) | Only when the user taps **Download** in Settings > On-device AI. Android's DownloadManager runs it and shows a notification. | Hugging Face (`huggingface.co`, repository `unsloth/gemma-4-E4B-it-GGUF` at a fixed revision), over HTTPS | An ordinary file request. No text, no settings, no identifier of ours. Hugging Face sees what any web server sees: the IP address, the time and the system downloader's user agent. | `…/llm/LlmModel.kt:22-28` (URL, size, SHA-256, licence field); `…/llm/ModelStore.kt:48-53` (request); `…/settings/AiPage.kt:87-90` (on tap only); `…/settings/AiPage.kt:150` (on-screen note) |
| N2 | **Translation language packs** (Google ML Kit Translate), about 30 MB per language | Only when the user taps **Download** in the Translate panel. Wi-Fi only by default. | Google, through the ML Kit library | A request for the pack. The text being translated is **not** sent: ML Kit translates on the phone. | `[translate] …/translate/MlKitTranslator.kt:76-78` (download, Wi-Fi rule); `[translate] …/ime/TranslatePanelController.kt:120` (Wi-Fi only defaults to on) |
| N3 | **ML Kit's own diagnostics and usage metrics** | Starts the first time the user opens the Translate panel. ML Kit's automatic start at app launch is removed. After that first start, ML Kit can contact Google at any time while it runs, and it also starts when Settings > On-device AI lists the packs. | Google | According to Google's ML Kit data disclosure: device information (maker, model, OS version and build, ML accelerators), app information (package name, version), a per-installation identifier, performance metrics, API configuration, input and output sizes, event types, error codes, the configured source and target languages and the identified languages. Translate also uses Firebase installations and Firebase remote config. The text being translated or checked is **not** sent. Google says it uses HTTPS and does not pass the data to third parties. The app has no setting to turn these metrics off once ML Kit has started. | `[translate] app/src/main/AndroidManifest.xml:61` (start provider removed); `[translate] …/translate/MlKitStart.kt:16` (`MlKit.initialize` on first use); `[translate] gradle/libs.versions.toml:20-21` (translate 17.0.3, language-id 17.0.6); `[translate] …/settings/TranslatePacksSection.kt:48` (on-screen note) |
| N4 | **Language detection** (Detect button) | On the user's tap | Nothing extra: the model is inside the app. Once ML Kit is running, N3 applies. | Nothing about the text | `[translate] …/translate/LanguageDetector.kt:17` |
| N5 | **Key legend fonts** | Only when the user picks a font that is not on the phone yet | Google Play services' font provider fetches the font from Google Fonts. The app asks the provider on the phone and does not connect to the internet itself. | The font family and weight (for example `name=Rubik&weight=400`). No text and no identifier of ours. | `[backgrounds] …/settings/FontDownloads.kt:23` (provider), `:45` (download on pick), `:64` (`fetchFonts`); `[backgrounds] app/src/main/AndroidManifest.xml:14-15` (provider query) |
| N6 | **Crash report** | Only when the user taps Report on a crash card. The app opens the user's browser on a GitHub "new issue" page with the crash filled in, and the user posts it from their own GitHub account. The app itself sends nothing. | GitHub, through the user's browser, and only if the user submits the form | Crash kind, time, app version, phone maker, model and Android version, the process name, and the stack trace (exception class names and code frames only, never exception messages). The user sees all of it before posting. | `[crash-reports] …/feedback/CrashReport.kt:22`, `:149`; `[crash-reports] …/feedback/GithubLinks.kt:17`; `[crash-reports] …/settings/Links.kt:17` (`ACTION_VIEW` to the browser); `[crash-reports] …/feedback/CrashCatcher.kt:166` (device line) |
| N7 | **Debug mode: log upload** (for testers) | Off by default. It runs only with Debug mode switched on **and** a GitHub token saved in Settings > Debug. Then it runs every time the keyboard hides (at most every 2 minutes), or when the tester taps **Send logs**. | GitHub API, private repository `dm17ryk/SmartAIKeyboard-debug`, over HTTPS with the tester's own token | Typing logs: each key pressed, where on the key it was touched and for how long, corrections and the reasons for them, suggestions picked, emoji and phrase picks, the package name of the app being typed in, its field type, **the text of the field when the keyboard closes (up to 4,000 characters)**, slow-key and main-thread stall timings. The upload path holds the phone model and the date. On the crash-reports branch, kept crash reports go too. Nothing is logged in password or private fields. | `…/debug/DebugLog.kt:19-21` (off by default), `:85` (paused in private fields), `:105` (events); `…/debug/DebugSync.kt:27-29` (repository), `:37-50` (when), `:67-89` (upload), `:73` (phone model); `…/ime/LlmKeyboardService.kt:185`, `:392`, `:395`, `:406` (field text), `:582-586` (keys); `…/settings/DebugPage.kt:47-51` (on-screen note); `[crash-reports] …/debug/DebugSync.kt:75`, `:82` |
| N8 | **Debug mode: development build updates** | Whenever a GitHub token is saved, **even with Debug mode off**: when the keyboard hides (at most every 15 minutes), or on **Check for update**. It downloads a newer `dev-N` APK and installs it with PackageInstaller. After the first update, later ones install without asking. | GitHub API and GitHub's release storage, over HTTPS | The token and the request. No typing data. | `…/debug/DebugSync.kt:46-49`, `:107-132`, `:150-164`; `app/src/main/AndroidManifest.xml:9-11` (`REQUEST_INSTALL_PACKAGES`, `UPDATE_PACKAGES_WITHOUT_USER_ACTION`) |
| N9 | **Build time only, not in the app** | When the APK is built | GitHub release `native-llm-<version>` of this repository | The build downloads the model runtime libraries and checks their SHA-256. The installed app never makes this request. | `app/build.gradle.kts:84`, `:102` |

**Not found anywhere:** analytics or advertising SDKs, Firebase in our own code (ML Kit pulls in Firebase installations and remote config, see N3), account sign-in, a server of ours, location, contacts, microphone or camera use, OkHttp, WebView. The search covered `HttpURLConnection`, `openConnection`, `URL(`, `OkHttp`, `DownloadManager`, `FontRequest`/`FontsContract`, `ACTION_VIEW`, ML Kit, and every `uses-permission`, on master and on each branch above.

## 2. Everything stored on the phone

Each item lives in the app's private storage unless the table says otherwise. Android deletes all of it when the app is uninstalled. "Clear storage" in Android's app settings also deletes all of it.

| # | What | Where | In Android backup / phone-to-phone transfer? | How the user deletes it | Code |
|---|---|---|---|---|---|
| S1 | **Learned words** (the user dictionary, one word per line per language) | `files/userdict/<lang>.txt` | No | Settings > Dictionary & learning: remove one word, or **Forget everything learned** | `…/settings/UserWords.kt:11`, `:52`, `:65`; `…/ime/CorrectorRepository.kt:36`, `:178`; `…/settings/DictionaryPage.kt:85`; `app/src/main/res/xml/backup_rules.xml:10`, `data_extraction_rules.xml:11`, `:21` |
| S2 | **Personal typing model**: how often words and word pairs are used, the user's own typos and the fixes they accept, where the finger lands on each key, how bold autocorrect should be | `files/personal/<lang>.txt` | No | **Forget everything learned** | `…/engine/PersonalModel.kt:13-21`; `…/ime/CorrectorRepository.kt:38`; `…/settings/UserWords.kt:12`, `:65`; backup rules `:11` / `:12`, `:22` |
| S3 | **Learning rules**: nothing is learned in password fields, or in fields that ask for no learning (incognito). The AI model never gets text from such fields. | (behaviour) | - | Settings > Dictionary & learning can also turn learning off | `…/ime/LlmKeyboardService.kt:200-201`, `:302-307`, `:390-391` |
| S4 | **Language used in each app**: the app's package name and a language code, plus the last language used | Shared preferences `app_languages.xml` | No | Not in the app yet (uninstall or clear storage) | `…/ime/AppLanguages.kt:22-26`, `:36-39`, `:58`; `…/ime/LlmKeyboardService.kt:649`; backup rules `:17` / `:18`, `:28` |
| S5 | **Clipboard history**: copied texts, each with the time it was copied and a pin flag. **On by default.** Unpinned copies are deleted after 1 hour (the user can pick 15 min, 1 hour or 6 hours), and at most 30 unpinned copies are kept. Pinned copies stay until removed. Copies marked as sensitive (for example by a password manager), copies made while a password or private field is open, and copies over 20,000 characters are not kept. | `files/clipboard/history` | No | Delete or Clear in the Clipboard panel; turning **Keep a clipboard history** off erases everything, pinned items too | `[clipboard] …/ime/ClipStore.kt` (DIR `clipboard`); `[clipboard] …/ime/ClipHistory.kt:9`, `:25`; `[clipboard] …/ime/LlmKeyboardService.kt:295`, `:1072-1078`; `[clipboard] …/settings/TypingPrefs.kt:60` (on by default); `[clipboard] …/settings/TypingPages.kt:69`; `[clipboard] app/src/main/res/xml/data_extraction_rules.xml` (`clipboard` excluded) |
| S6 | **Last copied text, in memory only** (the toolbar clipboard chip) | Memory, not saved | - | - | `…/ime/ClipChip.kt`, `…/ime/LlmKeyboardService.kt:233-243` |
| S7 | **Settings**: theme, look, typing options, sounds, vibration, toolbar tools, the AI style and target language, the Translate language pair and recent pairs, and Wi-Fi only | Shared preferences (`keyboard_style`, `typing`, `toolbar`, `style_panel`, `translate_panel`, sound prefs) | **Yes**, through the user's own Android backup, if the user has backup turned on | Change them in Settings; clear storage | `…/ui/theme/StylePrefs.kt:7`; `…/settings/TypingPrefs.kt:68`; `…/ime/LlmKeyboardService.kt:1123`; `…/ime/StylePanelController.kt:287`; `[translate] …/ime/TranslatePanelController.kt:560-564` |
| S8 | **Recent emoji** | Shared preferences `emoji.xml` | **Yes** (as a setting) | Clear storage | `…/emoji/EmojiPrefs.kt:30` |
| S9 | **AI model file** (4.8 GB) and its download state | App-specific external storage `Android/data/<package>/files/models/` (internal storage if there is none); prefs `llm_models.xml` | No | Settings > On-device AI > Delete | `…/llm/ModelStore.kt:26`, `:68-72`, `:107-108`; backup rules `:14-16` |
| S10 | **Text sent to the AI model** (Styles and Translate with the AI engine) | Memory of the on-device model process (`:llm`) only; not saved | - | - | `AndroidManifest.xml:53-56`; `…/ime/LlmKeyboardService.kt:200-201` |
| S11 | **Translation packs** | ML Kit's own storage inside the app | Managed by ML Kit | Settings > On-device AI: Delete per language | `[translate] …/translate/MlKitTranslator.kt:104`; `[translate] …/settings/TranslatePacksSection.kt` |
| S12 | **Downloaded fonts** | `no_backup/fonts/<font>-<weight>.ttf` | No (`no_backup` is never backed up) | Clear storage | `[backgrounds] …/ui/theme/LegendTypefaces.kt:21`, `:29` |
| S13 | **The user's background photo**: a copy of a photo the user picks with Android's photo picker (no storage permission). It is scaled to at most 1600 px and re-saved as JPEG, which drops the photo's metadata, such as where it was taken. | `files/backdrop/` | No | **Remove photo** in the backgrounds gallery | `[backgrounds] …/settings/SettingsActivity.kt:57`; `[backgrounds] …/ui/theme/BackdropPhoto.kt:22`, `:25`, `:51`, `:76`; `[backgrounds] …/settings/BackdropGallery.kt:206`; `[backgrounds] app/src/main/res/xml/backup_rules.xml:19`, `data_extraction_rules.xml:20`, `:31` |
| S14 | **Crash reports**: the last 3 crashes, with the fields listed in N6. On Android 11+ the app also reads its own past exit reasons from Android. | `files/crashes/` | No | Dismiss or Report on the crash card; only 3 are kept | `[crash-reports] …/feedback/CrashStore.kt:73`, `:75`; `[crash-reports] …/feedback/CrashCatcher.kt:63`, `:111`; `[crash-reports] app/src/main/res/xml/backup_rules.xml:19` |
| S15 | **Debug logs** (Debug mode only) | `files/debug/pending/*.jsonl`, deleted after a successful upload | No | Switch Debug mode off; files are deleted once sent; clear storage | `…/debug/DebugLog.kt:76`, `:89`; `…/debug/DebugSync.kt:85`; backup rules `:12` |
| S16 | **Debug GitHub token** | Prefs `debug.xml`, encrypted with AES-GCM under a non-exportable Android Keystore key | No | Settings > Debug > Delete token | `…/debug/TokenStore.kt:36-44`, `:100`; `…/debug/DebugLog.kt:23-32`, `:49`; backup rules `:13` |
| S17 | **Downloaded development update** (Debug mode with a token only) | `cache/update.apk` | No (cache) | Overwritten by the next update; Android can clear the cache | `…/debug/DebugSync.kt:122` |

**Backup:** `android:allowBackup="true"` (`AndroidManifest.xml:14`). Both rule files (`app/src/main/res/xml/backup_rules.xml`, `data_extraction_rules.xml`) leave out everything learned from typing, the per-app languages, debug data, the model, and, on the branches, the clipboard history, the photo and the crash reports. Only settings and recent emoji are backed up, and only into the user's own Google account backup, if the user has turned backup on. We cannot read that backup.

## 3. Permissions

| Permission | Branches | Why | Code |
|---|---|---|---|
| `VIBRATE` | all | Key vibration | `AndroidManifest.xml:6` |
| `INTERNET` | all | N1-N3 and N7-N8 (and ML Kit) | `AndroidManifest.xml:8` |
| `REQUEST_INSTALL_PACKAGES` | all | N8 development updates only | `AndroidManifest.xml:9` |
| `UPDATE_PACKAGES_WITHOUT_USER_ACTION` | all | N8 development updates only | `AndroidManifest.xml:11` |
| `BIND_INPUT_METHOD` (held by the system, protects the keyboard service) | all | Required for every keyboard | `AndroidManifest.xml:36` |
| `<queries>` for `com.google.android.gms.fonts` | backgrounds, fonts-backgrounds | Find the Google Fonts provider (N5) | `[backgrounds] AndroidManifest.xml:14-15` |
| Optional vendor libraries `libcdsprpc.so`, `libOpenCL.so` | all | NPU/GPU for the AI model; the phone's own libraries, not shipped | `AndroidManifest.xml:60-61` |
| Merged-manifest additions from ML Kit / Play services | translate | Libraries may add permissions (for example `ACCESS_NETWORK_STATE`). **Check the merged manifest of the release build.** | - |

There is no permission for contacts, location, microphone, camera, storage or notifications. The photo comes through Android's photo picker, which needs no permission. DownloadManager shows its own notification.

## 4. Third parties and licences

| Component | Shipped how | Licence or terms | Where noted |
|---|---|---|---|
| Typegrain source code | APK | Apache License 2.0. The name and logo are not licensed. | `LICENSE`, `NOTICE:1-12` |
| Word lists (FrequencyWords, OpenSubtitles 2018) | APK assets | CC BY-SA 4.0; the changed lists are shared under it | `NOTICE:16-21`, `app/src/main/assets/dict/NOTICE.txt` |
| Word pairs (Tatoeba) | APK assets | CC BY 2.0 FR | `NOTICE:23-25` |
| Emoji data (Unicode) | APK assets | Unicode License v3 | `NOTICE:27-30` |
| llama.cpp / ggml (model runtime) | Native libraries in the APK, built with Qualcomm's public Hexagon SDK toolchain image | MIT | `NOTICE:32-34`; `native/llm/build.sh:5`, `:16` |
| AndroidX, Material Components | APK | Apache License 2.0 | `NOTICE:36-37` |
| **Gemma 4 E4B model** (GGUF conversion by Unsloth, on Hugging Face) | **Downloaded by the user** (N1), not in the APK | The app's catalog says "Apache 2.0" (`…/llm/LlmModel.kt:28`). **Confirm on the model card at the pinned revision before release.** **Not in NOTICE or About yet.** | `…/llm/LlmModel.kt:18-29` |
| Google ML Kit Translation and Language ID | APK (library; language-id model bundled) + packs downloaded by the user | ML Kit Terms of Service and the Google APIs Terms of Service; translation attribution, and the "may contain translations powered by Google" disclaimer shown in About | `[translate] NOTICE` (ML Kit block); `[translate] …/settings/DebugPage.kt` (About text); `[translate] …/translate/MlKitTranslator.kt:90` (attribution line) |
| Google Fonts (downloaded fonts) | Downloaded through Play services (N5) | SIL Open Font License 1.1 or Apache 2.0 per font, as listed in `LegendFont.kt` and in NOTICE | `[backgrounds] NOTICE` (fonts block) |
| Android system fonts (Roboto, Noto Serif, and so on) | On the phone, not shipped | Apache 2.0 / OFL 1.1 | `[backgrounds] NOTICE` |
| Google Fonts provider certificates | APK resource | Apache 2.0 (Android sample) | `[backgrounds] NOTICE` |
| Key sounds | Generated in code at run time | Apache 2.0 (our code); no recordings | `[key-sounds] NOTICE` |
| Qualcomm FastRPC / OpenCL vendor libraries | On the phone, not shipped | Vendor's | `AndroidManifest.xml:60-61` |

## 5. Findings to act on before release

1. **Debug mode ships in every build.** Release builds have the same Debug page as test builds (`…/settings/SettingsPage.kt:20`, `:49`, with no build-type check). With a token it sends keystrokes and field text off the phone (N7). If it stays in the Play build, the Data safety form must declare it and Play's prominent disclosure and consent rule applies. **Recommendation:** leave it out of the Play build (a build type or flavor).
2. **Self-update in the Play build.** `REQUEST_INSTALL_PACKAGES`, `UPDATE_PACKAGES_WITHOUT_USER_ACTION` and the dev-build installer (N8) are in every build. Google Play does not allow an app from Play to update itself outside Play, and `REQUEST_INSTALL_PACKAGES` is a restricted permission. **Recommendation:** leave the updater and both permissions out of the Play build. Confirm against the current Play policy.
3. **ML Kit metrics (N3)** are the only data that the Play build would send off the phone without a direct download tap: Google's own metrics, starting when the Translate panel first opens. They must be declared in Data safety, and an in-app notice before ML Kit's first start is recommended (see [data-safety.md](data-safety.md#prominent-disclosure)).
4. **The README's Privacy section on master is out of date.** It says Debug mode is the only network use, but master already downloads the AI model (N1). The translate branch rewrites that paragraph, so it is not edited here.
5. **The Gemma model licence is not in NOTICE or About,** and the "Apache 2.0" label in the catalog needs checking against the model card.
6. **Clipboard history is on by default.** It stays on the phone, but users may not expect a keyboard to keep their copies. A first-use note or off by default is worth considering.
7. **Per-app languages (S4) have no delete button.** Only uninstalling or clearing storage removes them. A "Forget" action would make the privacy policy simpler.
8. **The NPU libraries** are built with Qualcomm's Hexagon SDK. Check whether they link any SDK runtime code whose licence needs a notice.

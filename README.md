# Smart AI Keyboard
> Multilingual, on‑device, LLM‑powered keyboard: type faster, smarter, privately.

[![CI](https://github.com/dm17ryk/SmartAIKeyboard/actions/workflows/ci.yml/badge.svg)](https://github.com/dm17ryk/SmartAIKeyboard/actions/workflows/ci.yml)
![Platform](https://img.shields.io/badge/platform-Android-brightgreen)
![Languages](https://img.shields.io/badge/languages-ALL-blueviolet)
![On‑device AI](https://img.shields.io/badge/on‑device-AI%20%2F%20NPU-important)
![License](https://img.shields.io/badge/license-See%20LICENSE-informational)

Smart AI Keyboard is a next‑generation mobile keyboard that combines a modern UX with advanced language models. It supports **all languages**, delivers **autocomplete & autocorrection** using an **LLM**, **learns your personal lexicon** for tailored predictions, **translates** what you type into **any language**, runs **fully offline on your phone’s NPU**, and offers **voice typing in any language**.

---

## ✨ Key Features

- **🌍 Universal language support**
  - Type in *any* language. Mixed‑language typing and code‑switching are first‑class citizens.
  - Smart layout, punctuation, and spacing rules adapt to your current language automatically.

- **🤖 LLM‑grade autocomplete & autocorrection**
  - Next‑token and whole‑phrase suggestions from a state‑of‑the‑art language model.
  - Context‑aware autocorrect that understands intent (not just spelling).

- **🧠 Personal lexicon learning**
  - Learns names, slang, and domain‑specific terms you actually use.
  - On‑device adaptation improves suggestions and correction over time.
  - Transparent controls to reset or export your learned vocabulary.

- **🔁 Type‑to‑Translate (any ⇄ any)**
  - Instantly translate your text as you type, to or from any language.
  - Per‑app and per‑conversation toggles (e.g., always translate to English in Slack).

- **📴 Private by default & fully offline**
  - Runs on‑device using your phone’s **NPU/NNAPI** (Android) for low latency and battery efficiency.
  - No keystrokes leave your device unless you explicitly opt into cloud services.

- **🗣️ Voice typing in any language**
  - Accurate multilingual speech‑to‑text with punctuation and emoji by voice (e.g., “smiling face” → 🙂).
  - Works online or offline (model‑dependent).

---

## 🧩 How It Works

- **Architecture**
  - **Frontend:** Custom keyboard view, input connection, gesture & long‑press actions, multilingual layouts.
  - **Inference Engine:** On‑device LLM runtime accelerated by **NPU** (Android: NNAPI; GPU/CPU fallback).
  - **Personalization Layer:** Local user lexicon + lightweight adapters for per‑user & per‑app tuning.
  - **Services:** Translation, speech‑to‑text, and smart punctuation modules (on‑device when available).

- **Privacy Model**
  - Keystrokes, learned vocabulary, and personalization weights stay on device.
  - Optional cloud extras (if enabled by you) are sandboxed and anonymized.
  - One‑tap controls: **Reset Learning**, **Export/Import Lexicon**, **Opt‑in/Out** of any network use.

---

## 🚀 Quick Start

1. **Install (Debug build)**
   - Build and install the app (see [Build](#-build) below).
   - Go to **Settings → System → Languages & input → On‑screen keyboard** and enable **Smart AI Keyboard**.
   - Set it as your default input method.

2. **Pick your languages**
   - Open the keyboard → **Settings** → **Languages**.
   - Add preferred languages and (optionally) enable **Auto‑detect**.

3. **Try LLM autocomplete**
   - Start typing—suggestions appear above the keyboard.
   - Swipe on suggestions to cycle, long‑press to pin or dismiss.

4. **Turn on Type‑to‑Translate**
   - Keyboard **Settings → Translation** → choose target language or “auto”.

5. **Enable offline mode**
   - Keyboard **Settings → AI & Privacy → Offline Mode**.
   - Download on‑device packs if prompted (LLM / ASR / translation).

---

## 📱 Platform & Requirements

- **Android**
  - Android 10+ recommended.
  - NPU acceleration via **NNAPI** when supported by device; otherwise falls back to GPU/CPU.
  - Microphone permission required for voice typing.

- **iOS (TBD)**
  - Planned. Timeline and details will be shared in the roadmap.

---

## 🛠️ Build

> Android (recommended)

1. Open the project in **Android Studio** (latest stable).
2. Ensure **NDK** / **CMake** components are installed if native runtimes are used.
3. Select a device with NNAPI support (optional but recommended).
4. **Run ▶** to install the debug build.

From the command line (JDK 17, Android SDK in `local.properties` or `ANDROID_HOME`):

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

Environment notes:
- Enable **ML acceleration** in developer options if your device supports it.
- Large‑language‑model assets may be downloaded/converted on first run (one‑time).

---

## ⚙️ Settings Overview

- **Languages**
  - Add/remove languages, set priority, toggle auto‑detect, per‑language punctuation rules.

- **Autocomplete & Autocorrect**
  - Suggestion count, aggressive vs. conservative correction, emoji & GIF toggles.

- **Personalization**
  - View/clear learned words, export/import lexicon, per‑app adaptation.

- **Translation**
  - Type‑to‑Translate target, auto‑mode, “show original when tapped”.

- **Voice Typing**
  - Wake phrase (optional), auto‑punctuation, profanity filter, offline packs.

- **AI & Privacy**
  - Offline‑only mode, network access toggles, telemetry (off by default), model pack management.

---

## 📦 Models & On‑Device Packs

- **Core LLM** — phrase prediction, autocomplete, autocorrection.
- **Tokenizer & Language IDs** — fast language detection and tokenization.
- **Speech‑to‑Text (ASR)** — offline multilingual voice typing.
- **Translation** — on‑device NMT when available; otherwise optional cloud fallback.

> You can mix on‑device packs with optional cloud features. Offline mode forces on‑device only.

---

## 🧪 Tips & Power‑User Features

- **Swipe Space** to quickly switch languages when auto‑detect is off.
- **Long‑press punctuation** for alternate symbols (e.g., `.` → `! , ? …`).
- **Per‑app profiles**: tune aggressiveness and translation preferences per app.
- **Clipboard smart actions**: quick translate / rephrase / expand.

---

## 🗺️ Roadmap

- iOS preview (custom keyboard extension).
- Enhanced on‑device translation quality for low‑resource languages.
- Handwriting input.
- Federated learning (opt‑in) for global quality improvements without raw data sharing.

---

## 🤝 Contributing

We welcome issues and PRs! Please:
1. Open an issue describing the change or feature.
2. Keep diffs minimal and focused.
3. Follow the existing code style and commit conventions.
4. For large features, propose design docs first.

---

## 📄 License

See **LICENSE** file in the repository root.

---

## 🛡️ Security & Responsible AI

- No keystroke logging. No third‑party analytics by default.
- Model outputs may be imperfect; always review suggestions.
- Report security issues via a private issue or the security contact listed in **SECURITY.md** (if available).

---

## ❓ FAQ

**Does it really support “all languages”?**  
Our architecture is multilingual and designed to scale. Coverage depends on installed packs; we aim for broad support, including mixed‑language typing.

**Can I use it fully offline?**  
Yes. Enable **Offline Mode** and install on‑device packs (LLM, ASR, translation).

**Will it learn sensitive information?**  
Personalization happens on‑device. You can review and clear learned words anytime.

**How do I switch languages fast?**  
Swipe on the space bar, or set **Auto‑detect** in **Settings → Languages**.

---

## 📷 Screenshots (placeholders)

> Replace with your actual images or GIFs.

| Typing | Translate | Voice | Settings |
|---|---|---|---|
| ![Typing](docs/images/typing.png) | ![Translate](docs/images/translate.png) | ![Voice](docs/images/voice.png) | ![Settings](docs/images/settings.png) |

---

**Smart AI Keyboard** — type with the power of on‑device AI, in any language, anywhere.

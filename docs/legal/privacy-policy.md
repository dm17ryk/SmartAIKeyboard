# Typegrain Privacy Policy

> **Draft, to be reviewed by a lawyer before release.**
> Text in `[square brackets]` is a decision still open for the developer. Each statement here is backed by the code; see the [data inventory](data-inventory.md).

**Version 0.1 (draft) · 10 December 2026**

## Typegrain in one paragraph

Typegrain is a keyboard for Android. It is made for typing in any language; English, Russian and Hebrew are the first languages with full dictionaries, and more are coming. It corrects, suggests and learns on your phone. It is free and open source: anyone can read the code at <https://github.com/dm17ryk/SmartAIKeyboard>.

This policy covers the Typegrain app as published on Google Play by `[developer name exactly as shown on the Google Play listing]` ("we").

## The short version

- **What you type stays on your phone.** The keyboard does not send your typing, your words or your messages to us or to anyone else.
- We have **no server**, **no accounts**, **no ads** and **no analytics of our own**. We never sell data. We have no data to sell.
- What the keyboard learns from your typing is saved only on your phone, is left out of backups, and can be erased with one button.
- The app goes online only to **download things you ask for**: the AI model, translation packs and fonts. One library, Google ML Kit, also sends Google technical usage data once you start using Translate. Details are below.

A keyboard sees everything you type, including passwords and private messages. You are right to ask what it does with them. This policy answers that.

## What happens to what you type

- Autocorrect, suggestions and learning run on your phone. The text goes nowhere.
- In **password fields** and in fields that ask for privacy (for example a browser's incognito mode), the keyboard does not learn and does not store anything. The AI features are switched off there.
- The **on-device AI** (styles and AI translation) runs on your phone. Text you give it stays in the phone's memory while it works and is not saved.
- **Translate with Google ML Kit** also translates on your phone. Google says ML Kit does not send the text or the translation to Google.

## What is kept on your phone

All of this is kept in the app's private storage on your phone. Other apps cannot read it. We cannot read it either. Uninstalling the app deletes all of it, and so does **Clear storage** in Android's settings for the app.

| What | Why | How to delete it |
|---|---|---|
| **Words you use and your own typos**, how you tap the keys, and how strong autocorrect should be for you | Better corrections and suggestions | Settings > Dictionary & learning: remove a word, or **Forget everything learned**. You can also turn learning off there. |
| **The language you last used in each app** (the app's name and a language code) | So the keyboard opens in the right language | Uninstall the app or clear its storage. |
| **Clipboard history**: texts you copy, with the time | So you can paste them again from the Clipboard tool | Unpinned copies are deleted automatically after 1 hour (you can choose 15 minutes or 6 hours). Pinned copies stay until you remove them. Delete or Clear in the Clipboard panel. Turning **Keep a clipboard history** off erases everything. Copies marked as sensitive (for example by a password manager), copies made while a password field is open, and very long copies are never kept. |
| **Your background photo**, if you choose one | Your keyboard background | **Remove photo** in the backgrounds gallery. The app keeps a smaller copy without the photo's details, such as where it was taken. It never sees your other photos. |
| **Crash reports**: what went wrong in the app's code, the app version, and your phone's maker, model and Android version. Never what you typed. | So you can report a crash if you want to | Dismiss it on the crash card. Only the last 3 are kept. |
| **Downloaded files**: the AI model, translation packs, fonts | So these features work offline | Settings > On-device AI: delete the model and each translation pack. |
| **Settings** and recent emoji | Your choices | Change them in Settings. |

**Backups.** If you turned on Android backup to your Google account, Android may back up your Typegrain **settings and recent emoji** there. Your learned words, per-app languages, clipboard history, photo, crash reports and downloads are **never** included. Google stores that backup for you, and we cannot see it.

## When the app uses the internet

The keyboard works without the internet. It goes online only in the cases below.

### 1. Downloading the on-device AI model (only when you tap Download)

- **What:** the Gemma 4 E4B language model, about 4.8 GB.
- **From whom:** Hugging Face (`huggingface.co`), a public site that hosts AI models.
- **What is sent:** an ordinary download request. Like any website, Hugging Face can see your IP address and the time. Nothing about you or your typing is sent.
- **When:** only when you tap **Download** in Settings > On-device AI. Android shows the download in a notification.

### 2. Google ML Kit for Translate

- **Language packs (only when you tap Download).** Each translation language needs a pack of about 30 MB from Google. The app downloads one only when you tap **Download** in the Translate panel. By default it waits for Wi-Fi.
- **Technical data that ML Kit sends to Google.** ML Kit is a Google library inside the app. It starts the first time you open the Translate panel, not before. From then on, Google's ML Kit can send Google technical usage data, for example:
  - device information: maker, model, Android version, and the chip used for machine learning;
  - app information: the app's name and version;
  - an identifier for this installation of the app, which is not meant to identify you or your phone;
  - performance and error data, such as how long a translation took or which error occurred;
  - the languages you translate between and the languages it detected.
- **What is not sent:** the text you translate and the translation. Google says that ML Kit processes them on the device.
- **Who decides how this data is used:** Google. Google says it uses the data to measure, debug, maintain and improve ML Kit and to detect misuse, that it sends the data over an encrypted connection, and that it does not pass it to third parties. See [ML Kit Terms & Privacy](https://developers.google.com/ml-kit/terms) and [ML Kit data disclosure](https://developers.google.com/ml-kit/android-data-disclosure). Google's own [Privacy Policy](https://policies.google.com/privacy) applies to it.
- **How to avoid it:** do not open the Translate panel. Once ML Kit has started, the app has no switch to stop these metrics, other than uninstalling the app or clearing its storage.

### 3. Fonts for the keys (only when you pick one)

When you pick a key font that is not on your phone yet, the app asks **Google Play services** on your phone for it. Google Play services downloads the font from Google Fonts. Only the font's name and weight are asked for. The app keeps a copy so the keyboard works offline. Google's [Privacy Policy](https://policies.google.com/privacy) covers Google Play services.

### 4. Reporting a crash (only when you choose to)

If the app crashed, Settings can show a crash card with the report. The app itself never sends it. If you tap **Report**, the app opens your web browser on the project's GitHub page with a new issue already filled in. Two things happen at two different moments:

- **Opening the page sends the report to GitHub.** The report text is part of the web address that your browser loads, so GitHub receives it as soon as the page opens, even if you then close the page without posting.
- **Posting makes it public.** Only when you submit the issue from your own GitHub account does the report appear on the project's public issue list.

The report holds what went wrong in the app's code, the app version, and your phone's maker, model and Android version. It never holds what you typed. GitHub's [Privacy Statement](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement) covers what GitHub receives.

### 5. Links

Links to help pages, the source code and these documents open in your browser. The app sends nothing with them.

### 6. Debug mode (for testers)

`[DECISION: The recommended route is to leave Debug mode and development updates out of the Google Play build. If they are left out, replace this section with: "The Google Play version has no Debug mode." If they stay, keep the text below, add an in-app consent screen, and change the Data safety answers.]`

Debug mode is for people who test new versions with the developer. It is **off** by default. It has two separate parts:

- **Recording on the phone starts as soon as Debug mode is switched on,** with or without a token. From then on the keyboard writes a log in the app's private storage. The log holds the keys you press, where you touched each key and for how long, what it corrected and why, the name of the app you type in, and **the text of the field when the keyboard closes**. It records nothing in password or private fields.
- **Uploading needs a personal GitHub access token as well.** Once a token is saved and Debug mode is on, the app sends the logs to the developer's private GitHub repository, including logs that were recorded before the token was added. A log file is deleted from the phone after it has been uploaded.

With a token saved, the app also checks that repository for new test versions and installs them, even when Debug mode is off.

- **To stop recording:** turn Debug mode off.
- **To stop uploads and updates:** delete the token.
- **To delete logs that are on the phone and were not uploaded:** turning Debug mode off does **not** delete them. Clear the app's storage in Android's settings, or uninstall the app.

## What we do not do

- We do not collect what you type, and we do not send it anywhere.
- We do not have user accounts.
- We do not show ads, and we do not use advertising or analytics services of our own.
- We do not sell, rent or trade any data.
- We do not use your data to train AI models. The model learns nothing from you. Only the keyboard's own small model of your words learns, and it stays on your phone.
- We do not ask for access to your contacts, location, microphone, camera or files.

## Permissions

| Permission | What it is for |
|---|---|
| Vibration | Key vibration |
| Internet | The downloads and the ML Kit traffic described above `[and Debug mode, if it stays in the Play build]` |
| `[Install packages / update without asking]` | `[Development updates in Debug mode only. Recommended: remove from the Google Play build.]` |

The background photo comes through Android's photo picker, which gives the app only the one photo you pick, without a storage permission.

## Security

- Everything the keyboard keeps is stored in the app's private storage, which other apps cannot read.
- All downloads and connections use encrypted HTTPS.
- The AI model is checked against a fixed fingerprint (SHA-256) before it is used, so a changed file is rejected.
- `[If Debug mode stays:]` The tester's GitHub token is encrypted with a key kept in the phone's secure keystore.
- The code is open, so anyone can check these statements.

## Children

Typegrain is a general keyboard. It is not made for children, and we do not knowingly collect any data from anyone, children included. The keyboard sends nothing about what is typed, so this does not change when a child uses it. The ML Kit technical data in section 2 is the same for every user.

## Your choices and rights

We hold no personal data about you on any server of ours, so there is nothing for us to look up, export or delete. Everything the app keeps is on your phone and under your control, as described above. For data that Google handles (ML Kit, Google Play services, Android backup) or that GitHub handles (a crash report you posted), use their privacy tools. A public GitHub issue you posted can be edited or deleted from your GitHub account. Depending on where you live, the law may give you rights over your personal data, such as access, correction or deletion. If you have a question about them, contact us.

## Changes to this policy

When the app changes how it handles data, we update this policy first, change the version and date at the top, and describe the change in the app's release notes. All past versions stay visible in the history of this file on GitHub. If a change means that more data leaves your phone, the app will tell you in the app before the change takes effect.

## Contact

Questions about this policy or about privacy in Typegrain: open an issue at <https://github.com/dm17ryk/SmartAIKeyboard/issues>. GitHub issues are public, so please do not post private information there.

`[DECISION: a private contact channel for matters that should not be public, for example GitHub private reporting or the contact address shown on the Google Play listing.]`

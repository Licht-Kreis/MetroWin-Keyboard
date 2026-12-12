<h1 align="center">Zwielicht Keyboard</h1>

<p align="center">
  <b>The Windows Phone keyboard, on Android, with a sound for every kind of key, suggestions almost everywhere and a split layout for tablets and foldables.</b><br>
  Flat Metro keys, big light type, swipe typing, translation, GIFs, clipboard history, voice typing.<br>
  Free software. No ads, no analytics, no trackers: what you type stays on your phone.
</p>

<p align="center">
  <a href="LICENSE"><img alt="License: GPL-3.0-or-later" src="https://img.shields.io/badge/license-GPL--3.0--or--later-1ba1e2"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-1ba1e2">
  <img alt="Languages: 18" src="https://img.shields.io/badge/layouts-18-1ba1e2">
</p>

<p align="center"><b>English</b></p>

> **This is a fork.** It is based on [MetroWin Keyboard](https://github.com/developerkenshi-coder/MetroWin-Keyboard) by developerkenshi-coder, whose work this project builds on and whose design it keeps. Zwielicht Keyboard has its own Android application ID (`com.zwielicht.keyboard`) while retaining the original Kotlin namespace (`com.metrowin.keyboard`) to avoid a package-wide source move. It can therefore be installed alongside the original; settings and app data remain separate. Use *Backup* to carry your settings across. It is not affiliated with or endorsed by the original project. See [What is different](#what-is-different) for exactly what was added and changed.

<p align="center"><img src="docs/screenshots/looks.png" width="92%" alt="Classic, Modern Glass and Modern Droid"></p>

<p align="center">
  <img src="docs/screenshots/home.png" width="24%" alt="The home page with the calibration tile">
  <img src="docs/screenshots/typing.png" width="24%" alt="The keyboard">
  <img src="docs/screenshots/calibration.png" width="24%" alt="Calibration result">
  <img src="docs/screenshots/settings.png" width="24%" alt="Settings">
</p>

## What is different

Compared with the original MetroWin Keyboard (version 26.2S). The full list is in [CHANGELOG.md](CHANGELOG.md).

**Added**

- **Japanese** (*Settings → Languages and dictionaries → 日本語*): a QWERTY keyboard where you type rōmaji and it becomes kana as you go (*konnichiha* is こんにちは, *kitte* is きって, a doubled consonant is a small っ, *nn* is ん), with 、 and 。 beside the space bar and ー on the bottom row. The bar offers the hiragana, about 250 common words in kanji, and the katakana; space writes the first one with no space after it, and enter writes the kana without a new line. This is **not a full kana-to-kanji conversion** (that needs a real dictionary): a word is offered in kanji only when it is in the small bundled list.
- **A new look for dictation.** The microphone takes the far left of the bar while you dictate, next to "Listening…" with three softly pulsing dots, and a flat Metro waveform in the middle moves with what the phone hears. The clipboard button on the right is no longer covered. Pressing **space or backspace stops dictation** (a setting: any key, or none, are the other choices), and what was heard stays in the field.
- **A microphone that is always there** (*Settings → Voice typing → Microphone on the bar*): at the far left of the bar, as on Windows Phone 10.
- **A strip of suggestions** (*Settings → Suggestions and learning → More suggestions*): up to twelve, on a strip that slides sideways, as on Windows 10 Mobile. Three are in view and the word the keyboard is going to use is in bold in the middle (*teh* → **the**, with *teh* and *tech* either side); the others lie either side of the three, the likeliest nearest, and the strip goes where your finger takes it or throws it, without pages. The bold word has a notch: the strip hangs back a little as it passes, catches it if it is slow, and gives a strong tick of vibration; the other words give a light one as they pass the middle. Japanese conversions and emoji are the same strip in order from the left. The microphone, the three dots and the quick button do not move. Small dots under the words show where you are on the strip.
- **Turnstile animation** (*Settings → Appearance*, off by default): the keys swing in like a Windows Phone turnstile when the keyboard appears, when you switch to symbols and when you come back from the emoji; the suggestions fade in the first time. It is short, and not played when the system's animations are off.
- **Page turns in the settings** (*Settings → Appearance → Animations in the settings*, on by default): every screen of the settings turns in and out like a Windows Phone page, with the title in step, when it opens and when you go back; the settings turn in when the app starts. Back returns to the section you were on (Start, Settings or About), at the place where you left it.
- **A quick button you can remove**: choose *None* in *Settings → Typing → Quick button* and the suggestions get the room (the clipboard stays in the toolbox).
- **A sound for each kind of key** (*Settings → Sound and vibration → Your own sounds, key by key*): letters and symbols, the space bar, backspace, enter, and shift / ?123 / emoji / language can each have an audio file of your own. A group without a file plays the "one sound for every key" file if you chose one, and the built-in click otherwise, so you can replace the space bar alone. *Remove my sounds* goes back to the built-in click. The files are part of the backup.
- **Split keyboard** (*Settings → Size and layout → Split keyboard*): two halves with a gap between them, for typing with both thumbs on a big screen. *Automatic* splits on tablets and unfolded foldables (a screen of 600 dp or more on its smaller side, so a phone turned sideways stays whole) and looks again when you fold or unfold; *Always* and *Off* are there too, and the gap is adjustable. The space bar becomes half under each thumb, shift, backspace and enter still reach the outer edges, and the number pad is never split. The preview in the settings shows it.
- **Suggestions fade** (*Settings → Suggestions and learning → Fade suggestions in and out*): a word that appears, goes or is replaced on the bar fades in and out over a fraction of a second. A word that is only getting longer as you type changes at once, so the bar does not blur while you write. It can be switched off, and it does nothing when the system's animations are off.
- **Tutorial pages** for the new features, and the voice page brought up to date.

**Changed**

- **Updates come from this fork.** The update check (and the *Settings → Updates* screen) now looks at [Licht-Kreis/Zwielicht-Keyboard](https://github.com/Licht-Kreis/Zwielicht-Keyboard), not the original project.
- **The "Other projects" screen is now "On GitHub"**: the author's profile ([Reisbyfe](https://github.com/Reisbyfe)) and the [Licht Kreis](https://github.com/Licht-Kreis) organization.
- **Suggestions show almost everywhere.** Before, the bar worked only in plain text fields and went blank wherever an app asked for "no suggestions", as some apps do in their search, chat and login fields. Now the words show in every field where words are typed, never in password fields. That request is about corrections, which stay off in those fields; *Always show suggestions* (on by default) can be turned off to respect it fully. E-mail and web address fields get completion only: no correction and no learning, and nothing is guessed before the first letter. Number and phone pads and fields that take raw keys show nothing, as before.
- **The bar is steadier.** A second language that is still loading no longer holds up the words of the language you are typing in, and a failure in the engine shows what you typed instead of leaving the bar stale or empty.
- **One sound for every key** now clears the sounds chosen key by key, so what you pick last is what you hear.

**Planned**

- A Japanese **kana keyboard** (flick or 12-key) beside the QWERTY one, and fuller kana-to-kanji conversion with a real dictionary.

The typing engine, smart correction, calibration, clipboard, translation, GIFs, emoji, voice typing, backup, the other 17 layouts and the three looks build on the original project. The launcher theme import and live theme synchronization have been removed; a small compatibility exception still disables suggestions, automatic capitals and personal learning in MetroWin Launcher search fields.

## Install

You can check the releases tab on this repository or build it from source (below), then open the APK on your phone (allow your browser or file manager to install unknown apps).

1. Open **Zwielicht Keyboard**. A guided set-up turns the keyboard on and selects it, noticing by itself when each step is done.
2. A tutorial is in the app and inside the keyboard (the three dots, then **?**).
3. The keyboard looks for new versions of **this fork** every 12 hours (*Settings → Updates*, can be switched off). It has a separate application ID from the original, so both apps can be installed together; their settings and app data are separate.

**Publishing a release that the keyboard will find:** stable tags use the upstream calendar format: `vYY.MS` for the first stable release in a month, or `vYY.M.NS` for the second and later releases in that month (for example, `v26.12S`, then `v26.12.2S`). Run `./gradlew -q printReleaseVersion` to print the version to use; Gradle derives it and the monotonically increasing Android `versionCode` from existing tags, so no version number needs to be edited by hand. Tag the release commit with the printed value (prefixed by `v`). On that tagged commit, rebuilding retains the same version. The release workflow uploads `Zwielicht-Keyboard-<version>.apk` and `SHA256SUMS`. The in-app updater prefers the exact Zwielicht filename, still recognises older Zwielicht and MetroWin APK names, and never offers debug, unsigned or test builds. It picks the highest version among releases rather than relying on GitHub's `latest` flag, verifies the downloaded file against GitHub's SHA-256 digest (and `SHA256SUMS` when present), and offers an update only when it is newer than the installed version. Android also requires the same signing key.

Android 8.0 (API 26) or newer.

## Features

**Typing**
- Swipe typing, hold a key for accents, digits and symbols (hold time in ms, 200 by default), double space for a full stop, automatic capitals, and the **precision pointing stick** of Windows 10 Mobile (*Settings → Typing → Precision pointing stick*, on by default): a small dot where Shift, Z, ?123 and the next key meet (or, if you choose, on the right, by backspace and enter). Put your thumb on it and a pad opens; pull in any direction to move the cursor left, right, up or down, slowly for one letter at a time, faster the farther you pull, with a vibration that grows with the pull. The dot is in the accent colour or one of its own. While it is on, the space bar no longer moves the cursor (it does where the stick is not, as on the number pad).
- **Two languages at once**: correction and prediction work in every active language together (up to four), so you can mix Italian and English without switching. It follows the words you just wrote, the one before and, when you type in the middle of a text, the one after; each word is learned by the language it belongs to.
- **Symbols like Gboard**: three pages (numbers and common signs; maths, currencies and marks; quotes, fractions and the rest), with the currency of your language where the dollar is (€, £, zł, Kč, kr, lei, ₺, ₽, ₴, ₪). Hold the symbols key to open the emoji instead, and the emoji key can be removed to lengthen the space bar.
- A colour preview of the key you press, as on Windows Phone.
- Correction that **Backspace undoes** and learns from (smart: it weighs where your finger landed, the words around it and what you undid before; it offers a missing space), accent fixing, completion, next-word and phrase prediction, offensive words blocked (plus your own list).
- Suggestions on the bar almost everywhere, except in password fields; learns from you, **on the phone only**, never in password fields; exportable and erasable.

**Tools**, one tap from the bar. **SpaceTask**: hold the space bar and the tools rise out of it with an animation; slide to one without lifting the finger and let go. (With SpaceTask off, the three dots open the toolbox.) A **quick button** goes straight to the clipboard (or any tool you choose, or none), with a dot when something new was copied. The microphone can have a place of its own at the far left. With more than one language in use, a row of them comes out above the globe of the SpaceTask menu: slide up to the one you want and let go (let go on the globe itself for the next one, as before).
- **The space bar tells you things** (*Settings → Typing*). It names the languages the suggestions come from, beside the language of the keys (*English / Español*), when several are mixed (*Languages on the space bar*, on). And, if you turn it on (*Speed and counts on the space bar*, off), it writes in small letters your typing speed in words per minute and the words and letters you have typed in the field you are in now: on a split keyboard the counts are on the left half and the speed on the right half. Nothing is counted in password fields or in incognito.
- **Clipboard** history with a limit you choose, pinned items and **pictures**.
- **Translate** the field, or what you just copied (handy for messages you received), between 40 languages. Google by default; Google Cloud, DeepL, LibreTranslate or MyMemory can be chosen.
- **GIF** from a source you choose: GIPHY, Tenor, Klipy or Imgur (your own free key; a button opens the page to get it), a folder on the phone, or any JSON service you describe, with a content level from G to R.
- **Emoji** and **classic emoticons** (`:-)`, kaomoji), with skin tones.
- **Voice typing** with a "Listening…" bar and waveform, also continuous transcription, optionally on-device only; space or backspace stops it.

**Calibration**: no other keyboard does this. Type a few sentences and the keyboard learns where *your* fingers land (the offset, the curve of your thumb, how far your taps spread), corrects your touches without moving the keys, makes them taller or the gaps smaller if you still miss, and puts each fix to work between one sentence and the next so you see it improve. Accented letters are part of the test. Nothing is kept until you apply it.

**Smart correction**: a small model that runs on the phone fixes typos from where your finger landed, how likely each slip is on the keyboard, how common the word is, the word before it and the corrections you undid. Two equally likely fixes are shown, not applied. A missing space is offered.

**Backup**: one file with everything the app keeps (settings, learned words, dictionaries, clipboard); restore it on another phone or after reinstalling with another signature.

**Languages**: 18 layouts included (English, Italiano, Español, Français, Deutsch, Português, Nederlands, Polski, Türkçe, Русский, Українська, Ελληνικά, Čeština, Svenska, Română, العربية, עברית, 日本語). Any other layout is a small text file ([docs/LAYOUTS.md](docs/LAYOUTS.md)); any dictionary can be imported (word lists, frequency lists, Hunspell `.dic`). Only small starter word lists are bundled (en, it, es, fr, de, pt), so import a full dictionary for the best predictions.

**Looks**: *Classic* (flat Windows Phone), *Modern Glass*, *Modern Droid* (Material You colours on Android 12+), dark / light / system, 20 Windows Phone colours or your own, pure black, a photo behind the keys (its colour becomes the accent), and, optionally, a keyboard that follows the colour of the app under it.

**Size**: a live preview, key height (portrait and landscape), keyboard width with left / centre / right position, key spacing, number row on or off, a **split keyboard** for tablets and foldables, and an automatic calibration that learns from a few typed sentences where your fingers land.

**Feedback**: a Windows Phone style click (synthesised, nothing of Microsoft's inside), Android's sound, or your own files, **one for every key or a different one for letters, space, backspace, enter and the other keys**; vibration with adjustable strength.

## Privacy and permissions

No analytics, ads or trackers. The full list is in [PRIVACY.md](PRIVACY.md).

| Permission | Why |
| --- | --- |
| `RECORD_AUDIO` | Voice typing only; asked when you tap the microphone |
| `INTERNET` | Only for GIFs and translation, from the service you chose, when you ask; and the update check, which asks this fork's repository on GitHub every 12 hours (can be switched off) |
| `REQUEST_INSTALL_PACKAGES` | Only to open the installer on a new version you chose to download in *Settings → Updates* |
| `RECEIVE_BOOT_COMPLETED` | Keeps the 12-hour update check after a restart |
| `VIBRATE` | Key vibration |

Backups and device transfer are disabled for the app's data. The colour service is off until you turn it on in the accessibility settings, reads no text and sends nothing.

## Build from source

JDK 17 or newer and the Android SDK (platform 35).

```sh
git clone <the address of this repository>
cd <the cloned folder>
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # engine, keyboard and tutorial tests on the JVM
./gradlew assembleRelease        # needs keystore.properties (see app/build.gradle.kts); -PsignWithDebugKey=true for a test build
```

## License and credits

GNU General Public License v3.0 or later ([LICENSE](LICENSE)). The original MetroWin Keyboard is by developerkenshi-coder, who also makes [MetroWin Launcher](https://github.com/developerkenshi-coder/MetroWinLauncher); this fork keeps its licence and its history. Fonts are Open Sans (SIL Open Font License 1.1); see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

This is an independent project. It is not affiliated with or endorsed by Microsoft or Google; Windows Phone is a trademark of Microsoft Corporation.

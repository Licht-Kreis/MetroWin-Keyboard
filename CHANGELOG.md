# Changelog

## 26.12.06-lc.1

- **Japanese:** a QWERTY layout (日本語) where rōmaji becomes kana as you type, with 、 and 。 beside the space bar and ー on the bottom row. The bar offers the hiragana, about 250 common words in kanji and the katakana; space writes the first one without a space after it, enter writes the kana without a new line, backspace takes back the last syllable. Not a full kana-to-kanji conversion: kanji only for the words of the small bundled list. Swipe typing and automatic capitals are off on this layout. *Settings → Languages and dictionaries*.
- **Dictation looks different:** the microphone takes the far left of the bar while you dictate, with "Listening…" (three softly pulsing dots) and a flat Metro waveform of what the phone hears; the quick button on the right is no longer covered. Space or backspace stops dictation (a setting: any key, or none); what was heard stays in the field. *Settings → Voice typing*.
- **A microphone that is always on the bar:** an option to keep it at the far left, as on Windows Phone 10. *Settings → Voice typing → Microphone on the bar*.
- **More than three suggestions:** up to ten; three in view, the rest in pages that the finger slides in sideways while the microphone, the three dots and the quick button stay put; small dots under the words show there are more. The engine now offers up to nine words for a typed word (it was six). *Settings → Suggestions and learning → More suggestions*.
- **Turnstile animation (off by default):** the keys swing in like a Windows Phone turnstile when the keyboard appears, when you switch to symbols and when you come back from the emoji or another panel; the suggestions fade in the first time. Short, and skipped when the system's animations are off. *Settings → Appearance → Turnstile animation*.
- **The quick button can be removed:** *None* in *Settings → Typing → Quick button*; the suggestions get its room and the clipboard stays in the toolbox.
- **Updates from this fork:** the update check now asks `Licht-Kreis/MetroWin-Keyboard`.
- **"On GitHub" replaces "Other projects":** the author's profile and the Licht Kreis organization.
- **Tutorial pages** for the sound per key, the split keyboard, Japanese, more suggestions and the turnstile; the voice page is brought up to date.

## 26.12.05-lc.1

- **A sound for each kind of key:** besides one sound for every key, letters, the space bar, backspace, enter, and shift / ?123 / emoji / language can each have a file of their own. A group without a file uses the one-for-all file, then the built-in click, so one key can be replaced and the rest left alone. Included in the backup. *Settings → Sound and vibration → Your own sounds, key by key*.
- **Suggestions almost everywhere:** words now show in any field where words are typed, including those where an app asks for "no suggestions" (that request is about corrections, which stay off there; a switch brings the old behaviour back) and e-mail and web address fields (completion only: never corrected or learned). Never in password fields. A language that is still loading no longer holds up the words of the one being typed, and a failure in the engine no longer leaves the bar stale.
- **Suggestions fade:** a word that appears, goes or is replaced fades in and out; a word that is only getting longer as you type changes at once. *Settings → Suggestions → Fade suggestions in and out*.
- **Split keyboard:** two halves with a gap for typing with both thumbs. Automatic on tablets and unfolded foldables (a screen of 600 dp or more on its smaller side), or always, or never; the gap is adjustable. *Settings → Size and layout → Split keyboard*.

## 26.2S

- **Two languages at once:** the keyboard corrects and predicts in every active language together (up to four), so Italian and English can be mixed without switching. It reads the words just written to know which language the text is in (the newest words count most, one foreign word changes little), keeps the word before and, when you type in the middle of a text, the word after; a word that any of the languages knows is never corrected; each word is learned by the language it belongs to. *Settings → Suggestions → All active languages together*.
- **SpaceTask:** hold the space bar and a row of places rises out of it with an animation: emoji, GIFs, translation, clipboard, voice typing, language, help, settings. Slide to one without lifting the finger and let go. It replaces the three dots of the bar. *Settings → Typing → SpaceTask*.
- **Emoji key:** it can be removed, and the space bar takes its room (*Settings → Size and layout*). Holding the symbols key (?123) opens the emoji instead (*Settings → Typing*).
- **Symbols:** the pages follow Gboard (numbers and common signs; maths, currencies and marks), with a third page for what is left (quotes, fractions, rare currencies). The currency of the language is where the dollar is: € for Italian, German, French, Spanish, Portuguese, Dutch and Greek, £ for British English, zł, Kč, kr, lei, ₺, ₽, ₴ and ₪ for their languages; the quotation marks of the language come first on the third page.

## 26.1.2S

- **Landscape:** with the three-button navigation the bottom row of keys is no longer covered by the strip where the system draws its keyboard buttons. The calibration is usable on its side: the title makes room, so the sentence stays above the keyboard.
- **Panels:** the word suggestions no longer stay above an open GIF, clipboard or translation panel.
- **Toolbox:** it no longer repeats the tool that the quick button already offers.
- **Pictures:** the three looks (Classic, Modern Glass, Modern Droid) are shown as whole portrait screens in the README and in *About → Other projects*.

## 26.1S

- **Updates:** *Settings → Updates* looks for a new version every 12 hours (switch it off, or press *Check now*) and only in this keyboard's own releases on GitHub; nothing about you is sent. When one is found a blue tile appears at the top of *Start*; the screen shows the changelog since your version and downloads and installs it. The file is checked against the release's `SHA256SUMS`, and Android refuses it unless it is signed with the same key as the installed app.
- **Windows Phone home:** the settings open on a pivot, like MetroWin Launcher: large light titles side by side (*start*, *settings*, *about*), the next one peeking in at the edge, pages that slide with the finger. Entries tilt under the finger.
- **Other projects:** *About → Other projects* lists the same author's apps with a description and screenshots, open source (this keyboard, MetroWin Launcher) and not (SpesaTracker).
- **Backup and restore:** *Settings → Backup and restore* saves everything the app keeps (settings, learned words, imported dictionaries and layouts, clipboard, picture, custom sound) in one zip file and puts it back, on this phone or another, or after reinstalling the app with another signature. A file is checked before anything is replaced.
- **Automatic calibration:** type a few sentences and the keyboard learns where your fingers land. It corrects your touches without moving the keys (an offset that follows where on the screen you tap, including the arc of your thumb) and, if you still miss, makes the keys taller or the gaps smaller. The fixes go in between one sentence and the next, so the keyboard improves while you type the test; accented letters are asked for too (hold the key, pick the accent). Sentences for all 17 layouts. A blue tile at the top of *Start* opens it; *Settings → Size and layout → Automatic calibration*.
- **Smart correction:** a typo is fixed with a small model that runs on the phone, not just by spelling distance. It weighs where your finger landed (a tap between two keys makes both likely, and the spread of your taps comes from the calibration), how likely each slip is on the keyboard map (next key, accent, doubled letter, swapped letters), how common the word is, the word before it and which corrections you undid (an undone correction is not made again). Two fixes that are equally likely are shown, not applied. A missing space is offered ("thankyou" → "thank you"). *Settings → Suggestions → Smart correction*.
- **Smaller app:** the release is shrunk and optimised (about a third smaller).
- **Fixes:** on Android 8.x the globe key and the language switch no longer call a method that only exists from Android 9; the pivot titles tell TalkBack they are tabs and which one is selected.
- **Version name** now follows MetroWin Launcher (year, month, stable): `26.1S`.

## 0.3.0

- **Corrections that work:** full word lists for Italian, English, Spanish, French and German (about 40,000 words each) are built in, so a mistyped word now gets a correction. "perche" becomes "perché", "dont" becomes "don't", "cose" also offers "cos'è". The lists are rebuilt with `tools/build_dictionaries.py`. *Settings → Languages* has a new entry listing where to find more dictionaries to import.
- **Next-word prediction** is useful from the first day: common word pairs of each language are built in (`tools/build_bigrams.py`) and the keyboard also learns three-word habits. Everything stays on the phone.
- **Long press:** the first choice is now the accented letter (hold `a`, let go: `à`); the plain letter follows it in the bar. This reverses the 0.2.0 behaviour.
- **Suggestions are never cut with "…":** a long word gets more room and, if needed, smaller type.
- **Clipboard:** an item deleted with the X (or cleared) no longer comes back when the keyboard is opened again.
- **Emoji:** the panel is as tall as the keyboard and all categories are one list that scrolls. A magnifier searches emoji by name (*it, en, es, fr, de*, built from emojibase).
- **Smart emoji search:** type `:dog` and the emoji appear in the suggestion bar, where they slide sideways. On by default; *Settings → Suggestions*.
- **Voice:** what is heard is written in the text field as you speak instead of in the bar. Pauses of up to about four seconds no longer end the dictation, and "keep listening" is on by default.


## 0.2.2

- **GIF:** Klipy and Imgur join GIPHY and Tenor. Picking a service shows a button that opens the page where its free key is obtained.
- **GIF content level:** choose from G to R (*Settings → GIF*); it is passed to each service in its own terms. Imgur has only a "mature" flag, shown at R.
- **Size and layout:** a live preview of the keyboard at the top, which changes as you move the sliders, and a button to try the real keyboard.

## 0.2.1

- **Translation:** with DeepL, *Settings → Translation* shows how many characters are used and left in your plan (only DeepL offers this).
- **The globe key can be hidden** (*Settings → Size and layout*) to widen the space bar. With several languages on, hold the space bar to change language.

## 0.2.0

- **Fix:** the bottom row of keys was hidden behind the navigation bar (or the launcher's own navigation bar) on Android 15. The keyboard now keeps clear of it, with an "extra space at the bottom" setting as a safety net.
- **Fix:** holding a key for a little too long typed the accent instead of the letter. The long-press bar now starts on the letter itself.
- **Fix:** the word being typed could be cut in two by a late cursor update from the app.
- **New look:** big light Open Sans type, a Windows Phone style app bar (three dots, quick button), a coloured preview of the key you press, flat Metro settings screens with a big lower-case title.
- **Quick button** on the bar, straight to the clipboard (or any tool you choose), with a dot when something new was copied.
- **Translate** the text of the field, or what you just copied, from one language to another. Google by default; Google Cloud, DeepL, LibreTranslate and MyMemory can be chosen instead.
- **Tutorial** in the app and inside the keyboard (the "?" in the toolbox), and a **guided set-up** on first start that notices by itself when each step is done.
- The number row is off by default (digits are on a long press of the top row, or on "?123"); it can be turned on in the settings.
- Release builds are no longer debuggable.

## 0.1.0

First version: 17 layouts, importable dictionaries and layouts, swipe typing, correction with undo, next-word and phrase prediction, offensive-word blocking, local-only learning, emoji and classic emoticons, clipboard history with pictures, GIF from a source you choose, voice typing, Classic / Modern Glass / Modern Droid, picture background, optional colour-follows-app, MetroWin Launcher integration.

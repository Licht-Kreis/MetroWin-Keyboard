# Changelog

## Unreleased

- **Release versions:** stable releases now follow the upstream calendar format (`YY.MS`, then `YY.M.2S`, `YY.M.3S`, and so on). The version and Android versionCode are generated automatically from release tags. Release APKs are named `Zwielicht-Keyboard-<version>.apk`.
- **Zwielicht Keyboard:** the app and repository are rebranded. The Android application ID is `com.zwielicht.keyboard`; the existing Kotlin namespace `com.metrowin.keyboard` and source paths are intentionally retained to avoid a package-wide migration.
- **Updates:** the in-app updater now checks `Licht-Kreis/Zwielicht-Keyboard` and prefers `Zwielicht-Keyboard` release assets, while still recognising older MetroWin-named APKs from releases published before the rename.
- **Backups:** newly created files use the Zwielicht name. The existing backup format identifier is retained so backups from earlier builds remain restorable.
- **MetroWin Launcher theme integration removed:** the theme-import screen, live-sync receiver, launcher-sync preference and integration documentation are gone. The separate compatibility rule that disables suggestions, automatic capitals and personal learning in the launcher's search field remains.

## 26.12.09-lc.1

- **The settings turn like Windows Phone pages:** opening any screen turns the old one away and swings the new one in (the turnstile: 250 ms out, 350 ms in, around a hinge a little left of the page), with the big title in step; going back does the same the other way round. The settings also swing in when the app starts, and so do the tour, the guide and the test screens. Off with *Settings → Appearance → Animations in the settings*, and wherever the system's animations are off.
- **Back goes to where you were:** from a screen back to the home page, it is on the section you left (Start, Settings or About), scrolled to where you were, not on Start; the same after a turn of the phone. A second tap on a row while the screen is still turning no longer opens it twice.
- **Japanese:** the long-vowel mark ー is the first key after shift, as on the Windows Phone keyboard, not beside backspace.
- **Precision pointing stick** (*Settings → Typing*, on by default): a dot where Shift, Z, ?123 and the next key meet (the layout decides which keys: on the Japanese one, shift and ー). A thumb on it opens a pad with a knob and four arrows that brighten as you pull; pull any way to move the cursor left, right, up or down: slowly, one letter at a time, for a small pull, up to 36 letters (11 lines) a second for a full one. A vibration grows with the pull in any direction, and comes faster. The pad blooms when it is taken and the knob springs back when it is let go. On the left or the right; in the accent colour or its own. A touch on the dot is the stick's, not the keys' around it. In a field of one line a pull up goes to the start of the text, a pull down to the end (the arrows could take the focus to another field). While the stick is on, the space bar no longer moves the cursor, except on pages that have no stick (the number pad).
- **A strip of suggestions:** up to twelve (it was ten). Instead of pages of three, a strip that slides as the finger takes it and goes on when thrown: the bold word, the one space takes, is in the middle, its neighbours either side, and the others beyond them, the likeliest nearest. The bold word has a notch: the strip hangs back as it passes and catches it if it is slow, with a strong tick of vibration; the other words give a light tick as they pass the middle; everywhere else it stays where it stops. Japanese conversions (the first is the bold one, at the left) and emoji are the same strip from the left, without the notch. A touch that stops a strip that is still moving only stops it; it does not choose the word under the finger. New words bring it back to its rest without a tick.
- **A language of your choice:** with more than one language in use, holding the space bar and sliding to the globe brings out a row with each language above it; slide up to one and let go to go to exactly that one (letting go on the globe itself still goes to the next one).

## 26.12.07-lc.1

- **Based on upstream 26.3S:** this fork now includes the whole of upstream's 26.3S release (editing panel, redesigned clipboard and translation, profiles and per-app settings, live calibration, smarter predictions, smoother typing, current Unicode emoji and the rest of the 26.3S list below) together with everything of this fork.
- **One split keyboard, this fork's:** 26.3S has a split keyboard of its own (a fixed gap, only in landscape). The fork's is kept: adjustable gap, automatic on tablets and unfolded foldables in any orientation, the space bar in two halves, no split on number and phone pads. The 26.3S switch is not used. The live calibration treats a change of split or gap as a different keyboard geometry.
- **Sound and vibration together:** the sound for each group of keys (this fork) now falls back, for Enter and for shift / ?123 / emoji / language, to the distinct built-in clicks of 26.3S instead of the plain key click. The different vibration for each kind of key and the cached vibration effects of 26.3S are in too.
- **The bar has both:** the pages of more than three suggestions, the microphone, the fade and the turnstile of this fork, together with the undo-correction button, one-time codes, names after an `@`, replacements for a written word, live translation, hold-to-add/forget and the fold-away handle of 26.3S. Words that the undo or emoji slot displaces go to the pages instead of being lost.
- **Dictation:** the dictation look of this fork is kept. With more than one language active it also names the language heard (`Listening · IT ⟲`), and a tap on it changes the dictation language, as in 26.3S.
- **Quick button:** *None* (this fork) and *Edit* (26.3S) are both offered.
- **Suggestions almost everywhere** also respects the per-app "no suggestions" setting of 26.3S.
- **Backup:** the partial backup of 26.3S also covers the Japanese dictionaries and the sound chosen for each group of keys.
- **Settings:** the settings search also finds the Japanese screen; the settings preview follows the chosen key arrangement.

## 26.12.06-lc.1

- **Japanese:** a QWERTY layout (日本語) where rōmaji becomes kana as you type, with 、 and 。 beside the space bar and ー on the bottom row. The bar offers the hiragana, about 250 common words in kanji and the katakana; space writes the first one without a space after it, enter writes the kana without a new line, backspace takes back the last syllable. Not a full kana-to-kanji conversion: kanji only for the words of the small bundled list. Swipe typing and automatic capitals are off on this layout. *Settings → Languages and dictionaries*.
- **Dictation looks different:** the microphone takes the far left of the bar while you dictate, with "Listening…" (three softly pulsing dots) and a flat Metro waveform of what the phone hears; the quick button on the right is no longer covered. Space or backspace stops dictation (a setting: any key, or none); what was heard stays in the field. *Settings → Voice typing*.
- **A microphone that is always on the bar:** an option to keep it at the far left, as on Windows Phone 10. *Settings → Voice typing → Microphone on the bar*.
- **More than three suggestions:** up to ten; three in view, the rest in pages that the finger slides in sideways while the microphone, the three dots and the quick button stay put; small dots under the words show there are more. The engine now offers up to nine words for a typed word (it was six). *Settings → Suggestions and learning → More suggestions*.
- **Turnstile animation (off by default):** the keys swing in like a Windows Phone turnstile when the keyboard appears, when you switch to symbols and when you come back from the emoji or another panel; the suggestions fade in the first time. Short, and skipped when the system's animations are off. *Settings → Appearance → Turnstile animation*.
- **The quick button can be removed:** *None* in *Settings → Typing → Quick button*; the suggestions get its room and the clipboard stays in the toolbox.
- **Updates from this fork:** the update check now asks `Licht-Kreis/Zwielicht-Keyboard`.
- **"On GitHub" replaces "Other projects":** the author's profile and the Licht Kreis organization.
- **Tutorial pages** for the sound per key, the split keyboard, Japanese, more suggestions and the turnstile; the voice page is brought up to date.

## 26.12.05-lc.1

- **A sound for each kind of key:** besides one sound for every key, letters, the space bar, backspace, enter, and shift / ?123 / emoji / language can each have a file of their own. A group without a file uses the one-for-all file, then the built-in click, so one key can be replaced and the rest left alone. Included in the backup. *Settings → Sound and vibration → Your own sounds, key by key*.
- **Suggestions almost everywhere:** words now show in any field where words are typed, including those where an app asks for "no suggestions" (that request is about corrections, which stay off there; a switch brings the old behaviour back) and e-mail and web address fields (completion only: never corrected or learned). Never in password fields. A language that is still loading no longer holds up the words of the one being typed, and a failure in the engine no longer leaves the bar stale.
- **Suggestions fade:** a word that appears, goes or is replaced fades in and out; a word that is only getting longer as you type changes at once. *Settings → Suggestions → Fade suggestions in and out*.
- **Split keyboard:** two halves with a gap for typing with both thumbs. Automatic on tablets and unfolded foldables (a screen of 600 dp or more on its smaller side), or always, or never; the gap is adjustable. *Settings → Size and layout → Split keyboard*.

## 26.3S

- **Editing panel:** undo and redo, select all, word or line, cut, copy and paste (also as plain text), arrows, move by word or line, change case, delete a word or a line, bring back what was deleted, jump to the next spelling error, Tab, Esc, Ctrl and Alt. A thin row of the same buttons can sit above the keys (*Settings → Typing*). Slide left on backspace to delete by words, slide up to delete the line; on the space bar a second finger selects while the cursor moves, and a long slide goes on by words.
- **Suggestions:** a button to take back the last correction, text shortcuts with `{date}`, `{time}` and `{clipboard}`, names and acronyms kept with their capitals, replacements for a word already written, today's date and the time on "date" and "time", hold a suggestion to add or forget a word, names from the contacts after an `@` (optional), and a screen with every word the keyboard learned.
- **Clipboard:** search, tags, edit, join several items or paste them in a row, open a link or call a number, one-time codes that disappear by themselves and are offered on the bar, and a history that clears after a time you choose.
- **Translation:** a new panel with two cards, a language grid that starts with the ones used last, a history, the languages remembered for each app, and an optional "translate as I type".
- **Voice, GIF and emoji:** spoken punctuation ("comma", "new line") and automatic punctuation, dictation language changed with a tap, GIF favourites and recents, emoji favourites, the most used first, the skin tone you chose remembered, search in every active language, your own emoticons.
- **Keys and layout:** email and URL keys (`@`, `/`, `.com`), double space can type a comma or a colon, QWERTZ, AZERTY, Dvorak and Colemak, one-hand mode, split keyboard, emoji and globe keys on the right, width, gap and number row of their own in landscape, a bar that folds, key height for each app.
- **Accessibility and feedback:** TalkBack reads every key, high contrast, dark theme by the hour, size of the letters, ignore very short touches, a different vibration and sound for each kind of key.
- **Settings:** profiles, settings for one app only, search in the settings, statistics and a typing test, automatic and partial backup, incognito typing with its own quick settings tile, and a tile to switch keyboard.
- **Smoother typing:** the keyboard opens faster (panels are built when first used, dictionaries and emoji load in the background), pressing a key redraws only that part, the word read while you swipe shows on the bar before you lift your finger, a held backspace works out suggestions once at the end, and the correction no longer gets lost when you type very fast.
- **Smarter predictions:** the bar weighs the word before, the two words before, what you wrote after them and what people write after them as one probability (a habit seen once starts to win, repeated it settles), learns how you start a sentence, lifts words you typed a moment ago, and reads the ending of the word before (gender, number) so "una" leans to "casa". Completions include words the context points at even when they are rare. Typos with a tap on a neighbouring first letter are now fixed, the finger's tap counts for much more, and a correction is applied only when it clearly beats the others (fewer wrong automatic fixes).
- **Live calibration:** the keyboard now goes on calibrating while you type, a little at a time. A word you leave alone, a letter you delete and retype as the key next to it, and a correction you do not take back tell it where your finger meant to land, and it moves the touch correction toward that (never the look of the keys, never more than a third of a key from your saved calibration, and only when it does better on taps it did not learn from). Only numbers are kept, on the phone; nothing is learned in private fields, incognito or password fields. Switch it off, or remove the calibration, in *Settings → Size and layout*.
- **Live calibration, more:** the keyboard notices when your grip changes (the taps keep landing off in one direction) and then learns faster; it watches how often you delete a letter right after typing it and, if that goes up after it moved the correction, puts it back and waits; each key learns its own touch area (a key your finger tends to drag away from gets its area moved and a little wider, the look of the key never changes); and the spread of your taps adjusts how much the finger is trusted when correcting a word.
- **Fix:** translating a very long text no longer freezes the keyboard. The panel shows only the start of a long text (all of it is kept for Copy, Insert and Replace), the text is sent in pieces that each fit what the service accepts (Cyrillic, Chinese and Arabic need far more address than Latin and were refused), a piece that fails on the network is sent once more, a translation ends as an error only when it makes no progress for 45 seconds (not after a fixed minute), long results are typed into the app in slices, and a failure while copying or typing can no longer take the keyboard down. The clipboard list and its search lay out only the start of each item.
- **Emoji always current:** the emoji panel is no longer a hand-written list of Unicode ranges (it lacked many recent emoji and all the combined ones: families, professions, flags of regions). It now lists every emoji of the latest Unicode release (emojibase 18.0.0, 1,923 emoji in the nine standard categories), in the official order, and the emoji search uses the same data and the latest names and tags in Italian, English, Spanish, French and German. An emoji your phone's font cannot draw yet is still left out, so it never shows as an empty box; it appears as soon as Android is updated. `tools/build_emoji_index.py` rebuilds everything from a newer emojibase release.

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

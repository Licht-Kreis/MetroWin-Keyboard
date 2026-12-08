# Japanese on the MetroWin keyboard

Add **日本語** in *Settings → Languages and dictionaries*. You type rōmaji on the QWERTY keys and it becomes kana as you type
(*konnichiha* → こんにちは, *kitte* → きって, *nn* → ん); a dictionary on the phone turns the kana into kanji. Nothing is sent anywhere.

## Typing

* The bar shows, first, the **conversion of everything** you typed; then the conversions of the **first phrase** alone (tap one to write it
  and carry on with the rest of the kana), other conversions of all of it, and at last the hiragana and the katakana. Three are in view, the
  rest are a swipe away.
* **Space** writes the first suggestion (no space after it: Japanese is written without them). **、** and **。** write it too, and then
  themselves. **Enter** writes the kana as they are, without a new line. **Backspace** takes back the last syllable.
* What you choose is **remembered**: the next time it comes first. *Settings → Japanese conversion → Forget what I chose* clears it, and so does
  *Clear learned data*. It is part of the backup.
* Swipe typing and automatic capitals are off on this layout.

## The dictionary

The conversion uses the method of Mozc and other dictionary-based input methods: every word of the dictionary that reads a part of what you
typed is a node of a lattice, each word and each pair of neighbouring parts of speech has a cost, and the cheapest path is the conversion
(the next cheapest give the other suggestions). The data is Mozc's open source dictionary and its connection costs, plus extra words (names,
places, newer words) that at least three of six public dictionaries agree on. The list of sources and their licences is in
[THIRD_PARTY_NOTICES.md](../THIRD_PARTY_NOTICES.md).

**The dictionary file is not in the repository** (it is about 40 MB). Build it once:

```
tools/ja/fetch_and_build.sh        # downloads the sources (about 100 MB), writes app/src/main/assets/ja/core.mwj; needs python3, curl, bunzip2
```

`core.mwj` is ignored by git. Build the app after that and it is inside the APK (about 13 MB of it, once zipped). The first time Japanese is
used the file is unpacked to the app's storage and read in place (memory mapped), which takes a moment; until then the bar offers kana only.
Without the file the keyboard still types Japanese as kana; the dictionary can also be imported on the phone (below) instead of bundled.

### Choosing and adding dictionaries

*Settings → Japanese conversion* shows the main dictionary and lets you add more, each with its own switch:

| You add | It is |
|---|---|
| a **SKK dictionary** (`SKK-JISYO.L` and the like) | read as text; words without okurigana are used |
| a **Mozc or Google Japanese Input user dictionary** (`よみ ⇥ 単語 ⇥ 品詞 ⇥ コメント`) | read as text; a list of up to 5000 words is taken as your own and its words win over the usual ones; "抑制単語" entries are left out |
| a **Mozc dictionary file** (`よみ ⇥ 左id ⇥ 右id ⇥ コスト ⇥ 単語`, also the `mozcdic-ut-*` files) | read as text, costs and ids kept |
| a **pack** made by `build_dictionary.py --pack` | used in place, not loaded into memory: this is how to add big dictionaries |
| a **whole dictionary** made by `build_dictionary.py` | replaces the main one (*Use the dictionary of the app again* undoes it) |

Everything you add is kept in your backup. A format is recognised by what is in the file, not by its name.

Examples of packs, built from the same public sources:

```
PACK=names  tools/ja/fetch_and_build.sh      # person names               -> build/ja/pack-names.mwj
PACK=places tools/ja/fetch_and_build.sh      # places and addresses       -> build/ja/pack-places.mwj
CONSENSUS=2 PACK=all tools/ja/fetch_and_build.sh   # many more words (large)
```

### Changing what is bundled

`tools/ja/build_dictionary.py --help` says what can be changed: which words are taken (`--consensus`, `--max-cost`), the cost the extras
get (`--agree-bonus`), words to rank higher (`--boost tools/ja/boost.tsv`). Why the defaults are what they are:

| Dictionary | Size in the APK (zipped) | Long-tail test (names, titles) | Everything |
|---|---|---|---|
| Mozc and the boost list only | 12.8 MB | 20 / 25 | 163 / 172 |
| + words that ≥ 3 of the six sources have *(default)* | 13.3 MB | 24 / 25 | 167 / 172 |
| + words that ≥ 2 have | 23.7 MB | 25 / 25 | 169 / 172 |

(The figures are on `tools/ja/eval.tsv`: 172 conversions of sentences, single words, places, names, newer words and rare names, which I wrote
to be representative; the five misses of the default are 置く chosen for おきます, 感じ for かんじ in one sentence, a tie between 上/神/髪/紙 for
かみ, "SNS" which no dictionary has, and the title 葬送のフリーレン, which is too new for these sources. It is a small test: it shows the direction, not a precise percentage.)
To measure a change: see the top of `tools/ja/Eval.kt`.

A conversion takes about a millisecond on a desktop; on a phone, a few. What is **not** there: segmentation with a language model of whole
sentences (so "感じ" and "漢字" are told apart by cost, not by what the sentence is about: tap the other one and it is remembered), numbers
and dates written as digits by rule, and the kana (flick) keyboard.

# Third party notices

## Open Sans (fonts)

`app/src/main/res/font/opensans_*.ttf` are Open Sans Light, Regular and SemiBold (Latin subset), copyright 2020 The Open Sans Project Authors,
used under the SIL Open Font License 1.1 (see [`licenses/OFL-1.1.txt`](licenses/OFL-1.1.txt)). They stand in for Segoe WP, the Windows Phone typeface,
which is proprietary and cannot be bundled. The files are the ones MetroWin Launcher ships.

## Word lists

`app/src/main/assets/dictionaries/{it,en,es,fr,de}.txt` are built by [`tools/build_dictionaries.py`](tools/build_dictionaries.py) from the 2018 lists of
[hermitdave/FrequencyWords](https://github.com/hermitdave/FrequencyWords), made from OpenSubtitles and licensed CC BY-SA 4.0
(<https://creativecommons.org/licenses/by-sa/4.0/>), which one-way allows use in GPL-3.0 works. The files were cleaned (see the script) and
a few words with apostrophes were added. This attribution is the credit CC BY-SA asks for.

`app/src/main/assets/bigrams/*.txt` count which word follows which in the sentences of [Tatoeba](https://tatoeba.org), licensed CC BY 2.0 FR
(<https://creativecommons.org/licenses/by/2.0/fr/>), built by [`tools/build_bigrams.py`](tools/build_bigrams.py).

`app/src/main/assets/emoji/*.tsv` hold emoji names and keywords from [emojibase-data](https://emojibase.dev) (MIT), whose texts come from the Unicode
CLDR (Unicode License v3), built by [`tools/build_emoji_index.py`](tools/build_emoji_index.py).

## Libraries

AndroidX (core, appcompat, preference, recyclerview), Apache License 2.0. Tests only: JUnit (EPL 1.0), Robolectric (MIT), org.json (JSON License).

## Services (never contacted unless you use them)

GIPHY, Tenor, Klipy, Imgur, Google Translate, Google Cloud Translation, DeepL, LibreTranslate and MyMemory are third-party services with their own terms; the keyboard only calls the one you choose, when you ask.

Windows Phone is a trademark of Microsoft Corporation. Zwielicht Keyboard is an independent fork based on MetroWin Keyboard; it is not affiliated with or endorsed by Microsoft, Google or the original project author.

## Japanese conversion dictionary

The dictionary that converts kana to kanji (`ja/core.mwj`, built by `tools/ja/fetch_and_build.sh`, not kept in the repository) is made from the following. Its full licence texts are in [licenses/Japanese-dictionary-notices.txt](licenses/Japanese-dictionary-notices.txt).

| What | Used for | Licence |
|---|---|---|
| [Mozc](https://github.com/google/mozc) open source dictionary (`src/data/dictionary_oss`) by Google | The words, their costs, the connection costs between parts of speech, and the table of parts of speech | BSD 3-Clause (Mozc) |
| IPAdic 2.7.0 (Nara Institute of Science and Technology; ICOT), the base of Mozc's vocabulary | Part of the words above | The IPAdic licence (permissive; the notice must be kept: see the notices file) |
| Okinawa dictionary, also in Mozc | Part of the words above | Public domain |
| [mecab-ipadic-NEologd](https://github.com/neologd/mecab-ipadic-neologd), as converted by [mozcdic-ut-neologd](https://github.com/utuhiro78/mozcdic-ut-neologd) | Extra words (only those that at least three of the sources below have) | Apache License 2.0 |
| [SudachiDict](https://github.com/WorksApplications/SudachiDict) by Works Applications, as converted by mozcdic-ut-sudachidict | Extra words, as above | Apache License 2.0 |
| mozcdic-ut-personal-names by utuhiro78 | Extra words, as above | Apache License 2.0 |
| Japan Post postal code data, as converted by mozcdic-ut-place-names | Extra words, as above | Public domain (Japan Post claims no copyright on it) |
| [SKK-JISYO.L](https://github.com/skk-dev/dict), as converted by mozcdic-ut-skk-jisyo | Extra words, as above | GPL 2.0 or later |
| [EDICT2](https://www.edrdg.org/wiki/index.php/JMdict-EDICT_Dictionary_Project) by the Electronic Dictionary Research and Development Group, as converted by mozcdic-ut-edict2 | Extra words, as above | CC BY-SA 4.0 |

Two more of the same family of dictionaries are **deliberately not used**: alt-cannadic (GPL 2.0 only, not compatible with this project's GPL 3.0 or later) and the dictionary made from the Japanese Wikipedia (CC BY-SA 3.0, not compatible with the GPL). `tools/ja/build_dictionary.py` can still read them, for a dictionary that is only for your own use and is not distributed.

The conversion engine (`engine/Ja*.kt`) is this project's own and follows the method that Mozc and other dictionary-based input methods use; it contains no code of Mozc.


#!/usr/bin/env bash
# Downloads the public dictionary sources and builds the Japanese conversion dictionary the keyboard bundles (app/src/main/assets/ja/core.mwj).
#
#   tools/ja/fetch_and_build.sh                 the dictionary the app is released with
#   CONSENSUS=2 tools/ja/fetch_and_build.sh     more extra words (a few more names and new words; the file is about twice as big)
#   PACK=names tools/ja/fetch_and_build.sh      a pack to import in Settings > Japanese conversion instead (names | places | all)
#
# Needs python3, curl and bunzip2. Nothing is bundled from the extra sources that this project cannot distribute under its own licence:
# alt-cannadic (GPL-2.0 only) and the Japanese Wikipedia dictionary (CC BY-SA 3.0) are left out; see docs/JAPANESE.md.
set -euo pipefail
cd "$(dirname "$0")/../.."
WORK="${WORK:-build/ja}"
CONSENSUS="${CONSENSUS:-3}"
mkdir -p "$WORK/mozc" "$WORK/ut"

MOZC=https://raw.githubusercontent.com/google/mozc/master/src/data/dictionary_oss
for f in id.def connection_single_column.txt dictionary0{0..9}.txt; do
  [ -s "$WORK/mozc/$f" ] || curl -fsSL -o "$WORK/mozc/$f" "$MOZC/$f"
done

ut() {   # name
  [ -s "$WORK/ut/$1.txt" ] || { curl -fsSL -o "$WORK/ut/$1.txt.bz2" "https://raw.githubusercontent.com/utuhiro78/mozcdic-ut-$1/main/mozcdic-ut-$1.txt.bz2" && bunzip2 -f "$WORK/ut/$1.txt.bz2"; }
}
EXTRA=()
case "${PACK:-}" in
  names)  ut personal-names; EXTRA=(--pack --extra "name:$WORK/ut/personal-names.txt") ;;
  places) ut place-names;    EXTRA=(--pack --extra "place:$WORK/ut/place-names.txt") ;;
  all)    for n in neologd sudachidict personal-names place-names skk-jisyo edict2; do ut $n; done
          EXTRA=(--pack --consensus "$CONSENSUS" --extra "proper:$WORK/ut/neologd.txt" --extra "proper:$WORK/ut/sudachidict.txt"
                 --extra "name:$WORK/ut/personal-names.txt" --extra "place:$WORK/ut/place-names.txt"
                 --extra "word:$WORK/ut/skk-jisyo.txt" --extra "word:$WORK/ut/edict2.txt") ;;
  "")     for n in neologd sudachidict personal-names place-names skk-jisyo edict2; do ut $n; done
          EXTRA=(--consensus "$CONSENSUS" --agree-bonus 600 --boost tools/ja/boost.tsv
                 --extra "proper:$WORK/ut/neologd.txt" --extra "proper:$WORK/ut/sudachidict.txt"
                 --extra "name:$WORK/ut/personal-names.txt" --extra "place:$WORK/ut/place-names.txt"
                 --extra "word:$WORK/ut/skk-jisyo.txt" --extra "word:$WORK/ut/edict2.txt") ;;
  *) echo "PACK must be names, places or all" >&2; exit 1 ;;
esac

if [ -n "${PACK:-}" ]; then OUT="${OUT:-build/ja/pack-$PACK.mwj}"; else OUT="${OUT:-app/src/main/assets/ja/core.mwj}"; fi
mkdir -p "$(dirname "$OUT")"
python3 tools/ja/build_dictionary.py --mozc "$WORK/mozc" --out "$OUT" "${EXTRA[@]}"
echo "built $OUT"

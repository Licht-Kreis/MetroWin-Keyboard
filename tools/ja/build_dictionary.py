#!/usr/bin/env python3
"""
Builds the Japanese conversion dictionary the keyboard reads (an "MWJ1" file) from Mozc-format sources.

  core (what the app bundles):
    build_dictionary.py --mozc DIR --out app/src/main/assets/ja/core.mwj [--extra KIND:FILE[:COST] ...]

  pack (extra words only, to import in Settings > Japanese conversion; uses the matrix of the core):
    build_dictionary.py --mozc DIR --pack --out names.mwj --extra names:mozcdic-ut-personal-names.txt

DIR holds Mozc's src/data/dictionary_oss files: dictionary00.txt .. dictionary09.txt, id.def and connection_single_column.txt.
Dictionary lines are  reading TAB left-id TAB right-id TAB cost TAB surface  (Mozc's format; the mozcdic-ut-* files too).

--extra KIND:FILE[:COST]   KIND says which part of speech the words get (the UT files have no usable ids):
    word (common noun), proper (proper noun), name (person), place (place), org (organisation)
    COST overrides the cost of every word of the file (otherwise the file's own, kept inside --min-extra-cost..--max-extra-cost)
--consensus N              only keep extra words that at least N of the --extra files have (and the more files have it, the lower its cost: --agree-bonus)
--max-cost C               leave out Mozc words whose cost is above C (rare words; shrinks the file)
--boost FILE               lines  reading TAB surface TAB bonus : lowers the cost of that word (see tools/ja/boost.tsv)
--stats                    print what is in the file and stop

File layout (little endian), all sections 4-byte aligned, offsets in the 256-byte header:
  keys sorted bytewise (one byte per kana, see ALPHABET), in blocks of 32 for the search; per key its entries, cheapest first;
  entries as parallel arrays: surface id (3 bytes), left id, right id minus left id, cost; surfaces in UTF-16LE;
  optionally the connection matrix (u16, [right id of the left word * N + left id of the right word]) and a class per id.
"""
import argparse, array, collections, glob, os, re, struct, sys

ALPHABET = [chr(c) for c in range(0x3041, 0x3097)] + ['ー']      # hiragana and the long vowel mark: 87 codes, 1..87
CODE = {ch: i + 1 for i, ch in enumerate(ALPHABET)}
SAME_KATAKANA, SAME_READING = 0xFFFFFF, 0xFFFFFE                # surface ids for "the katakana of the reading" / "the reading"
KEY_BLOCK, SURF_BLOCK = 32, 64
MAX_PER_KEY = 255

POS_IDS = {'word': 1851, 'proper': 1920, 'name': 1921, 'place': 1924, 'org': 1929}   # ids in Mozc's id.def (checked by --stats)
MIN_AGREED_COST = 6200
DEFAULT_COST = {'word': 8200, 'proper': 8300, 'name': 8500, 'place': 9000, 'org': 8500}


def encode(reading):
    out = bytearray()
    for ch in reading:
        c = CODE.get(ch)
        if c is None:
            return None
        out.append(c)
    return bytes(out)


def katakana(s):
    return ''.join(chr(ord(c) + 0x60) if 0x3041 <= ord(c) <= 0x3096 else c for c in s)


def id_class(pos):
    """0 independent word, 1 attaches to the word before (particles, auxiliaries, suffixes), 2 prefix, 3 noun (joins nouns before it)."""
    p = pos.split(',')
    p1, p2 = p[0], (p[1] if len(p) > 1 else '*')
    if p1 in ('助詞', '助動詞'):
        return 1
    if p1 in ('動詞', '形容詞') and p2 in ('非自立', '接尾'):
        return 1
    if p1 == '名詞':
        return 1 if p2 in ('接尾', '非自立', '特殊') else 3
    if p1 == '接頭詞':
        return 2
    return 0


def read_mozc(path):
    with open(path, encoding='utf8') as f:
        for ln in f:
            p = ln.rstrip('\n').split('\t')
            if len(p) < 5:
                continue
            try:
                yield p[0], int(p[1]), int(p[2]), int(p[3]), p[4]
            except ValueError:
                continue


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('--mozc', required=True)
    ap.add_argument('--out')
    ap.add_argument('--pack', action='store_true', help='extra words only, no matrix')
    ap.add_argument('--extra', action='append', default=[])
    ap.add_argument('--consensus', type=int, default=1)
    ap.add_argument('--max-cost', type=int, default=0)
    ap.add_argument('--agree-bonus', type=int, default=600, help='cost taken off an extra word for each further source that has it')
    ap.add_argument('--min-extra-cost', type=int, default=7600)
    ap.add_argument('--max-extra-cost', type=int, default=9400)
    ap.add_argument('--boost', help='file of reading TAB surface TAB cost to take off, for words that should rank higher')
    ap.add_argument('--stats', action='store_true')
    a = ap.parse_args()

    ids = {}
    with open(os.path.join(a.mozc, 'id.def'), encoding='utf8') as f:
        for ln in f:
            i, rest = ln.rstrip('\n').split(' ', 1)
            ids[int(i)] = rest
    n_ids = len(ids)

    # key (bytes) -> {(surface, lid, rid): cost}
    table = collections.defaultdict(dict)
    seen_by = {}             # "reading TAB surface" -> bit mask of the sources that have it (bit 0 is the Mozc dictionary), for --consensus

    def add(reading, lid, rid, cost, surface):
        key = encode(reading)
        if key is None or not surface or len(surface) > 255:
            return False
        d = table[key]
        k = (surface, lid, rid)
        if k not in d or cost < d[k]:
            d[k] = cost
        return True

    if not a.pack:
        n = kept = 0
        for path in sorted(glob.glob(os.path.join(a.mozc, 'dictionary*.txt'))):
            for reading, lid, rid, cost, surface in read_mozc(path):
                n += 1
                if a.max_cost and cost > a.max_cost:
                    continue
                if add(reading, lid, rid, cost, surface):
                    kept += 1
                    if a.consensus > 1:
                        seen_by[reading + '\t' + surface] = 1
        print(f'mozc: {n} words read, {kept} kept', file=sys.stderr)

    # the extras: a first pass counts which files agree on a word, a second adds the ones that pass (nothing is kept in between but the counts)
    specs = []
    for spec in a.extra:
        parts = spec.split(':')
        kind, path = parts[0], parts[1]
        assert kind in POS_IDS and POS_IDS[kind] in ids, f'{kind}: no such part of speech in id.def'
        specs.append((kind, path, int(parts[2]) if len(parts) > 2 else None))
    if a.consensus > 1:
        for bit, (kind, path, fixed) in enumerate(specs, start=1):
            for reading, lid, rid, cost, surface in read_mozc(path):
                key = reading + '\t' + surface
                seen_by[key] = seen_by.get(key, 0) | (1 << bit)
    added = 0
    for kind, path, fixed in specs:
        count = 0
        for reading, lid, rid, cost, surface in read_mozc(path):
            if encode(reading) is None:
                continue
            agree = bin(seen_by.get(reading + '\t' + surface, 0)).count('1') if a.consensus > 1 else 1
            if agree < a.consensus:
                continue
            if fixed is not None:
                c = fixed
            elif cost:
                c = min(max(cost, a.min_extra_cost), a.max_extra_cost)
            else:
                c = DEFAULT_COST[kind]
            if fixed is None and agree > 1:
                c = max(MIN_AGREED_COST, c - a.agree_bonus * (agree - 1))     # many sources know it: more likely than a guess at its parts
            i = POS_IDS[kind]
            if not a.pack and (surface, i, i) not in table.get(encode(reading), {}) and any(k[0] == surface for k in table.get(encode(reading), {})):
                continue          # the Mozc dictionary has this word already, with a cost that was tuned with its connections
            if add(reading, i, i, c, surface):
                count += 1
        print(f'extra {os.path.basename(path)}: {count} words added', file=sys.stderr)
        added += count
    seen_by.clear()

    # words the user-facing ranking should prefer (the cost of every entry of the word is lowered; a word that is missing is added)
    if a.boost:
        lowered = created = 0
        with open(a.boost, encoding='utf8') as f:
            for ln in f:
                if ln.startswith('#') or not ln.strip():
                    continue
                reading, surface, bonus = ln.rstrip('\n').split('\t')[:3]
                key = encode(reading)
                if key is None:
                    continue
                d = table[key]
                hit = False
                for k in list(d):
                    if k[0] == surface:
                        d[k] = max(0, d[k] - int(bonus)); hit = True; lowered += 1
                if not hit:
                    d[(surface, POS_IDS['word'], POS_IDS['word'])] = max(0, 4000 - int(bonus)); created += 1
        print(f'boost: {lowered} words lowered, {created} added', file=sys.stderr)

    # ---- arrange
    keys = sorted(table)
    surfaces = {}                       # surface -> id, in order of first use
    surf_list = []
    entries = []                        # (surface id, lid, rid, cost) in key order
    counts = bytearray()
    n_entries = 0
    for key in keys:
        reading = ''.join(ALPHABET[c - 1] for c in key)
        kata = katakana(reading)
        items = sorted(((c, s, l, r) for (s, l, r), c in table[key].items()))[:MAX_PER_KEY]
        counts.append(len(items))
        for c, s, l, r in items:
            if s == kata:
                sid = SAME_KATAKANA
            elif s == reading:
                sid = SAME_READING
            else:
                sid = surfaces.get(s)
                if sid is None:
                    sid = surfaces[s] = len(surf_list)
                    surf_list.append(s)
            entries.append((sid, l, r, min(c, 65535)))
        n_entries += len(items)
    n_keys = len(keys)
    print(f'{n_keys} readings, {n_entries} words, {len(surf_list)} surface strings', file=sys.stderr)
    if a.stats:
        return
    assert a.out, '--out is needed'

    def u16(values):
        arr = array.array('H', values)
        if sys.byteorder == 'big':
            arr.byteswap()
        return arr.tobytes()

    def u32(values):
        arr = array.array('I', values)
        if sys.byteorder == 'big':
            arr.byteswap()
        return arr.tobytes()

    key_len = bytes(len(k) for k in keys)
    key_bytes = bytearray()
    block_key_off, block_entry = [], []
    entry_index = 0
    for i, k in enumerate(keys):
        if i % KEY_BLOCK == 0:
            block_key_off.append(len(key_bytes)); block_entry.append(entry_index)
        key_bytes += k
        entry_index += counts[i]
    surf_ids = bytearray()
    for sid, _, _, _ in entries:
        surf_ids += struct.pack('<I', sid)[:3]
    lids = u16(e[1] for e in entries)
    rid_delta = u16((e[2] - e[1]) & 0xFFFF for e in entries)
    costs = u16(e[3] for e in entries)
    surf_len = bytes(len(s.encode('utf-16-le')) // 2 for s in surf_list)
    surf_block_off, surf_bytes = [], bytearray()
    for i, s in enumerate(surf_list):
        if i % SURF_BLOCK == 0:
            surf_block_off.append(len(surf_bytes))
        surf_bytes += s.encode('utf-16-le')

    matrix = b''
    classes = b''
    if not a.pack:
        with open(os.path.join(a.mozc, 'connection_single_column.txt')) as f:
            vals = [int(x) for x in f.read().split()]
        assert vals[0] == n_ids and len(vals) == n_ids * n_ids + 1, (vals[0], n_ids, len(vals))
        matrix = u16(vals[1:])
        classes = bytes(id_class(ids[i]) for i in range(n_ids))

    sections = [
        ('keyLen', key_len), ('entryCount', bytes(counts)), ('blockKeyOff', u32(block_key_off)), ('blockEntry', u32(block_entry)),
        ('keyBytes', bytes(key_bytes)), ('surfIds', bytes(surf_ids)), ('lids', lids), ('ridDelta', rid_delta), ('costs', costs),
        ('surfLen', surf_len), ('surfBlockOff', u32(surf_block_off)), ('surfBytes', bytes(surf_bytes)),
        ('classes', classes), ('matrix', matrix),
    ]
    header = bytearray(256)
    struct.pack_into('<4sIIIIIIII', header, 0, b'MWJ1', 1, n_keys, n_entries, len(surf_list), 0 if a.pack else n_ids,
                     KEY_BLOCK, len(block_key_off), SURF_BLOCK)
    offset = 256
    body = bytearray()
    for i, (name, data) in enumerate(sections):
        struct.pack_into('<II', header, 64 + 8 * i, offset + len(body), len(data))
        body += data
        while len(body) % 4:
            body += b'\0'
    with open(a.out, 'wb') as f:
        f.write(header); f.write(body)
    print(f'wrote {a.out}: {256 + len(body)} bytes', file=sys.stderr)
    for name, data in sections:
        print(f'  {name:12s} {len(data):>10}', file=sys.stderr)


if __name__ == '__main__':
    main()

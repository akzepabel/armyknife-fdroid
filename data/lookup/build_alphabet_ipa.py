"""IPA for each letter of the Alphabets section, from each alphabet's English Wikipedia article.

Reads the articles' wikitext saved by fetch (one JSON per page, from the MediaWiki API at the
revision recorded in data/sources.tsv) and writes app/src/main/assets/lookup/alphabet_ipa.tsv:
alphabet (the app's enum name), letter (as the app's keys write it), IPA (readings joined by ", ").
Only what the article's table shows is taken: no letter gets a sound the table doesn't give it.

Usage:
  python3 -I data/lookup/build_alphabet_ipa.py fetch <dir>      # downloads the pages (current revisions)
  python3 -I data/lookup/build_alphabet_ipa.py build <dir> <out.tsv>
"""
import json, re, sys, time, unicodedata, urllib.request, pathlib
sys.path.insert(0, str(pathlib.Path(__file__).parent))
import wikigrid as w

UA = 'ArmyKnifeDataBuild/1.0 (build script)'

# alphabet: (page, pick a table, how to read it, letter column/row, IPA column/row)
# "rows": one letter per row; "across": letters in one row, IPA in another; "cells": letter and IPA in each cell
CONFIG = {
    'GREEK': ('Greek_alphabet', lambda g: g[0][0][1] == 'Letter' and 'Modern pronunc' in g[0][4][1], 'rows', 0, 4),
    'ANCIENT_GREEK': ('Greek_alphabet', lambda g: g[0][0][1] == 'Letter' and 'Ancient pronunc' in g[0][2][1], 'rows', 0, 2),
    'RUSSIAN': ('Russian_alphabet', lambda g: g[0][0][1] == 'Letter' and g[0][3][1] == 'Name', 'rows', 0, 5),
    'UKRAINIAN': ('Ukrainian_alphabet', lambda g: g[0][0][1] == 'Upright' and len(g[0]) == 8, 'rows', 0, 6),
    'BELARUSIAN': ('Belarusian_alphabet', lambda g: g[0][0][1] == 'Capital', 'rows', 0, 2),
    'BULGARIAN': ('Bulgarian_alphabet', lambda g: g[0][0][1].startswith('Bulgarian alphabet'), 'rows', 0, 3),
    'SERBIAN': ('Serbian_Cyrillic_alphabet', lambda g: g[0][0][1] == '[[Cyrillic]]', 'rows', 0, 2),
    'MACEDONIAN': ('Macedonian_alphabet', lambda g: g[0][0][1].startswith('Letter<br />'), 'cells', None, None),
    'HEBREW': ('Hebrew_alphabet', lambda g: g[0][0][1] == '<small>Letter</small>', 'rows', 0, 1),
    'ARABIC': ('Arabic_alphabet', lambda g: g[0][0][1] in ('Isolated form', 'Isolated') and len(g[0]) > 6 and 'Modern Standard' in g[0][6][1], 'rows', 0, 6),
    'GEORGIAN': ('Georgian_scripts', lambda g: len(g) > 1 and 'mkhedruli' in g[1][2][1] and len(g) > 30, 'rows', 2, 6),
    'ARMENIAN': ('Armenian_alphabet', lambda g: g[0][0][1] == 'Forms', 'rows', 0, 7),
    'HIRAGANA': ('Hiragana', lambda g: len(g) > 1 and any('onograph' in c[1] for c in g[0]), 'kana', None, None),
    'HANGUL': ('Hangul', lambda g: g[0][0][1] == 'Hangul' or (len(g) > 2 and g[0][0][1] == 'Hangul'), 'across', 0, 2),
}


def fetch(out):
    out = pathlib.Path(out); out.mkdir(parents=True, exist_ok=True)
    for page in sorted({c[0] for c in CONFIG.values()}):
        url = ('https://en.wikipedia.org/w/api.php?action=query&prop=revisions&rvprop=ids|content&rvslots=main'
               f'&format=json&formatversion=2&titles={page}')
        data = urllib.request.urlopen(urllib.request.Request(url, headers={'User-Agent': UA})).read()
        (out / f'{page}.json').write_bytes(data)
        print(page, json.loads(data)['query']['pages'][0]['revisions'][0]['revid'])
        time.sleep(6)


def load(d, page):
    rev = json.load(open(pathlib.Path(d) / f'{page}.json'))['query']['pages'][0]['revisions'][0]
    return rev['revid'], rev['slots']['main']['content']


def letters_in(cell, targets):
    """The app's letters a cell names: its text (links unwrapped, templates kept) holds them."""
    text = unicodedata.normalize('NFC', w.unlink(w.strip_refs(cell)))
    # Arabic presentation forms (ﻩ) stand for their letter
    text = ''.join(unicodedata.normalize('NFKC', ch) if '\ufb50' <= ch <= '\ufeff' else ch for ch in text)
    return [t for t in targets if t in text]


def build(d, targets):
    out = {}
    revs = {}
    for alpha, (page, pick, mode, a, b) in CONFIG.items():
        rev, text = load(d, page)
        revs[page] = rev
        grids = [w.grid(t) for t in w.tables(text)]
        grids = [g for g in grids if g and g[0] and safe(pick, g)]
        if not grids: raise SystemExit(f'{alpha}: no table found in {page}')
        if alpha not in ('SERBIAN', 'HANGUL', 'ARABIC', 'HIRAGANA'): grids = grids[:1]
        want = targets[alpha]
        got = {}
        for g in grids:
            if mode == 'rows':
                for row in g:
                    if len(row) <= max(a, b) or row[b][0]: continue
                    # Russian rows with a sound clip have one cell more: the IPA is the first IPA cell from there
                    found = w.ipa(row[b][1]) if alpha != 'RUSSIAN' else next((w.ipa(c[1]) for c in row[b:b + 2] if c[1].lstrip().startswith('{{IPA')), [])
                    # Greek: a sound the same in both ages is written once, across the modern columns
                    if not found and alpha == 'GREEK' and row[b][1] == row[b - 1][1]: found = w.ipa(row[2][1])
                    for l in letters_in(row[a][1], want):
                        got.setdefault(l, [])
                        got[l] += [x for x in found if x not in got[l]]
            elif mode == 'cells':
                for row in g:
                    for head, c in row:
                        m = re.search(r'\[\[[^\]|]*\|([^\]]*)\]\]', c)
                        if not m: continue
                        for l in letters_in(m.group(1), want):
                            got.setdefault(l, []).extend(x for x in w.ipa(c) if x not in got.get(l, []))
            elif mode == 'kana':
                for row in g:
                    for head, c in row:
                        m = re.search(r'\{\{big\|(?:\[\[)?([^\]|{}]*)', c)
                        if m and m.group(1) in want:
                            got[m.group(1)] = w.ipa(c)
            elif mode == 'across':
                for col in range(len(g[0])):
                    for l in letters_in(g[a][col][1], want):
                        # a letter silent at the start (ㅇ) takes its sound at the end, two rows down
                        for r in (b, b + 2):
                            if len(g) > r and not g[r][col][0] and w.ipa(g[r][col][1]):
                                got[l] = w.ipa(g[r][col][1]); break
        out[alpha] = {l: v for l, v in got.items() if v}
    # katakana sound as their hiragana twins (U+30A1… = U+3041… + 0x60): the Hiragana table gives both
    out['KATAKANA'] = {chr(ord(l) + 0x60): v for l, v in out['HIRAGANA'].items() if len(l) == 1}
    return out, revs


def safe(pick, g):
    try: return pick(g)
    except (IndexError, KeyError): return False


def app_letters(root):
    """The keys each alphabet has in the app, read from its Kotlin sources."""
    src = (root / 'app/src/main/java/de/akzepabel/armyknife/tools/lookup/Alphabets.kt').read_text()
    out = {}
    for name, letters in re.findall(r'^\s+([A-Z_]+)\("[a-z]+", Script\.[A-Z]+, "([^"]+)"\)', src, re.M):
        out[name] = letters.split(' ')
    data = (root / 'app/src/main/java/de/akzepabel/armyknife/tools/lookup/ScriptRomanizationData.kt').read_text()
    def listed(key):
        m = re.search(rf'val {key} = listOf\(([^)]*)\)', data)
        return re.findall(r'"([^"]+)"', m.group(1)) if m else []
    def keys(key):
        m = re.search(rf'val {key}\b[^=]*= (?:linkedMapOf|mapOf)\((.*?)\n    \)', data, re.S)
        return re.findall(r'"([^"]+)" to', m.group(1)) if m else []
    kana = keys('kana')
    out['HIRAGANA'] = listed('kanaBase') + [k for k in kana if len(k) == 1 and k not in listed('kanaBase')]
    out['KATAKANA'] = listed('katakanaBase') + [chr(ord(k) + 0x60) for k in kana if len(k) == 1 and k not in listed('kanaBase')]
    more = (root / 'app/src/main/java/de/akzepabel/armyknife/tools/lookup/MoreScripts.kt').read_text()
    m = re.search(r'val koreanKeys = "([^"]+)"\.split\(\' \'\) \+\s*data\.koreanVowels\.keys \+ "([^"]+)"', more)
    out['HANGUL'] = m.group(1).split(' ') + keys('koreanVowels') + m.group(2).split(' ')
    out['GEORGIAN'] = keys('georgian')
    out['ARMENIAN'] = keys('armenian')
    return out


if __name__ == '__main__':
    if sys.argv[1] == 'fetch':
        fetch(sys.argv[2]); sys.exit()
    root = pathlib.Path(__file__).resolve().parents[2]
    targets = app_letters(root)
    result, revs = build(sys.argv[2], targets)
    lines = ['alphabet\tletter\tipa']
    for alpha, got in result.items():
        missing = [l for l in targets[alpha] if l not in got]
        print(f'{alpha}: {len(got)}/{len(targets[alpha])}' + (f'  no IPA: {" ".join(missing)}' if missing else ''))
        for l in targets[alpha]:
            if l in got: lines.append(f'{alpha}\t{l}\t{", ".join(got[l])}')
    pathlib.Path(sys.argv[3]).write_text('\n'.join(lines) + '\n')
    for p, r in sorted(revs.items()): print(f'  {p} revision {r}')

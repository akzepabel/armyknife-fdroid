#!/usr/bin/env python3
"""Unicode characters for the look up: names, categories, HTML entities and CLDR's short names.

python3 build_unicode.py DL unicode.tsv unicode_blocks.tsv

DL holds UnicodeData.txt, NameAliases.txt and Blocks.txt (unicode.org/Public/17.0.0/ucd/),
ann_en.xml and ann_de.xml (CLDR release-48 common/annotations/en.xml, de.xml), entities.json
(html.spec.whatwg.org/entities.json) and wp_de.json (fetch_unicode_de.py: German Wikipedia's
"Unicodeblock …" pages, CC BY-SA 4.0).

unicode.tsv: code point (hex, or "first..last" for a run whose names are a prefix plus the code
point, like CJK UNIFIED IDEOGRAPH-4E00), name (the prefix for a run; Hangul syllables are named
by the app), general category, abbreviation (LF, NBSP, ZWJ), other names, HTML entity, then
CLDR's English short name and keywords and the German ones, then German Wikipedia's name.
Surrogates, private use and unassigned code points are left out; the app knows them by their
ranges.
"""
import html
import json
import re
import sys
import xml.etree.ElementTree as ET

dl, out, out_blocks = sys.argv[1:4]


def annotations(path):
    names, words = {}, {}
    for a in ET.parse(path).getroot().iter('annotation'):
        cp = a.get('cp')
        if len(cp) != 1:  # sequences (flags, families) are left to their parts
            continue
        c = ord(cp)
        if a.get('type') == 'tts':
            names[c] = a.text.strip()
        else:
            words[c] = [w.strip() for w in a.text.split('|') if w.strip()]
    return {c: (names.get(c, ''), ' | '.join(w for w in words.get(c, []) if w != names.get(c))) for c in names.keys() | words.keys()}


en, de = annotations(f'{dl}/ann_en.xml'), annotations(f'{dl}/ann_de.xml')


def templates(text, name):
    """The bodies of every {{name …}} in text, nested templates kept inside."""
    i = 0
    while (i := text.find('{{' + name, i)) >= 0:
        depth, j = 0, i
        while j < len(text):
            if text.startswith('{{', j):
                depth, j = depth + 1, j + 2
            elif text.startswith('}}', j):
                depth, j = depth - 1, j + 2
                if depth == 0:
                    break
            else:
                j += 1
        yield text[i + 2:j - 2]
        i = j


def params(body):
    """A template's named parameters, split at its own pipes only (not those in links or templates)."""
    parts, cur, depth, k = [], '', 0, 0
    while k < len(body):
        two = body[k:k + 2]
        if two in ('{{', '[['):
            depth += 1
            cur += two
            k += 2
            continue
        if two in ('}}', ']]'):
            depth -= 1
            cur += two
            k += 2
            continue
        if body[k] == '|' and depth == 0:
            parts.append(cur)
            cur = ''
        else:
            cur += body[k]
        k += 1
    parts.append(cur)
    out = {}
    for part in parts[1:]:
        key, eq, value = part.partition('=')
        if eq:
            out[key.strip()] = value.strip()
    return out


# templates whose last parameter is the text ({{lang|el|…}}, {{ar|…}}); every other one is dropped
KEEP = {'lang', 'Lang', 'ar', 'Glag', 'IPA-Phon'}
INNER_TEMPLATE = re.compile(r'\{\{([^{}|]+)((?:\|[^{}]*)?)\}\}')
LINK = re.compile(r'\[\[(?:[^\]|]*\|)?([^\]]*)\]\]')


def plain(text):
    """Wiki markup to plain text: links to their words, templates kept or dropped, no footnotes."""
    text = re.sub(r'<!--.*?-->|<ref[^>]*/>|<ref[^>]*>.*?</ref>', '', text, flags=re.S)
    # a few rows lost a character to "?" on Wikipedia: "(? U+2611 …)" goes, a name ending "?" isn't one
    text = re.sub(r'\s*\(\? U\+[0-9A-F]+[^)]*\)', '', text)
    while True:
        new = INNER_TEMPLATE.sub(lambda m: m.group(2).split('|')[-1] if m.group(1).strip() in KEEP and m.group(2) else '', text)
        if new == text:
            break
        text = new
    text = re.sub(r'\[\[(?:Datei|Bild|File|Image):(?:[^\[\]]|\[\[[^\]]*\]\])*\]\]', '', text)
    text = LINK.sub(r'\1', text)
    text = re.sub(r'<br\s*/?>', '; ', text)
    text = re.sub(r'</?[a-zA-Z][^>]*>', '', text)
    text = re.sub(r"'{2,}", '', text)
    text = html.unescape(text).replace(' ', ' ')
    return re.sub(r'\s+', ' ', text).strip(' ;,')


wiki_de = {}
for page in json.load(open(f'{dl}/wp_de.json', encoding='utf-8')).values():
    for body in templates(page, 'Unicodetabelle/Zeile'):
        p = params(body)
        cp = int(p['Hex'], 16) if p.get('Hex') else int(p['Dez']) if p.get('Dez', '').isdigit() else None
        name = plain(p.get('Text', ''))
        if cp is not None and name and not name.endswith('?') and '??' not in name and cp not in wiki_de:
            wiki_de[cp] = name

aliases, abbr = {}, {}
for line in open(f'{dl}/NameAliases.txt', encoding='utf-8'):
    line = line.split('#')[0].strip()
    if not line:
        continue
    cp, alias, kind = line.split(';')
    c = int(cp, 16)
    if kind == 'abbreviation':
        abbr.setdefault(c, alias)
    else:
        aliases.setdefault(c, []).append(alias)

# the shortest entity, "&amp;" rather than "&AMP;"
entities = {}
for name, e in json.load(open(f'{dl}/entities.json', encoding='utf-8')).items():
    if not name.endswith(';') or len(e['codepoints']) != 1:
        continue
    c = e['codepoints'][0]
    rank = (name[1:-1].isupper() and len(name) > 3, len(name), name)
    if c not in entities or rank < entities[c][0]:
        entities[c] = (rank, name)

rows = []
ranges = []  # (first, last, prefix, category)
start = None
for line in open(f'{dl}/UnicodeData.txt', encoding='utf-8'):
    f = line.rstrip('\n').split(';')
    c, name, gc = int(f[0], 16), f[1], f[2]
    if name.endswith(', First>'):
        start = c
        continue
    if name.endswith(', Last>'):
        kind = name[1:-len(', Last>')]
        if kind.startswith('CJK Ideograph'):
            ranges.append((start, c, 'CJK UNIFIED IDEOGRAPH-', gc))
        elif kind.startswith('Tangut Ideograph'):
            ranges.append((start, c, 'TANGUT IDEOGRAPH-', gc))
        elif kind == 'Hangul Syllable':
            ranges.append((start, c, 'HANGUL SYLLABLE ', gc))
        continue
    others = aliases.get(c, [])
    if name == '<control>':
        name, others = (others[0], others[1:]) if others else (f[10] or 'CONTROL', others)
    rows.append([c, name, gc, abbr.get(c, ''), ' | '.join(others), entities.get(c, (0, ''))[1], *en.get(c, ('', '')), *de.get(c, ('', '')), wiki_de.get(c, '')])

# runs named by their code points (KHITAN SMALL SCRIPT CHARACTER-18B00, NUSHU CHARACTER-1B170 …) as ranges
plain = []
for r in rows:
    m = re.fullmatch(r'(.*-)%X' % r[0], r[1])
    prev = plain[-1] if plain else None
    if m and not any(r[3:10]) and prev and isinstance(prev, tuple) and prev[2] == m.group(1) and prev[1] == r[0] - 1 and prev[3] == r[2]:
        plain[-1] = (prev[0], r[0], prev[2], prev[3])
    elif m and not any(r[3:10]):
        plain.append((r[0], r[0], m.group(1), r[2]))
    else:
        plain.append(r)
items = [(r[0], r) for r in plain] + [(r[0], r) for r in ranges]
items.sort(key=lambda x: x[0])

n = 0
with open(out, 'w', encoding='utf-8') as o:
    for _, r in items:
        if isinstance(r, tuple):
            first, last, prefix, gc = r
            if first == last:
                o.write(f'{first:04X}\t{prefix}{first:X}\t{gc}\n')
            else:
                o.write(f'{first:04X}..{last:04X}\t{prefix}\t{gc}\n')
            n += last - first + 1
        else:
            o.write('\t'.join([f'{r[0]:04X}', *r[1:]]).rstrip('\t') + '\n')
            n += 1

with open(out_blocks, 'w', encoding='utf-8') as o:
    for line in open(f'{dl}/Blocks.txt', encoding='utf-8'):
        m = re.match(r'([0-9A-F]+)\.\.([0-9A-F]+); (.+)', line)
        if m:
            o.write(f'{m.group(1)}\t{m.group(2)}\t{m.group(3)}\n')

print(n, 'characters,', len(rows), 'named rows,', sum(1 for r in rows if r[6]), 'with CLDR names,', sum(1 for r in rows if r[10]), 'with German Wikipedia names')

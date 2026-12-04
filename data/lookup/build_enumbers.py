"""build_enumbers.py reg_de.html reg_en.html additives.json enumber.json enumbers.tsv: the EU's food additives by E number.

reg_de.html, reg_en.html: Regulation (EC) No 1333/2008's current consolidated text as XHTML from the EU Publications
Office, found as in build_ghs.py (cdm:resource_legal_id_celex "02008R1333-YYYYMMDD"). Annex II Part B, the Union list, says
which numbers exist, their names in both languages and, in its footnotes, those no longer usable in food. Reuse of EU legal
texts: Commission Decision 2011/833/EU.

additives.json is German Wikipedia "Liste der Lebensmittelzusatzstoffe", enumber.json English Wikipedia "E number" (the
API's raw answers, or wikitext). They give the classes, ADI and notes, in the article's words with the wiki markup taken
off, and the names of what isn't on the Union list.

Out: code ("E 330"), German name, English name, class letters joined by ",", ADI as written, note, 1 if not usable in food
(off the list, or a footnote says so), that footnote in German and English, the articles' other names (searched, not shown).
A number on the list keeps its parent unstruck (E 160b for E 160b(i), E 470 for E 470a); a bracketed sub-number takes the
parent's classes, ADI and note. A class missing from the articles comes from the list's own sections (colours, sweeteners). Rows
with an INS number but no E number stay out.
"""
import html, json, re, sys

reg_de, reg_en, src, en_src, out = sys.argv[1:6]


def wikitext(path):
    text = open(path, encoding='utf-8').read()
    if text.lstrip().startswith('{'):
        return json.loads(text)['query']['pages'][0]['revisions'][0]['slots']['main']['content']
    return text


def flat(s):
    return re.sub(r'\s+', ' ', html.unescape(re.sub(r'<[^>]+>', '', s)).replace('\xa0', ' ')).strip()


MARK = re.compile(r'\s*\(\s*(\*?\d+)\s*\)$')
USABLE_NOT = re.compile(r'nicht zugelassen|zugelassen bis|not authorised|authorised until')


def union_list(path, part_b, part_c):
    """code → (name, section number, footnote that stops its use in food or "")."""
    text = open(path, encoding='utf-8').read()
    start = text.index(part_b)
    part = text[start:text.index(part_c, start)]
    found = {}
    pieces = re.split(r'(?=<table)', part)
    section = 0
    notes = {}
    rows = []
    for piece in pieces:
        for tr in re.findall(r'<tr>(.*?)</tr>', piece, re.S):
            cells = [flat(c) for c in re.findall(r'<td[^>]*>(.*?)</td>', tr, re.S)]
            if len(cells) >= 2 and re.match(r'E ?\d{3,4}', cells[0]):
                if cells[0].startswith('E 100'):
                    section = 1
                if cells[0] == 'E 420':
                    section = 2
                if cells[0] == 'E 200':
                    section = 4
                rows.append((re.sub(r'\s+(?=[a-z]$)', '', cells[0]), cells[1], section))
    text_flat = re.sub(r'\s+', ' ', html.unescape(re.sub(r'<[^>]+>', ' ', part)).replace('\xa0', ' '))
    for cut in re.split(r'(?=\(\s*\*?\d+\s*\)\s)', text_flat)[1:]:
        m = re.match(r'\(\s*(\*?\d+)\s*\)\s*(.*)', cut)
        words = re.sub(r'\s*[►▼◄]\S*', '', m.group(2)).strip()
        words = re.split(r'\s+\d\. [A-ZÄÖÜ]', words)[0].strip()
        if USABLE_NOT.search(words):
            notes[m.group(1)] = words.replace(' ,', ',').replace(' .', '.').replace('( ', '(').replace(' )', ')')
    for code, name, sec in rows:
        m = MARK.search(name)
        mark = m.group(1) if m else ''
        found[code] = (MARK.sub('', name), sec, notes.get(mark, ''))
    return found


de_list = union_list(reg_de, 'TEIL B', 'TEIL C')
en_list = union_list(reg_en, 'PART B', 'PART C')
if set(de_list) != set(en_list):
    sys.exit(f'the two languages differ: {set(de_list) ^ set(en_list)}')

SUBS = str.maketrans('0123456789', '₀₁₂₃₄₅₆₇₈₉')


def clean(s, br=' '):
    s = re.sub(r'<ref[^>]*/>', '', s)
    s = re.sub(r'<ref.*?</ref>', '', s, flags=re.S)
    s = re.sub(r'<ref.*$', '', s, flags=re.S)
    s = re.sub(r'<sub>(\d+)</sub>', lambda m: m.group(1).translate(SUBS), s)
    s = re.sub(r'<br\s*/?>', lambda _: br, s)
    s = re.sub(r'</?[a-zA-Z][^>]*>', '', s)
    s = re.sub(r'\[\[(?:[^\]|]*\|)?([^\]]*)\]\]', r'\1', s)
    s = re.sub(r'\[https?://\S+ ([^\]]*)\]', r'\1', s)
    s = re.sub(r"'{2,}", '', s)
    s = re.sub(r'\{\{[^{}]*\}\}', '', s)
    s = re.sub(r'\{\{.*$', '', s)
    s = html.unescape(s).replace(' ', ' ')
    return re.sub(r'\s+', ' ', s).strip()


# the article's abbreviations; its own misspellings of them on the right
CLASSES = {
    'a': 'Anti. Ant. Amti.', 'b': 'Back.', 'l': 'Bleich.', 'e': 'Emul.', 'f': 'Farb.', 'n': 'Farb-St. Fatb-St.', 't': 'Fest.',
    'h': 'Feucht.', 'u': 'Füll.', 'g': 'Gelm. Gel.', 'v': 'GV GV.', 'k': 'Kompl. Komp.', 'o': 'Kons. Kons kons.', 'm': 'Mehl.',
    'p': 'P-Gas', 's': 'Säu.', 'r': 'Säu-Reg.', 'c': 'Sch-Mit.', 'x': 'Sch-Ver.', 'z': 'S-Salz', 'y': 'Stab.', 'w': 'Süßm. SM',
    'd': 'T-Gas', 'i': 'Trä-St. Träg.', 'j': 'Trenn. Trennm.', 'q': 'Über.', 'V': 'Verd.', 'M': 'Min.', 'W': 'Vit.',
}
LETTER = {abbr: letter for letter, words in CLASSES.items() for abbr in words.split()}
WORD = re.compile('|'.join(re.escape(a) + r'(?![\w.-])' for a in sorted(LETTER, key=len, reverse=True)))


def classes(cell):
    found = [LETTER[m] for m in WORD.findall(cell)]
    return ','.join(dict.fromkeys(found))


# the table: rows split on |-, cells on new lines; a rowspan carries a cell down
text = wikitext(src)
start = text.index('{|')
table = text[start:text.index('\n|}', start)]
carry = {}
rows = []
unknown = set()
for raw in table.split('\n|-')[1:]:
    if raw.lstrip().startswith('!') or '\n!' in raw:
        continue
    cells = []
    for piece in re.split(r'\n\|(?!\|)', '\n' + raw.strip('\n'))[1:]:
        span = 1
        m = re.match(r'\s*((?:rowspan|colspan|style|data-sort-value|align)[^|\[\]{}]*)\|(?!\|)(.*)$', piece, re.S)
        if m:
            s = re.search(r'rowspan="(\d+)"', m.group(1))
            span = int(s.group(1)) if s else 1
            piece = m.group(2)
        cells.append((piece.strip(), span))
    # put the carried cells back in their columns
    row, col = [], 0
    queue = list(cells)
    while col < 6:
        if col in carry and carry[col][1] > 0:
            row.append(carry[col][0])
            carry[col] = (carry[col][0], carry[col][1] - 1)
        elif queue:
            value, span = queue.pop(0)
            row.append(value)
            if span > 1:
                carry[col] = (value, span - 1)
        else:
            row.append('')
        col += 1
    rows.append(row)

en = {}
for raw in wikitext(en_src).split('\n|-'):
    # the name cell can run over several lines ("(i) Annatto bixin" / "(ii) Annatto norbixin") up to the next cell
    m = re.match(r'\s*\|\s*(?:\[\[(?:[^\]|]*\|)?)?E(\d{3,4}[a-z]?)(?:\]\])?[^\n]*\n\|(.*?)(?=\n[|!]|\Z)', raw, re.S)
    if m:
        en.setdefault(m.group(1), clean(m.group(2)))

article = {}
for code_cell, _ins, klass, name, note, adi in rows:
    m = re.search(r'E\s?(\d{3,4})\s?([a-z]?)', clean(code_cell))
    if not m:
        continue
    number = m.group(1) + m.group(2)
    words = classes(klass)
    if clean(klass) and not words:
        unknown.add(clean(klass))
    # the article's line breaks in a note stay, written \n
    lines = clean(note, br=' \\n ')
    lines = re.sub(r'\s*\\n\s*', r'\\n', lines).strip('\\n').strip()
    article['E ' + number] = dict(de=clean(name), en=en.get(number, ''), classes=words, adi=clean(adi), note=lines)

SECTION_CLASS = {1: 'f', 2: 'w'}


def parent(code):
    return code.split('(')[0] if '(' in code else ''


# E 160b for E 160b(i), E 470 for E 470a
listed_parents = {re.sub(r'[a-z]$', '', c.split('(')[0]) for c in de_list} | {c.split('(')[0] for c in de_list}
out_rows = []
for code, (name, section, footnote) in de_list.items():
    a = article.get(code) or article.get(parent(code)) or {}
    klass = a.get('classes') or SECTION_CLASS.get(section, '')
    other = [n for n in (a.get('de', ''), a.get('en', '')) if n and n not in (name, en_list[code][0])]
    out_rows.append([code, name, en_list[code][0], klass, a.get('adi', ''), a.get('note', ''), '1' if footnote else '0', footnote, en_list[code][2], ' | '.join(dict.fromkeys(other))])
for code, a in article.items():
    if code not in de_list:
        out_rows.append([code, a['de'], a['en'], a['classes'], a['adi'], a['note'], '0' if code in listed_parents else '1', '', '', ''])

out_rows.sort(key=lambda r: (int(re.search(r'\d+', r[0]).group()), r[0]))
with open(out, 'w', encoding='utf-8', newline='\n') as f:
    for r in out_rows:
        f.write('\t'.join(r) + '\n')
print(len(de_list), 'on the list,', len(out_rows), 'rows,', sum(1 for r in out_rows if r[6] == '1'), 'struck')
print('on the list, not in the article:', [c for c in de_list if c not in article])
print('footnotes:', [(r[0], r[7], r[8]) for r in out_rows if r[7]])
print('listed but the article says not permitted:', [(r[0], r[5]) for r in out_rows if r[6] == '0' and re.search(r'nicht (mehr )?zugelassen|verboten', r[5])])
print('struck, the note says otherwise?', [(r[0], r[1], r[5][:60]) for r in out_rows if r[6] == '1' and r[5] and not re.search(r'nicht|verboten', r[5])])
print('no class read from:', sorted(unknown))
print('empty names:', [r[0] for r in out_rows if not r[1]])

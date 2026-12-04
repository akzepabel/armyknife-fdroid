"""build_binsch_signs.py ANLAGE7_HTML binsch_signs.tsv: the inland waterway signs (Schifffahrtszeichen) of the
Binnenschifffahrtsstraßen-Ordnung, Anlage 7, Abschnitt I, as gesetze-im-internet.de prints it
(https://www.gesetze-im-internet.de/binschstro_2012/anlage_7.html, saved as it comes, ISO-8859-1). An official
work (§ 5 UrhG), quoted word for word.

binsch_signs.tsv, one row per sign or variant (B.2 a) and b) are two rows):

  id  code  group  meaning  references  pictures

id is the code, with the variant's letter (B.2a) or number (E.9-2) where one code has several; group is A–E;
references are the "(§ …)" the sign belongs to; pictures are the official image names (j0001_0323_ab1), ";" between
several (A.1: board, lights, flags), each with its own caption after "=" where the text gives one.

Two corrections of the source, both checked against BGBl. I 2012 p. 1666: the web text prints E.9's corrected
pictures and captions a second time under E.5.9, which has no wording of its own (left out), and keeps E.9's earlier
pictures; E.9 takes the corrected ones (j1666-1_0050/60/70).
"""
import html, re, sys

SRC, OUT = sys.argv[1:3]
raw = open(SRC, encoding='iso-8859-1').read()
t = re.sub(r'<img[^>]*src="\.\./normengrafiken/[^"]*/([^"/]+)\.jpg"[^>]*>', r' [IMG \1] ', raw)
t = re.sub(r'<br\s*/?>|</p>|</tr>|</dd>|</dt>', '\n', t)
t = html.unescape(re.sub(r'<[^>]+>', '', t)).replace('\xa0', ' ')
t = t[t.index('A.Verbotszeichen'):t.rindex('Abschnitt II')]

CODE = re.compile(r'^([A-E]\.\d+(?:\.\d+)?[a-z]?)(?=[A-ZÄÖÜa-z(„]|\s*$)(.*)$')
entries, cur = [], None
for line in (l.strip() for l in t.split('\n')):
    if not line:
        continue
    m = CODE.match(line)
    if m and not m.group(2).startswith('hne Inhalt'):
        cur = {'code': m.group(1), 'lines': [m.group(2).strip()]}
        entries.append(cur)
    elif m:
        cur = None  # "E.12ohne Inhalt"
    elif cur:
        cur['lines'].append(line)


def clean(s):
    s = re.sub(r'\s*\[IMG [^\]]+\]\s*', ' ', s)
    s = re.sub(r'\s+', ' ', s).strip()
    # group headings that follow a sign's last line
    return re.sub(r'\s*[B-E]\.(Gebotszeichen|Zeichen für Einschränkungen|Empfehlende Zeichen|Hinweiszeichen)$', '', s)


def refs_of(s):
    return '; '.join(r.strip() for r in re.findall(r'\((§[^)]*)\)', s))


def drop_refs(s):
    return re.sub(r'\s*\(§[^)]*\)', '', s).strip()


rows = []
corrected_e9 = None
for e in entries:
    code, text = e['code'], '\n'.join(e['lines'])
    pics = re.findall(r'\[IMG ([^\]]+)\]', text)
    if code in ('A.19',) or not pics:
        continue
    if code == 'E.5.9':
        corrected_e9 = pics
        continue
    # "a)… b)…" variants, each with its own text and pictures
    parts = re.split(r'(?:^|\n)\s*([a-c])\)', text)
    if len(parts) > 2 and code != 'D.1':
        for letter, body in zip(parts[1::2], parts[2::2]):
            p = re.findall(r'\[IMG ([^\]]+)\]', body)
            rows.append([code + letter, code, code[0], drop_refs(clean(body)), refs_of(body), ';'.join(p)])
        continue
    if code == 'D.1':
        head = clean(parts[0])
        for letter, body in zip(parts[1::2], parts[2::2]):
            p = re.findall(r'\[IMG ([^\]]+)\]', body)
            rows.append([code + letter, code, 'D', head + ' ' + drop_refs(clean(body)), refs_of(body), ';'.join(p)])
        continue
    if code in ('E.9', 'E.10'):
        # one picture per sentence, no letters
        for i, (sentence, pic) in enumerate(re.findall(r'(Die benutzte .*?\(§[^)]*\))\s*\[IMG ([^\]]+)\]', text, re.S), 1):
            rows.append([f'{code}-{i}', code, 'E', drop_refs(clean(sentence)), refs_of(sentence), pic])
        continue
    if code == 'A.1':
        captions = re.findall(r'(entweder Tafel|oder rote Lichter|oder rote Flaggen)\s*\[IMG ([^\]]+)\]', text)
        head = text.split('\n')[0] + ' ' + text.split('\n')[1]
        note = clean(text[text.rindex(']') + 1:])
        rows.append([code, code, 'A', clean(head) + ('. ' + note if note else ''), refs_of(text),
                     ';'.join(f'{p}={c.replace("entweder ", "").replace("oder ", "")}' for c, p in captions)])
        continue
    rows.append([code if code != 'E.8' or not any(r[0] == 'E.8' for r in rows) else 'E.8-2', code, code[0],
                 drop_refs(clean(re.sub(r'^mit einer zusätz- lichen recht- eckigen weißen Tafel', '', clean(text)))), refs_of(text), ';'.join(pics)])

# "wie vor": the same as the row before
for prev, r in zip(rows, rows[1:]):
    if r[3] == 'wie vor':
        r[3], r[4] = prev[3], r[4] or prev[4]

if corrected_e9:
    e9 = [r for r in rows if r[1] == 'E.9']
    assert len(e9) == len(corrected_e9) == 3
    for r, p in zip(e9, corrected_e9):
        r[5] = p

with open(OUT, 'w', encoding='utf-8') as f:
    for r in rows:
        f.write('\t'.join(r) + '\n')
print(len(rows), 'signs')

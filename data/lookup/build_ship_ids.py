"""build_ship_ids.py DIR NAMES_TSV ship_ids.tsv: the country tables behind ship identities, from English Wikipedia
(CC BY-SA 4.0, credited in the app), each article saved by wiki_fetch.py into DIR:

  MID.json   "Maritime identification digits": the three digits after which an MMSI names its country
  ITU.json   "ITU prefix": the international call sign series (RR Appendix 42), which ship call signs begin with
  ENI.json   "ENI number": the first three digits of the European vessel number and their authority

NAMES_TSV is `java CountryNames.java` (ISO → English name). ship_ids.tsv, one row each:

  mid  211         DE  Germany
  call DA  DR      DE  Germany          (first and last series of the range; one to four characters)
  eni  040 059     DE  Germany

Every name without an ISO code is printed (international organisations keep an empty one).
"""
import json, os, re, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from country_alias import ALIAS

DIR, NAMES, OUT = sys.argv[1:4]
iso = {name: code for code, name in (l.rstrip('\n').split('\t') for l in open(NAMES, encoding='utf-8'))}
missing = set()


def text(name):
    return json.load(open(os.path.join(DIR, name + '.json')))['text']


def plain(s):
    s = re.sub(r'<ref[^>]*/>', '', s)
    s = re.sub(r'<ref.*?</ref>', '', s, flags=re.S)
    s = re.sub(r'<[^>]+>', '', s)
    s = re.sub(r'\{\{flag\|([^|}]+)\|name=([^}]+)\}\}', r'\1', s)
    s = re.sub(r'\{\{flag\|([^|}]+)\}\}?', r'\1', s)
    s = re.sub(r'\{\{[^}]*\}\}', '', s)
    s = re.sub(r'\[\[(?:[^|\]]*\|)?([^\]]*)\]\]', r'\1', s)
    return ' '.join(s.replace("''", '').replace('&ndash;', '–').replace('&nbsp;', ' ').split())


def code(name):
    if name in ALIAS:
        return ALIAS[name]
    if name in iso:
        return iso[name]
    missing.add(name)
    return ''


rows = []

# MIDs: "| {{flag|Germany}}" then "| 211; 218"
t = text('MID')
t = t[t.index('{|'):t.index('\n|}', t.index('{|'))]
for row in re.split(r'\n\|-[^\n]*', t)[1:]:
    cells = [c[1:].strip() for c in row.strip('\n').split('\n') if c.startswith('|')]
    if len(cells) < 2:
        continue
    raw = cells[0]
    # the country the flag names (its link), not what follows it in brackets
    m = re.match(r'\{\{flag\|([^|}]+)', raw)
    name = m.group(1).strip() if m else plain(re.sub(r'\(.*\)', '', raw))
    for mid in re.findall(r'\b[2-7]\d\d\b', cells[1]):
        rows.append(('mid', mid, '', code(name), name))

# call sign series: "| DA&ndash;DR" then "| [[Germany]]"
t = text('ITU')
start = t.index('! Call Sign Series')
t = t[start:t.index('\n|}', start)]
for row in re.split(r'\n\|-[^\n]*', t)[1:]:
    cells = [c[1:].strip() for c in row.strip('\n').split('\n') if c.startswith('|')]
    if len(cells) < 2:
        continue
    series = plain(cells[0])
    m = re.match(r'\[\[(?:[^|\]]*\|)?([^\]]*)\]\]', cells[1].strip("' "))
    name = m.group(1) if m else plain(cells[1])
    inner = re.search(r'\(([^)]*)\)', series)
    parts = inner.group(1).split(',') if inner else [series]
    for part in parts:
        ends = [e.strip() for e in re.split(r'[–-]', part.strip())]
        if not all(re.fullmatch(r'[A-Z0-9]{1,4}', e) for e in ends):
            print('call series not read:', series, name)
            continue
        rows.append(('call', ends[0], ends[-1], code(name), name))

# corrections from ITU's own table (www.itu.int/gladapp/Allocation/CallSigns, checked 13 Nov 2026), where the
# article leaves a series out
rows.append(('call', 'STA', 'STZ', code('Sudan'), 'Sudan'))

# ENI: "* 040 – 059 [[Germany]]"
for m in re.finditer(r'^\* (\d{3}) – (\d{3}) (.*)$', text('ENI'), re.M):
    lo, hi, rest = m.groups()
    name = plain(rest)
    if name.startswith('Reserved'):
        continue
    if '[[' not in rest:
        print('eni not a country:', lo, hi, name[:40])
        continue
    rows.append(('eni', lo, hi, code(name), name))

rows = list(dict.fromkeys(rows))
with open(OUT, 'w', encoding='utf-8') as f:
    for r in rows:
        f.write('\t'.join(r) + '\n')
print(sum(r[0] == 'mid' for r in rows), 'MIDs,', sum(r[0] == 'call' for r in rows), 'call sign series,', sum(r[0] == 'eni' for r in rows), 'ENI ranges')
if missing:
    print('no ISO code:', ', '.join(sorted(missing)))

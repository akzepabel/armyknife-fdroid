"""build_un.py WIKI_DIR hazard.tsv un.tsv: the UN numbers on the lower half of the orange plates, with their usual hazard number.

Rows: UN number, class, hazard number ("" for none, e.g. class 1, or several), German name, English name.
Sources (CC BY-SA 4.0, credited in the app): German Wikipedia "Liste der UN-Nummern" (number, hazard number, class,
name) saved as WIKI_DIR/de.wiki, and English Wikipedia "List of UN numbers 0001 to 0100" … "3501 to 3600" (number,
class, name) as WIKI_DIR/en_0001.wiki … en_3501.wiki (`index.php?title=…&action=raw`). A number in both gets both
names; one only in the English lists gets its English name for both. Numbers no longer in use are left out, and so
are 8000 and up (North American and other numbers, not UN ones). A hazard number the ADR list (hazard.tsv, from
build_hazard.py) doesn't have is dropped and printed: the Wikipedia tables have a few stale ones.
"""
import glob, os, re, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import wikitable as w

D, HAZARD, OUT = sys.argv[1], sys.argv[2], sys.argv[3]
ADR = {l.split('\t')[0] for l in open(HAZARD, encoding='utf-8')}
# Where the Wikipedia list still has a number the ADR dropped: the hazard number from Table A, column (20), of the ADR 2025
# (Band I, Swiss German translation, astra.admin.ch). Uranium hexafluoride: 768 (radioactive, toxic, corrosive), no longer 78.
ADR_FIXES = {'2977': '768', '2978': '768'}


def clean(s):
    s = re.sub(r'\s*\[\d+\]|[†‡*]+$', '', s)  # footnote marks
    return re.sub(r'\s+', ' ', s).strip(' ,;')


de = {}  # number → list of (class, hazard, name); a number can stand for several entries
for h, rows in w.tables(open(f'{D}/de.wiki', encoding='utf-8').read()):
    for r in rows:
        if len(r) >= 4 and re.fullmatch(r'\d{4}', r[0].strip()):
            hazard = r[1].strip()
            hazard = '' if hazard in ('–', '-', '—', '') else hazard.replace(' ', '')
            stale = [x for x in hazard.split('+') if x and x not in ADR]
            if stale:
                print('  not an ADR hazard number:', r[0], '+'.join(stale))
            hazard = '+'.join(x for x in hazard.split('+') if x in ADR)
            hazard = ADR_FIXES.get(r[0].strip(), hazard)
            de.setdefault(r[0].strip(), []).append((r[2].strip(), hazard, clean(r[3])))

en = {}
for path in sorted(glob.glob(f'{D}/en_*.wiki')):
    for h, rows in w.tables(open(path, encoding='utf-8').read()):
        for r in rows:
            m = re.fullmatch(r'UN\s*(\d{4})', r[0].strip()) if r else None
            if m and len(r) >= 3 and 'no longer in use' not in r[2] and r[1].strip() != '?':
                en.setdefault(m.group(1), []).append((r[1].strip(), clean(r[2])))

rows = []
for num in sorted(n for n in set(de) | set(en) if int(n) < 8000):
    names_en = [n for _, n in en.get(num, [])]
    if num in de:
        for i, (cls, hazard, name) in enumerate(de[num]):
            rows.append((num, cls, hazard, name, names_en[min(i, len(names_en) - 1)] if names_en else name))
    else:
        for cls, name in en[num]:
            rows.append((num, cls, '', name, name))
with open(OUT, 'w', encoding='utf-8') as f:
    for r in rows:
        f.write('\t'.join(r) + '\n')
print(len(rows), 'rows,', len(set(r[0] for r in rows)), 'numbers;', len(de), 'German,', len(en), 'English,',
      len(set(en) - set(de)), 'only English,', len(set(de) - set(en)), 'only German')

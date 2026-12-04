"""build_marks.py WIKI_JSON NAMES_TSV marks.tsv: aircraft nationality marks (registration prefixes) from English
Wikipedia's "List of aircraft registration prefixes" (CC BY-SA 4.0, credited in the app), its "Current allocations"
table, saved by wiki_fetch.py (key MARKS); NAMES_TSV is `java CountryNames.java` (ISO → English name).

marks.tsv: ISO (empty for a region without one), the English name as the list has it, the prefix (D, HB, VP-A), then
the list's lines for it as they stand (D-EAAA to D-EZZZ (single-engine aircraft up to 2 t MTOW)), one per column.
Every name that isn't matched to an ISO code is printed.
"""
import json, os, re, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

SRC, NAMES, OUT = sys.argv[1:4]
text = json.load(open(SRC))['text']
iso = {name: code for code, name in (l.rstrip('\n').split('\t') for l in open(NAMES, encoding='utf-8'))}
from country_alias import ALIAS


def strip_template(s, name):
    """Removes every {{name…}} (any nesting inside)."""
    out, i = [], 0
    pat = re.compile(r'\{\{\s*' + name + r'\b', re.I)
    while True:
        m = pat.search(s, i)
        if not m:
            return ''.join(out) + s[i:]
        out.append(s[i:m.start()])
        depth, j = 0, m.start()
        while j < len(s):
            if s.startswith('{{', j):
                depth, j = depth + 1, j + 2
            elif s.startswith('}}', j):
                depth, j = depth - 1, j + 2
                if depth == 0:
                    break
            else:
                j += 1
        i = j


def unwrap(s, name):
    """{{name|…|content}} → a new line with the content (the last parameter; footnotes and plain lists)."""
    while True:
        m = re.search(r'\{\{\s*' + name + r'\s*\|', s, re.I)
        if not m:
            return s
        depth, j, bars = 1, m.end(), [m.end()]
        while j < len(s) and depth:
            if s.startswith('{{', j) or s.startswith('[[', j):
                depth, j = depth + 1, j + 2
            elif s.startswith('}}', j) or s.startswith(']]', j):
                depth, j = depth - 1, j + 2
            else:
                if s[j] == '|' and depth == 1:
                    bars.append(j + 1)
                j += 1
        inner = s[m.end():j - 2]
        params = [p for p in re.split(r'\|(?![^{]*\}\})(?![^\[]*\]\])', inner)]
        content = next((p for p in reversed(params) if not re.match(r'\s*\w+\s*=', p)), '')
        s = s[:m.start()] + '\n' + content + '\n' + s[j:]


def convert(m):
    p = [x.strip() for x in m.group(1).split('|')]
    if len(p) >= 4 and p[1] in ('-', 'to', '–'):
        return f'{p[0]}–{p[2]} {p[3]}'
    return f'{p[0]} {p[1]}'


def plain(s):
    s = re.sub(r'<ref[^>]*/>', '', s)
    s = re.sub(r'<ref.*?</ref>', '', s, flags=re.S)
    s = re.sub(r'<br\s*/?>', '\n', s)
    s = re.sub(r'<[^>]+>', '', s)
    s = re.sub(r'\{\{[Cc]onvert\|([^}]*)\}\}', convert, s)
    s = re.sub(r"\{\{(?:lang|nowrap)\|(?:[a-z-]+\|)?([^}|]*)[^}]*\}\}", r'\1', s)
    for t in ('anchor', 'Citation needed', 'cn', 'Clarify', 'Dubious', 'update', 'when', 'Failed verification', 'flagicon', 'flag'):
        s = strip_template(s, t)
    s = re.sub(r'\[\[(?:File|Image):[^\]]*\]\]', '', s)
    s = re.sub(r'\[\[(?:[^|\]]*\|)?([^\]]*)\]\]', r'\1', s)
    s = re.sub(r'\[https?://\S+ ([^\]]*)\]', r'\1', s)
    return s.replace("'''", '').replace("''", '').replace('&nbsp;', ' ').replace('&ndash;', '–')


start = text.index('=== Current allocations ===')
table = text[text.index('{|', start):text.index('\n|}', start)]
rows = re.split(r'\n\|-[^\n]*', table)[1:]
out, unmatched, country, left = [], [], None, 0
for row in rows:
    row = unwrap(unwrap(row, 'efn'), 'plainlist')
    # cells: a line starting with "|" opens one, "||" splits; other lines continue the last
    cells = []
    for line in row.strip('\n').split('\n'):
        if line.startswith('|'):
            cells += line[1:].split('||')
        elif cells:
            cells[-1] += '\n' + line
    if not cells:
        continue
    # a country's cell spans as many rows as it has prefixes; rows below it start with the prefix
    if left > 0:
        left -= 1
    else:
        span = re.match(r'\s*rowspan\s*=\s*"?(\d+)', cells[0])
        left = int(span.group(1)) - 1 if span else 0
        country = ' '.join(plain(re.sub(r'^[^|\[{]*=[^|]*\|', '', cells[0])).split())
        cells = cells[1:]
    cells = [re.sub(r'^\s*(?:(?:rowspan|colspan|scope|style|class)\s*=\s*"?[^"|]*"?\s*)+\|', '', c) for c in cells]
    if not cells:
        continue
    if not country:
        continue
    head = ' '.join(plain(cells[0]).split())
    # one mark, or several sharing a row ("EI, EJ")
    m = re.match(r'([A-Z0-9]{1,4}(?:-[A-Z0-9])?(?:,\s*[A-Z0-9]{1,4}(?:-[A-Z0-9])?)*)\b\s*(.*)', head)
    if not m:
        print('no prefix:', country, head[:60])
        continue
    prefixes, rest = m.groups()
    lines = [rest] if rest else []
    for c in cells[1:]:
        for l in plain(c).split('\n'):
            l = ' '.join(l.strip().lstrip('*').split())
            if l and l not in ('}}',):
                lines.append(l)
    code = ALIAS[country] if country in ALIAS else iso.get(country, '')
    if not code and country not in ALIAS:
        unmatched.append(country)
    for prefix in re.split(r',\s*', prefixes):
        out.append([code, country, prefix] + lines)

# marks ICAO's list (Supplement to Annex 7, June 2025) has and the article's current table doesn't; checked with
# check_official.py. ICAO gives no ranges, so they come without lines.
for code, country, prefix in [('CD', 'Congo, Democratic Republic of', '9Q'), ('JE', 'Jersey', 'ZJ'),
                              ('PW', 'Palau', 'T8'), ('VN', 'Vietnam', 'XV')]:
    if not any(r[2] == prefix for r in out):
        out.append([code, country, prefix])
with open(OUT, 'w', encoding='utf-8') as f:
    for r in out:
        f.write('\t'.join(r) + '\n')
print(len(out), 'marks')
if unmatched:
    print('no ISO code:', ', '.join(sorted(set(unmatched))))

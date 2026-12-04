"""Parse the KBA plate list PDF (two columns of current codes, then the expiring ones) into TSV."""
import re, subprocess, sys
pdf, out = sys.argv[1], sys.argv[2]

def col(page, x, w):
    return subprocess.run(['pdftotext', '-f', str(page), '-l', str(page), '-r', '72', '-x', str(x), '-y', '0', '-W', str(w), '-H', '842', '-layout', pdf, '-'],
                          capture_output=True, text=True, check=True).stdout.splitlines()

CODE = re.compile(r'^([A-ZÄÖÜ]{1,3})\s{2,}(\S.*)$')
FOOT = re.compile(r'\s*\d\)|\s*\b[ab]\)')

def entries(lines):
    # The right column is indented; a code starts at the column's smallest indent.
    ind = [len(l) - len(l.lstrip()) for l in lines if CODE.match(l.strip())]
    base = min(ind) if ind else 0
    rows = []
    for ln in lines:
        s = ln.rstrip()
        indent = len(s) - len(s.lstrip())
        m = CODE.match(s.strip()) if s.strip() and indent == base else None
        if m:
            rows.append([m.group(1), m.group(2)])
        elif rows and s.strip() and indent > base and not s.strip()[0].isdigit():
            rows[-1][1] += ' ' + s.strip()
        elif not s.strip() or s.strip().startswith(('Unter', 'scheidungs', 'zeichen')):
            continue
    return rows

current = []
for page in range(3, 12):
    for x, w in ((0, 290), (290, 305)):
        lines = col(page, x, w)
        # stop at the footnote legend
        cut = next((i for i, l in enumerate(lines) if re.match(r'^\s*1\)\s*$', l)), len(lines))
        current += entries(lines[:cut])

rows = {}
for code, text in current:
    text = re.sub(r'\s+', ' ', text)
    note = ''
    if 'auslaufend' in text:
        text, note = text.split('auslaufend', 1)
        note = 'auslaufend' + note
    places = [FOOT.sub('', p).strip() for p in text.split('),')]
    place = re.sub(r'\s*\d\)', '', text).strip().rstrip(',')
    place = re.sub(r'\s*\b[ab]\)', '', place).strip()
    rows[code] = ('current', place, note.strip())

# Expiring codes: code, former district, handled by
exp = subprocess.run(['pdftotext', '-f', '12', '-l', '13', '-layout', pdf, '-'], capture_output=True, text=True).stdout.splitlines()
last = None
for ln in exp:
    m = re.match(r'^([A-ZÄÖÜ]{1,3})\s{2,}(.+?)\s{2,}(\S.*)$', ln.strip())
    if m and not ln.startswith(' '):
        last = m.group(1)
        if last in rows and rows[last][0] == 'current':
            rows[last + '*'] = ('expiring', m.group(2).strip(), m.group(3).strip())
        else:
            rows[last] = ('expiring', m.group(2).strip(), m.group(3).strip())
    elif last and ln.strip() and ln.startswith(' ') and not re.match(r'^\s*\d+\s*$', ln):
        k = last + '*' if last + '*' in rows else last
        st, a, b = rows[k]
        parts = re.split(r'\s{2,}', ln.strip())
        rows[k] = (st, a + ' ' + parts[0], b) if len(parts) == 1 else (st, a + ' ' + parts[0], b + ' ' + parts[1])

with open(out, 'w') as f:
    for k in sorted(rows):
        st, a, b = rows[k]
        f.write('\t'.join([k, st, a, b]) + '\n')
print(len([r for r in rows.values() if r[0] == 'current']), 'current,', len([r for r in rows.values() if r[0] == 'expiring']), 'expiring')

import csv, glob, re, os, sys
D = os.path.join(os.path.dirname(__file__), '..', 'glm')
for f in glob.glob(os.path.join(D, 'picks_*.tsv')):
    rows = []
    for r in csv.DictReader(open(f), delimiter='\t'):
        s = (r.get('section') or '').strip()
        if re.fullmatch(r'\d+', s) or not s: rows.append(r); continue
        for m in re.finditer(r'(\d+):\[?([^;\]]+)\]?', r['select']):
            rows.append(dict(r, section=m.group(1), select=m.group(2).strip()))
    out = os.path.join(D, 'norm_' + os.path.basename(f)[6:])
    w = csv.DictWriter(open(out, 'w'), fieldnames=list(rows[0].keys()), delimiter='\t', extrasaction='ignore'); w.writeheader(); w.writerows(rows)
    print(out, len(rows))

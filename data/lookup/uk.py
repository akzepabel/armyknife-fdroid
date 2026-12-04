"""DVLA memory tags (INF104, pages 5-6) → TSV: tag, DVLA office, region."""
import re, sys
lines = open(sys.argv[1]).read().splitlines()
start = next(i for i, l in enumerate(lines) if 'DVLA memory tag identifier' in l) + 1
end = next(i for i, l in enumerate(lines) if 'We will not use I, Q or Z' in l)
LET = [c for c in 'ABCDEFGHJKLMNOPRSTUVWXY']  # no I, Q, Z
REGION = {'A': 'Anglia', 'B': 'Birmingham', 'C': 'Cymru (Wales)', 'D': 'Deeside to Shrewsbury', 'E': 'Essex', 'F': 'Forest & Fens', 'G': 'Garden of England',
          'H': 'Hampshire & Dorset', 'K': '', 'L': 'London', 'M': 'Manchester & Merseyside', 'N': 'North', 'O': 'Oxford', 'P': 'Preston', 'R': 'Reading',
          'S': 'Scotland', 'V': 'Severn Valley', 'W': 'West of England', 'Y': 'Yorkshire'}
rows, office = [], None
for l in lines[start:end]:
    if not l.strip() or l.strip().startswith('('): continue
    # office name sits around columns 24-42, tags from column 43
    off, tags = l[24:43].strip(), l[43:].strip()
    if off: office = off
    rng = re.match(r'^([A-Z])A\s*–\s*\1Y', tags)
    found = re.findall(r'\b[A-Z]{2}\b', tags)
    if rng: found = [rng.group(1) + c for c in LET]
    for t in found:
        rows.append((t, office, REGION[t[0]]))
with open(sys.argv[2], 'w') as f:
    for t, o, r in rows: f.write(f'{t}\t{o}\t{r}\n')
print(len(rows), 'tags')

"""build_aircraft.py aircraft.wiki aircraft.tsv: aircraft type designators from English Wikipedia (CC BY-SA 4.0).

aircraft.wiki is "List of aircraft type designators" (index.php?title=…&action=raw). Out: ICAO code, IATA code
(empty when the list has none), model, one row per pair, by ICAO code.
"""
import re, sys

src, out = sys.argv[1:3]


def plain(s):
    s = re.sub(r'<ref[^>]*/>|<ref.*?</ref>', '', s)
    s = re.sub(r'\{\{(?:n/a|cn)[^}]*\}\}', '', s)
    s = re.sub(r'\[\[(?:[^|\]]*\|)?([^\]]*)\]\]', r'\1', s)
    return ' '.join(s.replace("''", '').split())


rows = set()
for line in open(src, encoding='utf-8'):
    if not line.startswith('|') or line.startswith(('|-', '|+', '|}')):
        continue
    cells = [plain(c) for c in line[1:].split('||')]
    if len(cells) != 3:
        continue
    icao, iata, model = cells
    if not re.fullmatch(r'[A-Z0-9]{2,4}', icao) or not model:
        continue
    rows.add((icao, iata if re.fullmatch(r'[A-Z0-9]{3}', iata) else '', model))
with open(out, 'w', encoding='utf-8') as f:
    for r in sorted(rows):
        f.write('\t'.join(r) + '\n')
print(len(rows), 'aircraft types')

"""build_airlines.py wikidata.tsv airlines.tsv: airlines with their codes from Wikidata (CC0).

wikidata.tsv is the query service's TSV answer to airlines.rq (airlines with an IATA or ICAO airline designator and no
end date; the User-Agent "ArmyKnifeDataBuild/1.0 (build script)" gets through its rate limit). Out: IATA codes, ICAO
codes (each space-separated), English name, German name where it differs, callsigns (";"), ISO countries, Wikipedia
languages (how well known it is: the app lists the best known first when airlines share a code), by name.
"""
import re, sys

src, out = sys.argv[1:3]


def value(s):
    m = re.fullmatch(r'"(.*)"(?:@\w+)?(?:\^\^<[^>]*>)?', s)
    return (m.group(1) if m else s).replace('\\"', '"').strip()


rows = []
lines = open(src, encoding='utf-8').read().splitlines()
for line in lines[1:]:
    f = [value(c) for c in line.split('\t')]
    if len(f) < 8:
        continue
    _, en, de, iatas, icaos, calls, isos, n = f[:8]
    name = en or de
    iata = ' '.join(c for c in iatas.split() if re.fullmatch(r'[A-Z0-9]{2}', c) and not c.isdigit())
    icao = ' '.join(c for c in icaos.split() if re.fullmatch(r'[A-Z]{3}', c))
    if not name or not (iata or icao) or re.fullmatch(r'Q\d+', name):
        continue
    calls = ';'.join(c.strip().upper() for c in calls.split(';') if c.strip())
    rows.append((iata, icao, name, de if de and de != name else '', calls, isos, n or '0'))
rows.sort(key=lambda r: r[2].lower())
with open(out, 'w', encoding='utf-8') as f:
    for r in rows:
        f.write('\t'.join(' '.join(c.replace('\t', ' ').split()) for c in r) + '\n')
print(len(rows), 'airlines')

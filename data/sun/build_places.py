"""Builds places.tsv for the Sun tool: every place over 15,000 inhabitants, biggest first.

Sources (GeoNames, CC BY 4.0, credited in the app): cities15000.txt, admin1CodesASCII.txt,
countryInfo.txt (each country's main language) and alternateNamesV2.txt (names by language).
First line: "#zones" and the time zones, tab-separated; rows refer to them by index.
Second line: "#states" and the states, "English|German" where the German name differs.
Rows: geonameid, English name, German name (if different), local name (country's language, Latin
script, if different), state index, country ISO, lat, lon (2 decimals), zone index, population.
"""
import re, sys
from collections import defaultdict

D, OUT = sys.argv[1], sys.argv[2]
LATIN = re.compile(r"^[A-Za-zÀ-ɏḀ-ỿ'’ .\-]+$")

towns = []
for line in open(f'{D}/cities15000.txt', encoding='utf-8'):
    f = line.rstrip('\n').split('\t')
    if f[17] and f[7] != 'PPLX':  # not the sections of a city (Moscow's districts, Vienna's Bezirke)
        towns.append(f)
ids = {f[0] for f in towns}

states = {}
for line in open(f'{D}/admin1CodesASCII.txt', encoding='utf-8'):
    code, name, _, gid = line.rstrip('\n').split('\t')
    states[code] = (name, gid)
ids |= {gid for _, gid in states.values()}

language = {}
for line in open(f'{D}/countryInfo.txt', encoding='utf-8'):
    if line.startswith('#'):
        continue
    f = line.rstrip('\n').split('\t')
    language[f[0]] = f[15].split(',')[0].split('-')[0] if len(f) > 15 and f[15] else ''

# names by (geonameid, language): preferred first, never colloquial or historic
names = defaultdict(list)
for line in open(f'{D}/alternateNamesV2.txt', encoding='utf-8'):
    f = line.rstrip('\n').split('\t')
    if f[1] not in ids or not f[2] or (len(f) > 7 and (f[6] == '1' or f[7] == '1')):
        continue
    names[(f[1], f[2])].append((0 if f[4] == '1' else 1, 1 if f[5] == '1' else 0, f[3]))


def best(gid, lang, short=False):
    # a town by its preferred name; a state by its short one ("Shanghai", not "Regierungsunmittelbare Stadt Shanghai")
    c = sorted(names.get((gid, lang), []), key=(lambda n: (-n[1], n[0])) if short else None)
    return c[0][2] if c else ''


rows = []
for f in towns:
    gid, name, lat, lon, cc, admin1, pop, zone = f[0], f[1], f[4], f[5], f[8], f[10], int(f[14] or 0), f[17]
    en = best(gid, 'en') or name
    de = best(gid, 'de')
    local = best(gid, language.get(cc, ''))
    local = local if local and LATIN.match(local) else ''
    state_en, state_gid = states.get(f'{cc}.{admin1}', ('', ''))
    state_de = best(state_gid, 'de', short=True) if state_gid else ''
    rows.append((pop, gid, en, de if de != en else '', local if local not in (en, de) else '',
                 state_en, state_de if state_de != state_en else '', cc, float(lat), float(lon), zone))

rows.sort(key=lambda r: -r[0])
zones = sorted({r[10] for r in rows})
zi = {z: i for i, z in enumerate(zones)}
state_list = sorted({(r[5], r[6]) for r in rows})
si = {s: i for i, s in enumerate(state_list)}
with open(OUT, 'w', encoding='utf-8') as out:
    out.write('#zones\t' + '\t'.join(zones) + '\n')
    out.write('#states\t' + '\t'.join(en + ('|' + de if de else '') for en, de in state_list) + '\n')
    for pop, gid, en, de, local, s_en, s_de, cc, lat, lon, zone in rows:
        out.write('\t'.join([gid, en, de, local, str(si[(s_en, s_de)]), cc, f'{lat:.2f}', f'{lon:.2f}', str(zi[zone]), str(pop)]) + '\n')
print(len(rows), 'places,', len(zones), 'zones')

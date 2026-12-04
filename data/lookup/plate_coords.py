"""Adds approximate coordinates to plates.tsv (two more columns: lat, lon; empty when unknown).

Source: the GeoNames country dumps (CC BY 4.0) for the plate countries, in DIR/countries/<ISO>.txt.
Each code's place is looked up in its country: the place itself, then cleaned-up variants (no
"Landkreis", no bracketed remarks, either half of "Fribourg / Freiburg"), then the district named in
its region. A name that reads like a district prefers the administrative area; else the biggest town.
"""
import re, sys, unicodedata
from collections import defaultdict

DIR, PLATES = sys.argv[1], sys.argv[2]
SIGN_ISO = {'D': 'DE', 'A': 'AT', 'CH': 'CH', 'AL': 'AL', 'BG': 'BG', 'F': 'FR', 'GR': 'GR', 'HR': 'HR', 'I': 'IT',
            'IRL': 'IE', 'MD': 'MD', 'MNE': 'ME', 'NMK': 'MK', 'PL': 'PL', 'RKS': 'XK', 'RO': 'RO', 'SK': 'SK', 'SLO': 'SI',
            'SRB': 'RS', 'E': 'ES', 'CZ': 'CZ', 'UK': 'GB'}
DISTRICT = re.compile(r'kreis|powiat|okres|district|county|bezirk|département|provinc|region|kraj|okrug|opština|općina|judet|județ|nomos|land\b|kanton', re.I)
PREFIX = re.compile(r'^(Rajon|Autonomes Gebiet|Landkreis|Kreis|Stadt|Bezirk|Powiat|Region|Département|Provinz|Province of|County|Okres|Distrikt|Gemeinde|Stadtkreis|Regionalverband|Städteregion|Rhein-|Hansestadt|Universitätsstadt)\s+', re.I)


def fold(s):
    return ''.join(c for c in unicodedata.normalize('NFD', s) if not unicodedata.combining(c)).lower().strip()


index = {}


def load(iso):
    if iso in index:
        return index[iso]
    by = defaultdict(list)
    for line in open(f'{DIR}/countries/{iso}.txt', encoding='utf-8'):
        f = line.rstrip('\n').split('\t')
        if f[6] not in ('P', 'A'):
            continue
        entry = (f[6], f[7], int(f[14] or 0), float(f[4]), float(f[5]))
        names = {fold(f[1]), fold(f[2])} | {fold(a) for a in f[3].split(',') if a}
        for n in names:
            if n:
                by[n].append(entry)
    index[iso] = by
    return by


def variants(text):
    text = re.sub(r'\s*\([^)]*\)', '', text).strip()
    out = [text]
    for part in re.split(r'\s*/\s*|,\s*| – | bzw\. ', text):
        out.append(part)
    more = []
    for v in out:
        w = PREFIX.sub('', v)
        more += [w, re.sub(r'-?(Land|Umgebung|kreis)$', '', w), re.sub(r'^(Bad|Sankt|St\.)\s+', '', w),
                 re.sub(r'[- ](Stadt|okolie|vidiek|Okres|West|Ost|Nord|Süd|Riding)$', '', w)]
    seen, res = set(), []
    for v in out + more:
        v = v.strip(' -')
        if v and fold(v) not in seen:
            seen.add(fold(v))
            res.append(v)
    return res


def locate(iso, place, region):
    by = load(iso)
    tries = variants(place)
    if region:
        tries += variants(region.split(' · ')[0])
    for t in tries:
        hits = by.get(fold(t), [])
        if not hits:
            continue
        district = bool(DISTRICT.search(place)) or t != place
        admin = [h for h in hits if h[0] == 'A' and h[1] in ('ADM1', 'ADM2', 'ADM3', 'ADM4')]
        towns = sorted([h for h in hits if h[0] == 'P'], key=lambda h: -h[2])
        pick = (admin or towns) if district and admin else (towns or admin)
        if pick:
            return pick[0][3], pick[0][4]
    return None


rows = [l.rstrip('\n').split('\t') for l in open(PLATES, encoding='utf-8') if l.strip()]
found = defaultdict(lambda: [0, 0])
missing = defaultdict(list)
out = []
for r in rows:
    r = (r + [''] * 6)[:6]
    sign, code, place, region = r[0], r[1], r[2], r[3]
    iso = SIGN_ISO.get(sign)
    at = None
    if iso and not place.startswith('@') and region not in ('bundesweit', 'landesweit') and 'Diplomatisches' not in region and 'Organisation' not in region:
        at = locate(iso, place, region)
        found[sign][1] += 1
        if at:
            found[sign][0] += 1
        else:
            missing[sign].append(f'{code} {place}')
    out.append('\t'.join(r + ([f'{at[0]:.2f}', f'{at[1]:.2f}'] if at else ['', ''])))
open(PLATES, 'w', encoding='utf-8').write('\n'.join(out) + '\n')
for s, (a, b) in sorted(found.items()):
    print(f'{s:4} {a}/{b}', '; '.join(missing[s][:8]))

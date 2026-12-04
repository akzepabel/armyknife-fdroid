"""plate_areas.py DIR plates.tsv areas.bin areas.tsv: the areas behind plate codes, run after plate_coords.py.

Outlines:
- German districts from the BKG's VG2500 (© GeoBasis-DE / BKG, dl-de/by-2-0), DIR/bkg/vg2500/VG2500_KRS.shp
- French départements from IGN Admin Express via github.com/gregoiredavid/france-geojson (Licence Ouverte),
  DIR/dl/fr_dep.geojson plus DIR/dl/fr_97*.geojson for the overseas ones
- Austrian districts from Statistik Austria (CC BY 4.0), DIR/dl/at_bez.geojson
- Swiss cantons from swisstopo's swissBOUNDARIES3D (open use, source required), DIR/ch/*_KANTONSGEBIET.shp
- Italian provinces from ISTAT (CC BY 4.0), DIR/it/ProvCM*/ProvCM*_WGS84.shp; their inhabitants from ISTAT's
  POSAS, DIR/itpop/POSAS_*_it_Province.csv
- Turkish provinces, Ukrainian and Russian regions from Natural Earth (public domain), DIR/ne1/ne_10m_admin_1_states_provinces.shp,
  by their ISO 3166-2 code; Crimea and Sevastopol under Ukraine's codes
- Polish powiats from GUGiK's PRG (free to use), DIR/pl/A02_Granice_powiatow.shp
Which codes belong to a district, and each area's capital and facts, from Wikidata (wd_fetch.py). Needs pyshp and pyproj.

plates.tsv gets two more columns: the areas ("D:05570", several comma-separated) and the area's capital when it
isn't the code's own place. A code's lat/lon becomes its place inside its area: a French département's
préfecture; a German code's town where GeoNames has it inside the area, else the district's capital.

areas.bin, big-endian, per area: key (u8 length, UTF-8), flags (u8, 1 = overseas: not used to fit the country's
map), ring count (u16), per ring: point count (u16), the first point as lon, lat × 10^4 (i32 each), then each
next one as the difference (i16 each). Holes (a district-free city inside its district) are rings of their own,
drawn even-odd.

areas.tsv, the few facts shown with a code: key, name, capital, inhabitants (Wikidata; Italy's from ISTAT), km² (from
the outline), German and English Wikipedia article titles (Wikidata).
"""
import csv, glob, json, os, re, struct, sys, unicodedata, urllib.parse
import shapefile
from pyproj import Transformer

DIR, PLATES, OUT, FACTS = sys.argv[1:5]
TOLERANCE = 0.004  # degrees, about 300 m; the districts' smallest towns are a few km across


# Douglas–Peucker, as in data/sun/build_land.py
def simplify(pts, tol):
    if len(pts) < 3:
        return pts
    keep = [False] * len(pts)
    keep[0] = keep[-1] = True
    stack = [(0, len(pts) - 1)]
    while stack:
        a, b = stack.pop()
        (ax, ay), (bx, by) = pts[a], pts[b]
        dx, dy = bx - ax, by - ay
        n2 = dx * dx + dy * dy
        best, at = 0.0, -1
        for i in range(a + 1, b):
            px, py = pts[i]
            if n2 == 0:
                d = ((px - ax) ** 2 + (py - ay) ** 2) ** 0.5
            else:
                d = abs(dy * px - dx * py + bx * ay - by * ax) / n2 ** 0.5
            if d > best:
                best, at = d, i
        if best > tol:
            keep[at] = True
            stack += [(a, at), (at, b)]
    return [p for p, k in zip(pts, keep) if k]


def ring_area(r):
    return sum(x0 * y1 - x1 * y0 for (x0, y0), (x1, y1) in zip(r, r[1:] + r[:1])) / 2


def inside(pt, rings):
    """Even-odd over all rings, so a hole doesn't count."""
    x, y = pt
    hit = False
    for r in rings:
        for (x0, y0), (x1, y1) in zip(r, r[1:] + r[:1]):
            if (y0 > y) != (y1 > y) and x < x0 + (y - y0) * (x1 - x0) / (y1 - y0):
                hit = not hit
    return hit


def interior(rings):
    """A point well inside the area, even a ring around a city (a Polish land powiat): the middle of the widest
    stretch inside along a few lines across it."""
    big = max(rings, key=lambda r: abs(ring_area(r)))
    y0, y1 = min(y for _, y in big), max(y for _, y in big)
    best, at = -1, None
    for t in (0.5, 0.35, 0.65, 0.2, 0.8):
        y = y0 + (y1 - y0) * t
        xs = sorted(x0 + (y - y0_) * (x1 - x0) / (y1_ - y0_) for r in rings for (x0, y0_), (x1, y1_) in zip(r, r[1:] + r[:1])
                    if (y0_ > y) != (y1_ > y))
        for a, b in zip(xs[::2], xs[1::2]):
            if b - a > best:
                best, at = b - a, ((a + b) / 2, y)
    return at or centroid(rings)


def outline_km2(rings):
    """The area's size from its outline, for areas Wikidata has none for: rings inside an even number of others
    count, the others (holes) don't."""
    from pyproj import Geod
    geod = Geod(ellps='WGS84')
    total = 0.0
    for i, r in enumerate(rings):
        depth = sum(1 for j, o in enumerate(rings) if j != i and inside(r[0], [o]))
        a = abs(geod.polygon_area_perimeter([x for x, _ in r], [y for _, y in r])[0])
        total += a if depth % 2 == 0 else -a
    return total / 1e6


def centroid(rings):
    big = max(rings, key=lambda r: abs(ring_area(r)))
    return sum(x for x, _ in big) / len(big), sum(y for _, y in big) / len(big)


areas = {}  # key → (flags, rings)
report = []

# --- Germany: BKG VG2500 districts, UTM 32N → WGS84 ---
utm = Transformer.from_crs('EPSG:25832', 'EPSG:4326', always_xy=True)
krs = shapefile.Reader(f'{DIR}/bkg/vg2500/VG2500_KRS.shp')
kname, kbez = {}, {}
for rec, shp in zip(krs.records(), krs.shapes()):
    parts = list(shp.parts) + [len(shp.points)]
    rings = []
    for a, b in zip(parts, parts[1:]):
        lon, lat = utm.transform([p[0] for p in shp.points[a:b]], [p[1] for p in shp.points[a:b]])
        rings.append(list(zip(lon, lat)))
    areas.setdefault('D:' + rec['AGS'], (0, []))[1].extend(rings)
    kname[rec['AGS']] = rec['GEN']
    kbez[rec['AGS']] = rec['BEZ']

# --- France: départements ---
for f in json.load(open(f'{DIR}/dl/fr_dep.geojson'))['features']:
    g = f['geometry']
    polys = g['coordinates'] if g['type'] == 'MultiPolygon' else [g['coordinates']]
    areas['F:' + f['properties']['code']] = (0, [[tuple(c) for c in ring] for poly in polys for ring in poly])
for path in sorted(glob.glob(f'{DIR}/dl/fr_97*.geojson')):
    g = json.load(open(path))
    g = g['geometry'] if 'geometry' in g else g['features'][0]['geometry']
    polys = g['coordinates'] if g['type'] == 'MultiPolygon' else [g['coordinates']]
    areas['F:' + re.search(r'fr_(\d+)', path).group(1)] = (1, [[tuple(c) for c in ring] for poly in polys for ring in poly])


# --- Austria: political districts; Vienna whole (900), not its 23 Bezirke ---
at_name = {}
for f in json.load(open(f'{DIR}/dl/at_bez.geojson'))['features']:
    gid = f['properties']['g_id']
    if gid.startswith('9') and gid != '900':
        continue
    g = f['geometry']
    polys = g['coordinates'] if g['type'] == 'MultiPolygon' else [g['coordinates']]
    areas['A:' + gid] = (0, [[tuple(c) for c in ring] for poly in polys for ring in poly])
    at_name[gid] = f['properties']['g_name']


def shp_areas(path, key, crs=None, encoding='utf-8'):
    to = Transformer.from_crs(crs, 'EPSG:4326', always_xy=True) if crs else None
    for rec, shp in zip(*(lambda r: (r.records(), r.shapes()))(shapefile.Reader(path, encoding=encoding))):
        parts = list(shp.parts) + [len(shp.points)]
        for a, b in zip(parts, parts[1:]):
            xs, ys = [p[0] for p in shp.points[a:b]], [p[1] for p in shp.points[a:b]]
            if to:
                xs, ys = to.transform(xs, ys)
            areas.setdefault(key(rec), (0, []))[1].append(list(zip(xs, ys)))


# --- Switzerland: cantons by their number (BFS order) ---
CANTONS = 'ZH BE LU UR SZ OW NW GL ZG FR SO BS BL SH AR AI SG GR AG TG TI VD VS NE GE JU'.split()
shp_areas(glob.glob(f'{DIR}/ch/*_KANTONSGEBIET.shp')[0], lambda r: 'CH:' + CANTONS[r['KANTONSNUM'] - 1], 'EPSG:2056')
# --- Italy: provinces and metropolitan cities by their sigla, UTM 32N ---
shp_areas(glob.glob(f'{DIR}/it/ProvCM*/ProvCM*_WGS84.shp')[0], lambda r: 'I:' + r['SIGLA'], 'EPSG:32632', 'latin1')
# their inhabitants from ISTAT (POSAS, 1 January, CC BY 4.0) by province number; not Sardinia's, whose provinces
# changed after the file
it_people = {}
for path in glob.glob(f'{DIR}/itpop/POSAS_*_it_Province.csv')[:1]:
    total = {r[0]: r[5] for r in csv.reader(open(path, encoding='utf-8-sig'), delimiter=';') if len(r) == 6 and r[2] == '999'}
    for rec in shapefile.Reader(glob.glob(f'{DIR}/it/ProvCM*/ProvCM*_WGS84.shp')[0], encoding='latin1').records():
        if rec['COD_REG'] != 20 and f'{rec["COD_PROV"]:03d}' in total:
            it_people['I:' + rec['SIGLA']] = total[f'{rec["COD_PROV"]:03d}']
# --- Poland: powiats by TERYT ---
shp_areas(f'{DIR}/pl/A02_Granice_powiatow.shp', lambda r: 'PL:' + r['JPT_KOD_JE'])
pl_name = {}
for rec in shapefile.Reader(f'{DIR}/pl/A02_Granice_powiatow.shp', encoding='utf-8').records():
    pl_name[rec['JPT_KOD_JE']] = rec['JPT_NAZWA_']
# --- Turkey, Ukraine, Russia: Natural Earth's regions by ISO 3166-2 code; Russia's bit of Chukotka east of 180° left
# out, so the country's map doesn't wrap around the world ---
NE_SIGN = {'TR-': 'TR', 'UA-': 'UA', 'RU-': 'RUS'}
ne = shapefile.Reader(f'{DIR}/ne1/ne_10m_admin_1_states_provinces.shp', encoding='utf-8')
for rec, shp in zip(ne.records(), ne.shapes()):
    iso = rec['iso_3166_2']
    # Natural Earth has Moscow's codes the wrong way round: "RU-MOW" (the city) on the oblast's 44,000 km², "RU-MOS" on the city
    iso = {'RU-MOW': 'RU-MOS', 'RU-MOS': 'RU-MOW'}.get(iso, iso)
    sign = NE_SIGN.get(iso[:3])
    if not sign or '~' in iso:
        continue
    parts = list(shp.parts) + [len(shp.points)]
    for a, b in zip(parts, parts[1:]):
        ring = [tuple(p) for p in shp.points[a:b]]
        if sign == 'RUS' and min(x for x, _ in ring) < -100:
            continue
        areas.setdefault(sign + ':' + iso[3:], (0, []))[1].append(ring)

# Austrian codes → districts; old codes → the district their office's town is in now
AT = {'E': '101', 'EU': '103', 'GS': '104', 'JE': '105', 'MA': '106', 'ND': '107', 'OP': '108', 'OW': '109',
      'K': '201', 'VI': '202', 'HE': '203', 'KL': '204', 'SV': '205', 'SP': '206', 'VL': '207', 'VK': '208', 'WO': '209', 'FE': '210',
      'KS': '301', 'P': '302', 'WY': '303', 'WN': '304', 'AM': '305', 'BN': '306', 'BL': '307', 'SW': '307', 'GF': '308', 'GD': '309',
      'HL': '310', 'HO': '311', 'KO': '312', 'KR': '313', 'LF': '314', 'ME': '315', 'MI': '316', 'MD': '317', 'NK': '318', 'PL': '319',
      'SB': '320', 'TU': '321', 'KG': '321', 'WT': '322', 'WB': '323', 'ZT': '325',
      'L': '401', 'SR': '402', 'WE': '403', 'BR': '404', 'EF': '405', 'FR': '406', 'GM': '407', 'GR': '408', 'KI': '409', 'LL': '410',
      'PE': '411', 'RI': '412', 'RO': '413', 'SD': '414', 'SE': '415', 'UU': '416', 'VB': '417', 'WL': '418',
      'S': '501', 'HA': '502', 'SL': '503', 'JO': '504', 'TA': '505', 'ZE': '506',
      'G': '601', 'DL': '603', 'GU': '606', 'LB': '610', 'LE': '611', 'LN': '611', 'LI': '612', 'GB': '612', 'BA': '612', 'MU': '614',
      'VO': '616', 'WZ': '617', 'MT': '620', 'JU': '620', 'KF': '620', 'BM': '621', 'MZ': '621', 'HF': '622', 'HB': '622', 'FF': '622',
      'SO': '623', 'FB': '623', 'RA': '623',
      'I': '701', 'IM': '702', 'IL': '703', 'KB': '704', 'KU': '705', 'LA': '706', 'LZ': '707', 'RE': '708', 'SZ': '709',
      'BZ': '801', 'B': '802', 'DO': '803', 'FK': '804', 'W': '900'}
AT_PLACE = {('E', 'Rust'): '102'}
# Ukrainian letter pairs (2004, 2013) → ISO region
UA_ISO = {}
for pair, iso in [('AA KA', '30'), ('AB KB', '05'), ('AC KC', '07'), ('AE KE', '12'), ('AH KH', '14'), ('AI KI', '32'), ('AK KK', '43'),
                  ('AM KM', '18'), ('AO KO', '21'), ('AP KP', '23'), ('AT KT', '26'), ('AX KX', '63'), ('BA HA', '35'), ('BB HB', '09'),
                  ('BC HC', '46'), ('BE HE', '48'), ('BH HH', '51'), ('BI HI', '53'), ('BK HK', '56'), ('BM HM', '59'), ('BO HO', '61'),
                  ('BT HT', '65'), ('BX HX', '68'), ('CA IA', '71'), ('CB IB', '74'), ('CE IE', '77'), ('CH IH', '40')]:
    for code in pair.split():
        UA_ISO[code] = iso
# Russian subjects by their first number; later numbers, and retired ones, by the subject's name in the list
RU_ISO = dict(zip('01 02 03 04 05 06 07 08 09 10 11 12 13 14 15 16 17 18 19 21 22 23 24 25 26 27 28 29 30 31 32 33 34 35 36 37 38 39 40 '
                  '41 42 43 44 45 46 47 48 49 50 51 52 53 54 55 56 57 58 59 60 61 62 63 64 65 66 67 68 69 70 71 72 73 74 75 76 77 78 79 83 '
                  '86 87 89 95'.split(),
                  'AD BA BU AL DA IN KB KL KC KR KO ME MO SA SE TA TY UD KK CU ALT KDA KYA PRI STA KHA AMU ARK AST BEL BRY VLA VGG VLG VOR '
                  'IVA IRK KGD KLU KAM KEM KIR KOS KGN KRS LEN LIP MAG MOS MUR NIZ NGR NVS OMS ORE ORL PNZ PER PSK ROS RYA SAM SAR SAK '
                  'SVE SMO TAM TVE TOM TUL TYU ULY CHE ZAB YAR MOW SPE YEV NEN KHM CHU YAN CE'.split()))
VOIV = {'dolnośląskie': '02', 'kujawsko-pomorskie': '04', 'lubelskie': '06', 'lubuskie': '08', 'łódzkie': '10', 'małopolskie': '12',
        'mazowieckie': '14', 'opolskie': '16', 'podkarpackie': '18', 'podlaskie': '20', 'pomorskie': '22', 'śląskie': '24',
        'świętokrzyskie': '26', 'warmińsko-mazurskie': '28', 'wielkopolskie': '30', 'zachodniopomorskie': '32'}


# --- Wikidata: codes, capitals, names ---
def wd(cc):
    def val(s):
        s = s.strip()
        m = re.match(r'^"(.*)"(?:@\w+|\^\^.*)?$', s)
        return m.group(1) if m else s.strip('<>')

    def title(url):
        return urllib.parse.unquote(url.rsplit('/wiki/', 1)[-1]).replace('_', ' ') if '/wiki/' in url else ''

    def point(s):
        m = re.match(r'Point\(([-\d.]+) ([-\d.]+)\)', s)
        return (float(m.group(1)), float(m.group(2))) if m else None

    out = {}
    for r in csv.DictReader(open(f'{DIR}/dl/{cc}_wd.tsv', encoding='utf-8'), delimiter='\t', quoting=csv.QUOTE_NONE):
        r = {k.lstrip('?'): val(v) for k, v in r.items()}
        new = {'item': r['k'], 'name': r['name'], 'plates': set(), 'cap': None, 'capname': '', 'own': point(r['kcoord']),
               'pop': r['pop'], 'm2': r['m2'], 'wpde': title(r['wpde']), 'wpen': title(r['wpen']), 'end': r.get('end', '')}
        a = out.get(r['key'])
        # an existing area before a dissolved one with the same key; a Landkreis before its town (Freising)
        if a is None or (a['end'] and not new['end']) or \
                (cc == 'de' and a['item'] != r['k'] and new['name'].startswith('Landkreis ') and not a['name'].startswith('Landkreis ')):
            new['plates'] = a['plates'] if a else set()
            a = out[r['key']] = new
        elif a['item'] != r['k']:  # several areas under one code (Austria's E: Eisenstadt, Rust): the others aside
            m = a.setdefault('more', {}).setdefault(r['k'], new)
            if r['coord'] and not m['cap']:
                m['cap'], m['capname'] = point(r['coord']), r['capname']
            if cc in ('de', 'fr') and r['coord'] and not a['cap']:  # one district, several items: any one's capital
                a['cap'], a['capname'] = point(r['coord']), r['capname']
            if r.get('plate'):
                a['plates'].add(r['plate'])
            continue
        if r.get('plate'):
            a['plates'].add(r['plate'])
        if r['coord'] and not a['cap']:
            a['cap'], a['capname'] = point(r['coord']), r['capname']
    return out


wde, wfr = wd('de'), wd('fr')
WD = {'A': wd('at'), 'CH': wd('ch'), 'I': wd('it'), 'PL': wd('pl'), 'TR': wd('tr'), 'UA': wd('ua'), 'RUS': wd('ru')}


def area_facts(sign, key):
    """The Wikidata item for one of the other countries' areas: by its key; Austria's by the codes that lead to it,
    the one named like the district."""
    if sign != 'A':
        return WD[sign].get(key.split(':')[1], {})
    gid = key[2:]
    items = [i for c, a in WD['A'].items() if (AT_PLACE.get((c, a['name'])) or AT.get(c)) == gid for i in [a] + list(a.get('more', {}).values())]
    items += [i for c, a in WD['A'].items() for i in a.get('more', {}).values() if AT_PLACE.get((c, i['name'])) == gid]
    name = norm(re.sub(r'\(?(Stadt|Land)\)?|-?Umgebung', '', at_name[gid]))
    # districts without their code on Wikidata, by name
    items += [a for c, a in WD['A'].items() if c.startswith('#') and norm(re.sub(r'^Bezirk\s+', '', a['name'])) == name]
    items.sort(key=lambda i: (bool(i['end']), norm(re.sub(r'^(Bezirk|Statutarstadt)\s+', '', i['name'])) != name,
                              not (i['own'] and inside(i['own'], areas[key][1]))))
    return items[0] if items else {}


def fold(t):
    return ''.join(c for c in unicodedata.normalize('NFD', t) if not unicodedata.combining(c)).lower().strip()


# municipalities by name: (AGS, lon, lat)
towns = {}
for line in list(open(f'{DIR}/dl/de_gem_wd.tsv', encoding='utf-8'))[1:]:
    f = line.rstrip('\n').split('\t')
    m = re.match(r'"Point\(([-\d.]+) ([-\d.]+)\)', f[2]) if len(f) > 2 else None
    if m:
        towns.setdefault(fold(re.sub(r'^"|"@de$', '', f[1])), []).append((f[0].strip('"'), float(m.group(1)), float(m.group(2))))


STATES = {'Schleswig-Holstein': '01', 'Hamburg': '02', 'Niedersachsen': '03', 'Bremen': '04', 'Nordrhein-Westfalen': '05', 'Hessen': '06',
          'Rheinland-Pfalz': '07', 'Baden-Württemberg': '08', 'Bayern': '09', 'Saarland': '10', 'Berlin': '11', 'Brandenburg': '12',
          'Mecklenburg-Vorpommern': '13', 'Sachsen': '14', 'Sachsen-Anhalt': '15', 'Thüringen': '16'}


def in_state(ags, region):
    """False when [region] ends in a state other than the district's."""
    st = STATES.get(region.split(' · ')[-1])
    return st is None or ags.startswith(st)


def named_districts(region):
    """The districts a code's region names: "Rems-Murr-Kreis, Schwäbisch Hall · Baden-Württemberg", "Gießen und Lahn-Dill-Kreis"."""
    text = region.split(' · ')[0]
    if text in STATES:
        return []
    out = []
    for item in re.split(r',\s*|\s+und\s+', text):
        item = norm(item)
        exact = [k for k, n in kname.items() if norm(n) == item and in_state(k, region)]
        # a name both a city and its district have ("Rosenheim"): the district, as a region names districts
        if len(exact) > 1:
            exact = [k for k in exact if kbez[k] in ('Landkreis', 'Kreis')] or exact
        hits = exact or [k for k, n in kname.items() if item.startswith(norm(n)) and in_state(k, region)]
        out += [k for k in hits if k not in out]
    return out


def norm(name):
    """For comparing district names: "Neustadt a. d. Waldnaab" = "Neustadt a.d.Waldnaab", "Städteregion Aachen" = "Aachen"."""
    name = re.sub(r'^(Landkreis|Kreis|Stadt|Region|Regionalverband|Städteregion)\s+', '', name.strip())
    return re.sub(r'[\s.]', '', fold(name))


def town(place, ags, region, exact=False):
    """The municipality [place] names, in one of the districts [ags] if given, else one named in [region]. [exact]: by its
    whole name only, not its first words ("Bad Mergentheim", missing on Wikidata, is no "Bad Ditzenbach")."""
    base = re.sub(r'\s*\(.*\)$', '', place)
    words = base.split(' ')
    tries = [place, base] + ([] if exact else [' '.join(words[:n]) for n in range(len(words) - 1, 0, -1)] + base.split('/')[:1])
    for t in tries:
        hits = towns.get(fold(t), [])
        if ags and exact:
            hits = [h for h in hits if h[0][:5] in ags]
        elif ags:
            # "Halle" → "Halle (Westf.)", "Oldenburg" → "Oldenburg in Holstein", within the districts
            hits = [h for h in hits if h[0][:5] in ags] or \
                [h for n, hs in towns.items() if n.startswith(fold(t) + ' ') for h in hs if h[0][:5] in ags]
        elif len(hits) > 1:
            hits = [h for h in hits if fold(kname.get(h[0][:5], '#')) in fold(region)] or hits[:0]
        if hits:
            return hits[0]
    return None
def pl_keys(place, region, here):
    """A Polish code's powiat: "Powiat Wałbrzyski", the city "Wałbrzych", a Warsaw district, else where GeoNames has it."""
    v = VOIV.get(region.lower(), '')
    # old names in the list: Tyski, renamed in 2002 (Tychy has its own); Olecko-Gołdap, split in 2002
    name = {'Powiat Tyski': 'Powiat Bieruńsko-Lędziński', 'Powiat Olecko-Gołdapski (Olecko)': 'Powiat Olecki'}.get(place) or re.sub(r'\s*\(.*', '', place)
    name = 'Warszawa' if name.startswith('Warszawa-') else name
    hits = [k for k, n in pl_name.items() if k[:2] == v and fold(n) == fold('powiat ' + re.sub(r'^Powiat\s+', '', name))]
    if not hits and here:
        hits = [k for k in pl_name if k[:2] == v and inside(here, areas['PL:' + k][1])]
        report.append(f'  by location: PL {place} → {", ".join(pl_name[k] for k in hits) or "-"}')
    return ['PL:' + k for k in hits]


by_plate = {}
for ags, a in wde.items():
    if 'D:' + ags in areas:
        for p in a['plates']:
            by_plate.setdefault(p, []).append(ags)

for key in list(areas):
    flags, rings = areas[key]
    keep = []
    for r in rings:
        s = simplify(r, TOLERANCE * (6 if key.startswith('RUS:') else 2 if key[:3] in ('TR:', 'UA:') else 1))
        if len(s) >= 4:
            keep.append(s[:-1] if s[0] == s[-1] else s)
    areas[key] = (flags, keep)

facts = {}  # the other countries' areas → their Wikidata item
rows = [(l.rstrip('\n').split('\t') + [''] * 10)[:10] for l in open(PLATES, encoding='utf-8') if l.strip()]
# the Russian subjects' names in the list, by their first number
ru_place = {r[2]: RU_ISO[r[1]] for r in rows if r[0] == 'RUS' and r[1] in RU_ISO and r[4] == 'c' and r[3] != 'Besetztes Gebiet der Ukraine'}
# and the names they have since a merger ("Oblast Perm (59) … zur Region Perm fusioniert": later numbers say "Region Perm")
for r in rows:
    m = re.search(r'zur (?:neuen )?(.+?) fusioniert', r[5]) if r[0] == 'RUS' and r[1] in RU_ISO and r[4] == 'c' else None
    if m and r[2] in ru_place:
        ru_place.setdefault(m.group(1), ru_place[r[2]])
for r in rows:
    sign, code, place, region, status = r[:5]
    note = r[5]
    keys, capital, at = [], '', None
    here = (float(r[7]), float(r[6])) if r[6] else None
    if sign == 'F' and 'F:' + code in areas:
        keys = ['F:' + code]
        a = wfr.get(code, {})
        at = a.get('cap') or centroid(areas[keys[0]][1])
        capital = a.get('capname', '') if a.get('capname') != place else ''
    elif sign == 'D' and here and region != 'bundesweit' and not re.search('Landesregierung|Landtag', place):
        coded = [k for k in by_plate.get(code, []) if 'D:' + k in areas and in_state(k, region)]
        ags = named_districts(region)
        # a city and its district under one code (OF: Offenbach am Main and Landkreis Offenbach)
        ags = ags + [k for k in coded if k not in ags and any(norm(kname[n]).startswith(norm(kname[k])) or norm(kname[k]).startswith(norm(kname[n])) for n in ags)] or coded
        t = town(place, ags, region)
        if ags and not t:  # the town lies in a district the region doesn't name (Bad Griesbach im Rottal: Passau)
            t = town(place, [k for k in kname if k[:2] == ags[0][:2]], region, exact=True)
            if t and t[0][:5] not in ags and 'D:' + t[0][:5] in areas:
                ags = [t[0][:5]] + ags
        if not ags and t and 'D:' + t[0][:5] in areas:  # old codes: the district their town is in now
            ags = [t[0][:5]]
        elif not ags:  # else the district GeoNames puts it in
            ags = [k[2:] for k, (_, rs) in areas.items() if k.startswith('D:') and inside(here, rs)]
            report.append(f'  by location: {code} {place} → {", ".join(kname[k] for k in ags) or "-"}')
        keys = ['D:' + k for k in ags]
        if keys:
            a = wde.get(ags[0], {})
            if t and t[0][:5] in ags:
                at = (t[1], t[2])
            elif any(inside(here, areas[k][1]) for k in keys):
                at = here
            else:
                at = a.get('cap') or a.get('own') or centroid(areas[keys[0]][1])
                report.append(f'  moved: {code} {place} → {a.get("capname") or kname[ags[0]]}')
            # "LRO Landkreis", "ROS Rostock, Landkreis": the district's own name
            if len(ags) == 1 and re.search(r'(^|, )Landkreis$', place) and a.get('name'):
                report.append(f'  name: {code} {place} → {a["name"]}')
                r[2] = place = a['name']
            # "MTK Main", "SHK Saale": the district's name was cut at its first hyphen
            full = kname[ags[0]]
            if len(ags) == 1 and place != full and full.startswith(place + '-'):
                report.append(f'  name: {code} {place} → {full}')
                r[2] = place = full
            cn = a.get('capname', '')
            capital = cn if len(ags) == 1 and cn and cn != place and not place.startswith(cn) and a.get('cap') else ''
    elif sign in WD and not re.match(r'Land |Oberste', place):
        if sign == 'A':
            gid = AT_PLACE.get((code, place)) or AT.get(code)
            keys = ['A:' + gid] if gid else []
        elif sign == 'UA':
            keys = ['UA:' + UA_ISO[code]] if code in UA_ISO else []
        elif sign == 'RUS':
            # not the numbers Russia gives out in occupied Ukrainian territory, nor 94 (outside Russia): no place on its map
            m = re.search(r'zur (?:neuen )?(.+?) fusioniert', note)
            iso = ru_place.get(place) or (ru_place.get(m.group(1)) if m else None)
            keys = ['RUS:' + iso] if iso and region != 'Besetztes Gebiet der Ukraine' and code != '94' else []
        elif sign == 'PL':
            keys = pl_keys(place, region, here)
        else:
            keys = [sign + ':' + code]
        keys = [k for k in keys if k in areas]
        if keys:
            a = area_facts(sign, keys[0])
            cn = a.get('capname', '') if a.get('cap') else ''
            same = cn and any(fold(cn) == fold(p) for p in [place] + re.split(r'\s*/\s*', place))
            # the dot: an area's capital; a town's own place (old codes, Warsaw's districts) when GeoNames has it inside
            if cn and (same or sign in ('CH', 'I', 'TR', 'UA', 'RUS') or place.startswith('Powiat')):
                at = a['cap']
            elif here and inside(here, areas[keys[0]][1]):
                at = here
            else:
                at = a.get('cap') or a.get('own') or centroid(areas[keys[0]][1])
                report.append(f'  moved: {sign} {code} {place} → {cn or "centre"}')
            # a land district's seat in the city district it surrounds: the dot inside the land district
            if not inside(at, areas[keys[0]][1]) and any(inside(at, rs) for k, (_, rs) in areas.items() if k.startswith(sign + ':') and k not in keys):
                at = here if here and inside(here, areas[keys[0]][1]) else interior(areas[keys[0]][1])
            if not inside(at, areas[keys[0]][1]):
                report.append(f'  outside: {sign} {code} {place} at {at}')
            capital = cn if cn and not same else ''
            for k in keys:
                facts[k] = area_facts(sign, k)
        elif here:
            report.append(f'  no area: {sign} {code} {place}')
    # whatever placed it: the dot inside the code's own area (a capital in the city it surrounds, a coast simplified away)
    if keys and not any(inside(at, areas[k][1]) for k in keys):
        at = here if here and any(inside(here, areas[k][1]) for k in keys) else interior(areas[keys[0]][1])
    if keys:
        r[6], r[7] = f'{at[1]:.4f}', f'{at[0]:.4f}'
    r[8], r[9] = ','.join(keys), capital

# dots found off by checking every code against Wikidata (the first GeoNames match of a name was another place):
# dot_fixes.tsv, sign, place, lat, lon, why
for line in open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'dot_fixes.tsv'), encoding='utf-8'):
    sign, place, lat, lon = line.rstrip('\n').split('\t')[:4]
    for r in rows:
        if r[0] == sign and r[2] == place and r[6] and not r[8]:
            r[6], r[7] = lat, lon

# German codes whose region names the district but not the state (the old ones, from the KBA's list): the state too
STATE_NAME = {v: k for k, v in STATES.items()}
for r in rows:
    if r[0] == 'D' and r[8] and r[3] and r[3].split(' · ')[-1] not in STATES:
        st = STATE_NAME.get(r[8].split(',')[0][2:4])
        if st:
            r[3] = r[3] + ' · ' + st

# authorities aren't places (state governments, the federal railways): no dot, so they join the special series
for r in rows:
    if r[0] in ('D', 'A') and re.search(r'Landesregierung|Landtag|^Land |Bundesbahnen', r[2]) and not r[8]:
        r[6] = r[7] = ''
# one Austrian code for two statutory cities (E: Eisenstadt and Rust, which has none of its own): one entry
merged = []
for r in rows:
    prev = merged[-1] if merged else None
    if prev and r[0] == prev[0] == 'A' and r[1] == prev[1] and r[4] == prev[4] and r[8] and prev[8]:
        prev[2], prev[8], prev[9] = prev[2] + ' und ' + r[2], prev[8] + ',' + r[8], ''
        continue
    merged.append(r)
rows = merged

used = {k for r in rows for k in r[8].split(',') if k}
open(PLATES, 'w', encoding='utf-8').write(''.join('\t'.join(r).rstrip('\t') + '\n' if not r[8] else '\t'.join(r) + '\n' for r in rows))

points = 0
with open(OUT, 'wb') as out:
    for key in sorted(used):
        flags, rings = areas[key]
        k = key.encode('utf-8')
        out.write(struct.pack('>B', len(k)) + k + struct.pack('>BH', flags, len(rings)))
        for ring in rings:
            pts = [(round(x * 1e4), round(y * 1e4)) for x, y in ring]
            # steps longer than an i16 holds (Russia's coarse Arctic coast): in pieces
            split = pts[:1]
            for (x0, y0), (x1, y1) in zip(pts, pts[1:]):
                n = max(abs(x1 - x0), abs(y1 - y0)) // 32767 + 1
                split += [(x0 + (x1 - x0) * i // n, y0 + (y1 - y0) * i // n) for i in range(1, n + 1)]
            pts = split
            out.write(struct.pack('>Hii', len(pts), *pts[0]))
            for (x0, y0), (x1, y1) in zip(pts, pts[1:]):
                out.write(struct.pack('>hh', x1 - x0, y1 - y0))
            points += len(pts)
with open(FACTS, 'w', encoding='utf-8') as f:
    for key in sorted(used):
        a = wde.get(key[2:], {}) if key.startswith('D:') else wfr.get(key[2:], {}) if key.startswith('F:') else facts.get(key, {})
        name = a.get('name') or kname.get(key[2:], '') if key.startswith('D:') else a.get('name', '')
        pop = it_people.get(key) or (str(round(float(a['pop']))) if a.get('pop') else '')
        # the size from the official outline: Wikidata's is often stale (Bruck an der Leitha before 2017) or wrong
        # (Amberg 5007 km²); but the Polish outlines take in inner sea waters (Gdynia), where Wikidata's land is right
        km2 = outline_km2(areas[key][1])
        if a.get('m2') and key.split(':')[0] in ('TR', 'UA', 'RUS'):  # Natural Earth's outlines are generalised
            km2 = float(a['m2']) / 1e6
        if a.get('m2') and key[:5] in ('PL:22', 'PL:28', 'PL:32') and km2 > float(a['m2']) / 1e6 * 1.1:
            km2 = float(a['m2']) / 1e6
        km2 = str(round(km2))
        f.write('\t'.join([key, name, a.get('capname', '') if a.get('cap') else '', pop, km2, a.get('wpde', ''), a.get('wpen', '')]) + '\n')
print('\n'.join(report))
print(len(used), 'areas,', points, 'points;', len([k for k in areas if k not in used]), 'unused:', ', '.join(sorted(k for k in areas if k not in used))[:300])

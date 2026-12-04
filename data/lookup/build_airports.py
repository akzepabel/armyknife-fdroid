"""build_airports.py DIR places.tsv airports.tsv airport_details.tsv: OurAirports' airports with scheduled flights.

DIR holds OurAirports' airports.csv, runways.csv and airport-frequencies.csv (davidmegginson.github.io/ourairports-data/,
public domain); places.tsv is the app's assets/sun/places.tsv (GeoNames, for the time zones).

airports.tsv, by key (IATA, else ICAO): IATA, ICAO, name, town, ISO country, other names (OurAirports' keywords:
"München", "Flughafen Franz Josef Strauß"), national code (FAA, Transport Canada, …) where it differs from IATA and
ICAO, GPS code where there is no ICAO code, latitude, longitude, elevation in feet, time zone. The airports are every
airport, airfield and seaplane base with an IATA or ICAO code, and heliports with one only when they have scheduled
flights. The time zone is that of the nearest place in the same country.

airport_details.tsv, by key: R, runway ends ("07C/25C"), length and width in feet, surface (asphalt, concrete, grass,
gravel, earth, water or empty), lit (1/0); F, frequency type (TWR, ATIS, …), OurAirports' description, MHz.
"""
import csv, math, sys

src, places_tsv, out, details_out = sys.argv[1:5]
clean = lambda s: ' '.join(s.replace('\t', ' ').split())

zones, by_country = [], {}
for line in open(places_tsv, encoding='utf-8'):
    f = line.rstrip('\n').split('\t')
    if f[0] == '#zones':
        zones = f[1:]
    elif not line.startswith('#'):
        by_country.setdefault(f[5], []).append((float(f[6]), float(f[7]), zones[int(f[8])]))
everywhere = [p for ps in by_country.values() for p in ps]


def km(lat1, lon1, lat2, lon2):
    p1, p2 = math.radians(lat1), math.radians(lat2)
    a = math.sin((p2 - p1) / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(math.radians(lon2 - lon1) / 2) ** 2
    return 12742 * math.asin(math.sqrt(a))


def zone(iso, lat, lon):
    places = by_country.get(iso) or everywhere
    if len({p[2] for p in places}) == 1:
        return places[0][2]
    return min(places, key=lambda p: km(lat, lon, p[0], p[1]))[2]


rows, keys = [], {}
for a in csv.DictReader(open(src + '/airports.csv', encoding='utf-8')):
    if a['type'] == 'closed':
        continue
    iata = a['iata_code'].strip().upper()
    icao = a['icao_code'].strip().upper()
    iata = iata if len(iata) == 3 and iata.isalpha() else ''
    icao = icao if len(icao) == 4 and icao.isalnum() else ''
    scheduled = a['scheduled_service'] == 'yes'
    aerodrome = a['type'] in ('small_airport', 'medium_airport', 'large_airport', 'seaplane_base')
    if not (scheduled and (iata or icao) or aerodrome and (iata or icao)):
        continue
    local = a['local_code'].strip().upper()
    gps = a['gps_code'].strip().upper()
    lat, lon = float(a['latitude_deg']), float(a['longitude_deg'])
    key = iata or icao
    keys[a['ident']] = key
    rows.append((iata, icao, clean(a['name']), clean(a['municipality']), a['iso_country'], clean(a['keywords'].replace(',', ';')),
                 local if local not in ('', iata, icao) else '', gps if not icao and gps not in ('', iata, local) else '',
                 '%.4f' % lat, '%.4f' % lon, a['elevation_ft'].strip(), zone(a['iso_country'], lat, lon)))
rows.sort(key=lambda r: (r[0] == '', r[0] or r[1]))
seen = {}
for r in rows:
    seen[r[0] or r[1]] = seen.get(r[0] or r[1], 0) + 1
dupes = [k for k, n in seen.items() if n > 1]
if dupes:
    print('keys twice:', ' '.join(sorted(dupes)))
with open(out, 'w', encoding='utf-8') as f:
    for r in rows:
        f.write('\t'.join(r) + '\n')


def surface(s):
    s = s.upper()
    for prefix, name in (('ASP', 'asphalt'), ('BIT', 'asphalt'), ('PEM', 'asphalt'), ('CON', 'concrete'), ('GRS', 'grass'),
                         ('GRASS', 'grass'), ('TURF', 'grass'), ('GVL', 'gravel'), ('GRVL', 'gravel'), ('GRAVEL', 'gravel'),
                         ('GRE', 'gravel'), ('DIRT', 'earth'), ('EARTH', 'earth'), ('CLAY', 'earth'), ('SAND', 'earth'),
                         ('LAT', 'earth'), ('WAT', 'water')):
        if s.startswith(prefix):
            return name
    return ''


details = []
for r in csv.DictReader(open(src + '/runways.csv', encoding='utf-8')):
    key = keys.get(r['airport_ident'])
    if not key or r['closed'] == '1' or not r['length_ft']:
        continue
    ends = '/'.join(e for e in (r['le_ident'].strip(), r['he_ident'].strip()) if e)
    details.append((key, 'R', ends, r['length_ft'], r['width_ft'], surface(r['surface']), r['lighted'] or '0'))
for r in csv.DictReader(open(src + '/airport-frequencies.csv', encoding='utf-8')):
    key = keys.get(r['airport_ident'])
    if not key or not r['frequency_mhz']:
        continue
    details.append((key, 'F', clean(r['type']).upper(), clean(r['description']), r['frequency_mhz'].strip()))
# runways longest first, frequencies by type
details.sort(key=lambda d: (d[0], d[1], -int(d[3] or 0) if d[1] == 'R' else 0, d[2]))
with open(details_out, 'w', encoding='utf-8') as f:
    for d in details:
        f.write('\t'.join(d) + '\n')
print(len(rows), 'airports,', sum(1 for d in details if d[1] == 'R'), 'runways,', sum(1 for d in details if d[1] == 'F'), 'frequencies')

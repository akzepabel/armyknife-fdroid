"""build_almanac.py places.tsv countries.tsv: a few facts per country from Wikidata (CC0), for the Countries card.

One row per ISO code in the app's assets/lookup/country_codes.tsv:
iso, capital (English | German, several separated by " · "), capital's latitude and longitude, its time zone (that of
the nearest place in the same country in places.tsv, the app's assets/sun/places.tsv, GeoNames), inhabitants and their
year, area in km², currency codes (ISO 4217, space-separated), official languages (English, German; "|"-separated),
driving side (L or R). Empty where Wikidata has nothing.

Then the size references, one row each starting with "*": key, English and German name, km², inhabitants and their year.
Values are wdt-style (preferred statements, else normal ones); of several, the latest population and the largest area
(several areas are usually land only and with water). countries_fixes.tsv overrides single cells: iso, column, value.
Items are found by the API's search (haswbstatement:P297=XX), then read 50 at a time: the query service blocks a build
client for many minutes after a few queries.
"""
import json, math, os, sys, time, urllib.error, urllib.parse, urllib.request

API = 'https://www.wikidata.org/w/api.php'
UA = {'User-Agent': 'ArmyKnifeDataBuild/1.0 (build script)'}
UNITS = {'http://www.wikidata.org/entity/Q712226': 1, 'http://www.wikidata.org/entity/Q35852': 1e-2, 'http://www.wikidata.org/entity/Q25343': 1e-6,
         'http://www.wikidata.org/entity/Q232291': 2.589988110336}  # km², ha, m², square miles → km²
DRIVING = {'Q14565199': 'R', 'Q13196750': 'L', 'Q11920728': 'L'}  # right-hand traffic, left-hand traffic (two items)
# where the ISO code sits on another item: NL on the Kingdom of the Netherlands, with the Caribbean islands' currencies
ITEMS = {'NL': 'Q55'}
# Berlin, Saarland, Bavaria, Germany, the EU: what areas and inhabitants are compared with
REFS = [('berlin', 'Q64'), ('saarland', 'Q1201'), ('bavaria', 'Q980'), ('germany', 'Q183'), ('eu', 'Q458')]
COLUMNS = ['iso', 'capital', 'lat', 'lon', 'zone', 'pop', 'year', 'km2', 'currency', 'lang_en', 'lang_de', 'drive']

here = os.path.dirname(os.path.abspath(__file__))
places_tsv, OUT = sys.argv[1:3]


def get(params):
    url = API + '?' + urllib.parse.urlencode({**params, 'format': 'json'})
    for attempt in range(8):
        try:
            data = json.load(urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=60))
        except urllib.error.HTTPError as e:
            if e.code not in (429, 503):
                raise
            time.sleep(int(e.headers.get('Retry-After') or 10))
            continue
        if 'error' in data:  # "maxlag" and the like: wait and ask again
            print(data['error'].get('info', data['error']), file=sys.stderr)
            time.sleep(10)
            continue
        time.sleep(0.2)
        return data
    raise SystemExit('the API keeps refusing: ' + url)


def entities(ids, props='claims|labels'):
    out = {}
    ids = sorted(set(ids))
    for i in range(0, len(ids), 50):
        out.update(get({'action': 'wbgetentities', 'ids': '|'.join(ids[i:i + 50]), 'props': props, 'languages': 'en|de'})['entities'])
    return out


def best(e, p):
    """A property's statements as wdt: reads them, the preferred ones if any, else the normal ones; ended ones left out."""
    st = [s for s in e.get('claims', {}).get(p, []) if s['mainsnak'].get('datavalue') and 'P582' not in s.get('qualifiers', {})]
    pref = [s for s in st if s['rank'] == 'preferred']
    return pref or [s for s in st if s['rank'] == 'normal']


def value(s):
    return s['mainsnak']['datavalue']['value']


def when(s):
    q = s.get('qualifiers', {}).get('P585')
    return q[0]['datavalue']['value']['time'] if q and q[0].get('datavalue') else ''


def label(e, lang):
    return e.get('labels', {}).get(lang, {}).get('value', '')


def population(e):
    st = best(e, 'P1082')
    if not st:
        return '', ''
    s = max(st, key=when)
    return str(round(float(value(s)['amount']))), when(s)[1:5]


def area(e):
    km2 = [float(value(s)['amount']) * UNITS[value(s)['unit']] for s in best(e, 'P2046') if value(s)['unit'] in UNITS]
    return ('%.2f' % max(km2)).rstrip('0').rstrip('.') if km2 else ''


# time zones as the airports get them: the nearest place in the same country
zones, by_country = [], {}
for line in open(places_tsv, encoding='utf-8'):
    f = line.rstrip('\n').split('\t')
    if f[0] == '#zones':
        zones = f[1:]
    elif not line.startswith('#'):
        by_country.setdefault(f[5], []).append((float(f[6]), float(f[7]), zones[int(f[8])]))


def km(lat1, lon1, lat2, lon2):
    p1, p2 = math.radians(lat1), math.radians(lat2)
    a = math.sin((p2 - p1) / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(math.radians(lon2 - lon1) / 2) ** 2
    return 12742 * math.asin(math.sqrt(a))


def zone(iso, lat, lon):
    places = by_country.get(iso)
    if not places:
        return ''
    return min(places, key=lambda p: km(lat, lon, p[0], p[1]))[2]


isos = [l.split('\t')[0] for l in open(os.path.join(here, '../../app/src/main/assets/lookup/country_codes.tsv'), encoding='utf-8') if l.strip()]
# every item with an ISO code in one query (the API's search is "too busy" for 250 of them), then each read by the API
sparql = 'SELECT ?k ?iso WHERE { ?k wdt:P297 ?iso. }'
url = 'https://query.wikidata.org/sparql?' + urllib.parse.urlencode({'query': sparql, 'format': 'json'})
bindings = json.load(urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=120))['results']['bindings']
candidates = {}
for b in bindings:
    candidates.setdefault(b['iso']['value'], []).append(b['k']['value'].rsplit('/', 1)[1])
for iso, q in ITEMS.items():
    candidates[iso] = [q]
wanted = {q for iso in isos for q in candidates.get(iso, [])}
countries = entities(list(wanted) + [q for _, q in REFS])
item = {}
for iso in isos:
    # the current one: not dissolved, its code not ended
    alive = [q for q in candidates.get(iso, []) if q in countries and not best(countries[q], 'P576')
             and (iso in ITEMS or any(value(s) == iso for s in best(countries[q], 'P297')))]
    if alive:
        item[iso] = sorted(alive, key=lambda q: int(q[1:]))[0]
linked = set()
for e in countries.values():
    for p in ('P36', 'P38', 'P37'):
        linked |= {value(s)['id'] for s in best(e, p)}
more = entities(linked, 'claims|labels')

fixes = {}
fix_file = os.path.join(here, 'countries_fixes.tsv')
if os.path.exists(fix_file):
    for line in open(fix_file, encoding='utf-8'):
        if line.strip() and not line.startswith('#'):
            iso, col, v = line.rstrip('\n').split('\t')
            fixes[iso, col] = v

rows, problems = [], []
for iso in isos:
    if iso not in item:
        problems.append(f'{iso}: no item')
        continue
    e = countries[item[iso]]
    caps = []
    for s in best(e, 'P36'):  # one capital stated twice (Berlin, with and without a source) only once
        c = more.get(value(s)['id'])
        if c and label(c, 'en') not in [label(x, 'en') for x in caps]:
            caps.append(c)
    capital = ' · '.join(label(c, 'en') for c in caps) + '|' + ' · '.join(label(c, 'de') or label(c, 'en') for c in caps) if caps else ''
    lat = lon = ''
    for c in caps:
        pos = best(c, 'P625')
        if pos:
            lat, lon = '%.4f' % value(pos[0])['latitude'], '%.4f' % value(pos[0])['longitude']
            break
    pop, year = population(e)
    currency = []
    for s in best(e, 'P38'):
        code = best(more.get(value(s)['id'], {}), 'P498')
        if code and value(code[0]) not in currency:
            currency.append(value(code[0]))
    langs = [more[value(s)['id']] for s in best(e, 'P37') if value(s)['id'] in more]
    drive = ''.join(sorted({DRIVING.get(value(s)['id'], '') for s in best(e, 'P1622')}))
    row = {'iso': iso, 'capital': capital, 'lat': lat, 'lon': lon, 'zone': zone(iso, float(lat), float(lon)) if lat else '',
           'pop': pop, 'year': year, 'km2': area(e), 'currency': ' '.join(currency),
           'lang_en': '|'.join(label(l, 'en') for l in langs), 'lang_de': '|'.join(label(l, 'de') or label(l, 'en') for l in langs), 'drive': drive}
    for (fiso, col), v in fixes.items():
        if fiso == iso:
            row[col] = v
    for col in ('capital', 'zone', 'pop', 'km2'):
        if not row[col]:
            problems.append(f'{iso}: no {col}')
    rows.append('\t'.join(row[c] for c in COLUMNS))
for key, q in REFS:
    e = countries[q]
    pop, year = population(e)
    rows.append('\t'.join(['*' + key, label(e, 'en'), label(e, 'de'), area(e), pop, year]))
open(OUT, 'w', encoding='utf-8').write('\n'.join(rows) + '\n')
print(len(rows) - len(REFS), 'countries;', len(problems), 'gaps:', file=sys.stderr)
for p in problems:
    print('  ' + p, file=sys.stderr)

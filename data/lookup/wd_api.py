"""wd_api.py DIR NAME…: the same tables as wd_fetch.py (DIR/dl/NAME_wd.tsv) for at, ch, it and pl, and for tr, ua and ru, but from
Wikidata's API (wbgetentities) instead of its query service, which blocks a build client for many minutes after a few
queries. Items are found with the search's haswbstatement (Turkey's, Ukraine's and Russia's: the Wikidata ids Natural
Earth gives its regions, keyed by their ISO 3166-2 code), then read 50 at a time. Wikidata is CC0.
"""
import json, os, sys, time, urllib.error, urllib.parse, urllib.request

API = 'https://www.wikidata.org/w/api.php'
UA = {'User-Agent': 'ArmyKnifeDataBuild/1.0 (build script)'}
COLUMNS = ['k', 'key', 'name', 'end', 'kcoord', 'pop', 'm2', 'capname', 'coord', 'voyde', 'voyen', 'wpde', 'wpen']
# per table: the searches that find its items, the label language, and the item's key
TABLES = {
    'at': (['haswbstatement:P31=Q871419', 'haswbstatement:P31=Q262882'], 'de', 'plate'),
    'ch': (['haswbstatement:P31=Q23058'], 'de', 'iso'),
    'it': (['haswbstatement:P17=Q38 haswbstatement:P395 haswbstatement:P300'], 'it', 'plate'),
    'pl': (['haswbstatement:P31=Q247073', 'haswbstatement:P31=Q925381'], 'pl', 'teryt'),
}
VIENNA = 'Q1741'  # a state and a city, under W
UNITS = {'http://www.wikidata.org/entity/Q712226': 1e6, 'http://www.wikidata.org/entity/Q35852': 1e4, 'http://www.wikidata.org/entity/Q25343': 1}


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
        time.sleep(0.2)
        return data
    raise SystemExit('the API keeps refusing: ' + url)


def search(query):
    ids, offset = [], 0
    while offset is not None:
        d = get({'action': 'query', 'list': 'search', 'srsearch': query, 'srnamespace': 0, 'srlimit': 500, 'sroffset': offset})
        ids += [h['title'] for h in d['query']['search']]
        offset = d.get('continue', {}).get('sroffset')
    return ids


def entities(ids, props='claims|labels|sitelinks'):
    out = {}
    for i in range(0, len(ids), 50):
        out.update(get({'action': 'wbgetentities', 'ids': '|'.join(ids[i:i + 50]), 'props': props})['entities'])
    return out


def best(e, p):
    """A property's statements as wdt: reads them: the preferred ones if any, else the normal ones."""
    st = [s for s in e.get('claims', {}).get(p, []) if s['mainsnak'].get('datavalue')]
    pref = [s for s in st if s['rank'] == 'preferred']
    return pref or [s for s in st if s['rank'] == 'normal']


def value(s):
    return s['mainsnak']['datavalue']['value']


def latest(st):
    """Of several values (a population per census), the one with the latest point in time (P585)."""
    def when(s):
        q = s.get('qualifiers', {}).get('P585')
        return q[0]['datavalue']['value']['time'] if q and q[0].get('datavalue') else ''
    return max(st, key=when) if st else None


def point(e):
    st = best(e, 'P625')
    if not st:
        return ''
    v = value(st[0])
    return f'Point({v["longitude"]} {v["latitude"]})'


def label(e, lang):
    return e.get('labels', {}).get(lang, {}).get('value', '')


def wiki(e, site):
    t = e.get('sitelinks', {}).get(site, {}).get('title')
    host = {'dewiki': 'de.wikipedia', 'enwiki': 'en.wikipedia', 'dewikivoyage': 'de.wikivoyage', 'enwikivoyage': 'en.wikivoyage'}[site]
    return f'https://{host}.org/wiki/' + urllib.parse.quote(t.replace(' ', '_')) if t else ''


def keys(e, how):
    if how == 'plate':
        return [value(s) for s in best(e, 'P395')]
    if how == 'ne':
        return [value(s)[3:] for s in best(e, 'P300') if value(s)[:3] in ('TR-', 'UA-', 'RU-') and '~' not in value(s)]
    if how == 'iso':
        return [value(s)[3:] for s in best(e, 'P300') if value(s).startswith('CH-')]
    # a powiat's own code, or a city's municipality code (1465011: Warsaw), whose powiat is the city (61–79)
    return [value(s) if len(value(s)) == 4 else value(s)[:4] for s in best(e, 'P1653')
            if len(value(s)) == 4 or len(value(s)) == 7 and '61' <= value(s)[2:4] <= '79']


extra_key = {}
# Natural Earth's regions (public domain) and their Wikidata ids, by ISO 3166-2 prefix
NE = {'tr': 'TR-', 'ua': 'UA-', 'ru': 'RU-'}


def ne_items(name):
    import shapefile
    ids, isos = set(), set()
    for r in shapefile.Reader(os.path.join(sys.argv[1], 'ne1/ne_10m_admin_1_states_provinces.shp'), encoding='utf-8').records():
        if r['iso_3166_2'].startswith(NE[name]) and '~' not in r['iso_3166_2']:
            isos.add(r['iso_3166_2'][len(NE[name]):])
            if r['wikidataid']:
                ids.add(r['wikidataid'])
    return ids, isos


def wanted(name):
    """The keys the outlines have, where some may lack an item found by type."""
    if name == 'pl':
        import shapefile
        return {r['JPT_KOD_JE'] for r in shapefile.Reader(os.path.join(sys.argv[1], 'pl/A02_Granice_powiatow.shp'), encoding='utf-8').records()}
    return set()


out_dir = os.path.join(sys.argv[1], 'dl')
os.makedirs(out_dir, exist_ok=True)
for name in sys.argv[2:]:
    extra_key.clear()
    if name in NE:
        # Natural Earth's ids find most items, but some point at a neighbour (Moscow city at the oblast): each item by
        # the ISO code it has itself, the missing ones by searching for it
        queries, lang, how = [], 'de', 'ne'
        ne_ids, isos = ne_items(name)
        found = entities(sorted(ne_ids), 'claims')
        ids = [q for q, e in found.items() if any(value(x).startswith(NE[name]) for x in best(e, 'P300'))]
        have = {value(x)[len(NE[name]):] for q in ids for x in best(found[q], 'P300')}
        for iso in sorted(isos - have):
            hit = next(iter(search(f'haswbstatement:P300={NE[name]}{iso}')), None)
            if hit:
                ids.append(hit)
        ids = sorted(set(ids))
    else:
        queries, lang, how = TABLES[name]
        ids = sorted({i for q in queries for i in search(q)} | ({VIENNA} if name == 'at' else set()))
    items = entities(ids)
    # keys no item has: the item that holds the code in another way (Madrid's province is its community, a Polish
    # city's powiat code is the start of its municipality's, Ceuta goes by its ISO code)
    have = {k for e in items.values() for k in keys(e, how)}
    more = []
    for k in sorted(wanted(name) - have):
        tries = {'pl': [f'P1653={k}011', f'P1653={k}']}.get(name, [])
        hit = next((h for t in tries for h in search('haswbstatement:' + t)), None)
        if hit and hit not in items:
            more.append(hit)
            extra_key[hit] = k
    items.update(entities(more))
    caps = {}
    for e in items.values():
        for s in best(e, 'P36'):
            if 'P582' not in s.get('qualifiers', {}):  # not a former capital
                caps.setdefault(e['id'], value(s)['id'])
    capitals = entities(sorted(set(caps.values())), 'claims|labels')
    rows = []
    for qid, e in sorted(items.items()):
        ks = ['W'] if qid == VIENNA else [extra_key[qid]] if qid in extra_key else keys(e, how)
        if name == 'at' and not ks:  # a district without its code on Wikidata: by its name ("#Bezirk Leoben")
            ks = ['#' + label(e, lang)]
        if name == 'it' and not any(value(s).startswith('IT-') for s in best(e, 'P300')):
            continue
        pop = latest(best(e, 'P1082'))
        area = best(e, 'P2046')
        m2 = ''
        if area:
            v = value(area[0])
            if v.get('unit') in UNITS:
                m2 = str(float(v['amount']) * UNITS[v['unit']])
        cap = capitals.get(caps.get(qid, ''), {})
        for k in ks:
            rows.append([f'http://www.wikidata.org/entity/{qid}', k, label(e, lang), 'x' if best(e, 'P576') else '', point(e),
                         str(float(value(pop)['amount'])) if pop else '', m2, label(cap, lang), point(cap) if cap else '',
                         wiki(e, 'dewikivoyage'), wiki(e, 'enwikivoyage'), wiki(e, 'dewiki'), wiki(e, 'enwiki')])
    with open(os.path.join(out_dir, name + '_wd.tsv'), 'w', encoding='utf-8') as f:
        f.write('\t'.join('?' + c for c in COLUMNS) + '\n')
        for r in rows:
            f.write('\t'.join(c.replace('\t', ' ') for c in r) + '\n')
    print(name, len(ids), 'items,', len(rows), 'rows', flush=True)

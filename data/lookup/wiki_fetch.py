"""wiki_fetch.py OUTDIR: politely fetch the wikitext of the plate and country-code articles (one request every few seconds, honouring 429 Retry-After)."""
import json, os, sys, time, urllib.error, urllib.parse, urllib.request

UA = {'User-Agent': 'ArmyKnifeDataPrep/0.1 (offline app data build)'}
PAGES = {
    'DE': ('de', 'Liste der Kfz-Kennzeichen in Deutschland'),
    'LIB': ('de', 'Vorlage:Gesamtübersicht Kennzeichenliberalisierung'),
    'AT': ('de', 'Kfz-Kennzeichen (Österreich)'),
    'PL': ('de', 'Kfz-Kennzeichen (Polen)'),
    'SK': ('de', 'Kfz-Kennzeichen (Slowakei)'),
    'HR': ('de', 'Kfz-Kennzeichen (Kroatien)'),
    'SI': ('de', 'Kfz-Kennzeichen (Slowenien)'),
    'RS': ('de', 'Kfz-Kennzeichen (Serbien)'),
    'MK': ('de', 'Kfz-Kennzeichen (Nordmazedonien)'),
    'ME': ('de', 'Kfz-Kennzeichen (Montenegro)'),
    'BG': ('de', 'Kfz-Kennzeichen (Bulgarien)'),
    'RO': ('de', 'Kfz-Kennzeichen (Rumänien)'),
    'GR': ('de', 'Kfz-Kennzeichen (Griechenland)'),
    'IE': ('de', 'Kfz-Kennzeichen (Irland)'),
    'TR': ('de', 'Kfz-Kennzeichen (Türkei)'),
    'UA': ('de', 'Kfz-Kennzeichen (Ukraine)'),
    'RU': ('de', 'Kfz-Kennzeichen (Russland)'),
    'XK': ('de', 'Kfz-Kennzeichen (Kosovo)'),
    'CZ': ('de', 'Kfz-Kennzeichen (Tschechien)'),
    'CH': ('de', 'Kontrollschild (Schweiz)'),
    'NO': ('de', 'Kfz-Kennzeichen (Norwegen)'),
    'DIPLO': ('de', 'Diplomatenkennzeichen (Deutschland)'),
    'FR': ('de', 'Kfz-Kennzeichen (Frankreich)'),
    # country codes (build_countries.py)
    'SIGNS': ('en', 'International vehicle registration code'),
    # sockets (build_plugs.py)
    'PLUGS': ('en', 'Mains electricity by country'),
    'IOC': ('de', 'Liste der IOC-Ländercodes'),
    'FIFA': ('de', 'FIFA-Ländercode'),
    # aircraft nationality marks (build_marks.py)
    'MARKS': ('en', 'List of aircraft registration prefixes'),
    # ship identities (build_ship_ids.py)
    'MID': ('en', 'Maritime identification digits'),
    'ITU': ('en', 'ITU prefix'),
    'ENI': ('en', 'ENI number'),
}


def fetch(lang, title):
    url = f'https://{lang}.wikipedia.org/w/api.php?' + urllib.parse.urlencode({
        'action': 'query', 'prop': 'revisions', 'rvprop': 'content|timestamp|ids', 'rvslots': 'main',
        'titles': title, 'redirects': 1, 'format': 'json', 'formatversion': 2})
    for attempt in range(8):
        try:
            return json.load(urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=60))
        except urllib.error.HTTPError as e:
            wait = int(e.headers.get('Retry-After') or 30) + 5 if e.code == 429 else 10
            print(f'  {e.code}, waiting {wait}s', flush=True)
            time.sleep(wait)
    raise RuntimeError('gave up on ' + title)


out = sys.argv[1]
os.makedirs(out, exist_ok=True)
for cc, (lang, title) in PAGES.items():
    path = os.path.join(out, cc + '.json')
    if os.path.exists(path):
        continue
    page = fetch(lang, title)['query']['pages'][0]
    if page.get('missing'):
        print(cc, 'MISSING', title, flush=True)
        json.dump({'missing': True, 'title': title}, open(path, 'w'))
    else:
        rev = page['revisions'][0]
        json.dump({'title': page['title'], 'lang': lang, 'revid': rev['revid'], 'timestamp': rev['timestamp'],
                   'text': rev['slots']['main']['content']}, open(path, 'w'), ensure_ascii=False)
        print(cc, len(rev['slots']['main']['content']), page['title'], rev['timestamp'], flush=True)
    time.sleep(4)
print('done', flush=True)
